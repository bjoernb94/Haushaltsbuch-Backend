package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Buchungsabfrage;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoauswertung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontoberechnung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Kontostand und Zählungen der Bankkonten aus Buchungen, übernommenen Auszügen und Salden, für die Antworten des
 * Kontos, die Prüfungen beim Buchen und die Import-Vorschau. Alle rechnen mit denselben {@link Salden}, damit das Konto
 * nach der Übernahme so dasteht, wie die Vorschau es gezeigt hat.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Buchungsauswertung implements Buchungsabfrage {

	private final BuchungRepository buchungen;

	private final SaldoRepository salden;

	private final Auszugsabfrage auszuege;

	Buchungsauswertung(BuchungRepository buchungen, SaldoRepository salden, Auszugsabfrage auszuege) {
		this.buchungen = buchungen;
		this.salden = salden;
		this.auszuege = auszuege;
	}

	@Override
	public Map<UUID, Kontoauswertung> auswerten(Collection<UUID> bankkontoIds) {
		if (bankkontoIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<Buchungszeile>> zeilen = buchungen.findZeilen(bankkontoIds).stream()
				.collect(Collectors.groupingBy(Buchungszeile::bankkontoId));
		Map<UUID, Salden> saldenJeKonto = salden(bankkontoIds);
		Map<UUID, Kontoauswertung> auswertungen = new HashMap<>();
		for (UUID id : bankkontoIds) {
			List<Buchungszeile> zeilenDesKontos = zeilen.getOrDefault(id, List.of());
			Salden saldenDesKontos = saldenJeKonto.get(id);
			Kontowerte werte = werte(zeilenDesKontos, saldenDesKontos);
			auswertungen.put(id, new Kontoauswertung(werte, zeilenDesKontos.size(),
					saldenDesKontos.eingegebenerKontostand(), lautAuszug(zeilenDesKontos, werte)));
		}
		return auswertungen;
	}

	/** Der neueste Saldo, wenn er eingegeben ist ({@link Salden#eingegebenerKontostand()}). */
	@Override
	public void eingegebenenKontostandKorrigieren(UUID bankkontoId, BigDecimal betrag) {
		Salden.neuester(salden.findByBankkontoId(bankkontoId))
				.filter(Saldo::isEingegeben)
				.orElseThrow(() -> new IllegalStateException("Bank account %s has no entered balance."
						.formatted(bankkontoId)))
				.betragKorrigieren(betrag);
	}

	/**
	 * Buchungen mit Texten und Salden eines Kontos für die Import-Vorschau, die selbst mit den gelesenen Auszügen
	 * rechnet und die Dubletten sucht.
	 *
	 * @param bankkontoId ein Konto des aktuellen Haushalts, das der Nutzer bearbeiten darf; geprüft hat der Aufrufer
	 */
	public Kontogrundlage grundlage(UUID bankkontoId) {
		return new Kontogrundlage(buchungen.findBestand(bankkontoId), salden(bankkontoId));
	}

	/** Die Salden eines Kontos; geprüft hat der Aufrufer wie bei {@link #grundlage}. */
	public Salden salden(UUID bankkontoId) {
		return salden(List.of(bankkontoId)).get(bankkontoId);
	}

	/** Je Konto, auch für eines ohne Salden ({@link Salden#KEINE}). */
	private Map<UUID, Salden> salden(Collection<UUID> bankkontoIds) {
		Map<UUID, List<UebernommenerAuszug>> auszuegeJeKonto = auszuege.uebernommene(bankkontoIds)
				.stream()
				.collect(Collectors.groupingBy(UebernommenerAuszug::bankkontoId));
		Map<UUID, List<Saldo>> saldenJeKonto = salden.findByBankkontoIdInOrderByBankkontoIdAscDatumAscIdAsc(bankkontoIds)
				.stream()
				.collect(Collectors.groupingBy(Saldo::getBankkontoId));
		Map<UUID, Salden> ergebnis = new HashMap<>();
		for (UUID id : bankkontoIds) {
			List<UebernommenerAuszug> auszuegeDesKontos = auszuegeJeKonto.getOrDefault(id, List.of());
			List<Saldo> saldenDesKontos = saldenJeKonto.getOrDefault(id, List.of());
			ergebnis.put(id, auszuegeDesKontos.isEmpty() && saldenDesKontos.isEmpty() ? Salden.KEINE
					: Salden.aus(auszuegeDesKontos, saldenDesKontos));
		}
		return ergebnis;
	}

	/** Die Werte eines Kontos; dieselbe Rechnung für Antworten, Prüfungen und die Vorschau beim Löschen. */
	public static Kontowerte werte(List<Buchungszeile> zeilen, Salden salden) {
		return Kontoberechnung.werte(kontobuchungen(zeilen), salden.auszuege(), salden.bekannterKontostand());
	}

	/** Kontostand am Stand laut Auszügen (KS-9), für den Info-Knopf am Kontostand; ohne Stand keiner. */
	private static @Nullable KontostandAm lautAuszug(List<Buchungszeile> zeilen, Kontowerte werte) {
		LocalDate stand = werte.stand();
		if (stand == null) {
			return null;
		}
		BigDecimal betrag = Kontoberechnung.standLautAuszuegen(kontobuchungen(zeilen), werte, stand);
		return betrag == null ? null : new KontostandAm(stand, betrag);
	}

	private static List<Kontobuchung> kontobuchungen(List<Buchungszeile> zeilen) {
		return zeilen.stream().map(Buchungszeile::kontobuchung).toList();
	}

}
