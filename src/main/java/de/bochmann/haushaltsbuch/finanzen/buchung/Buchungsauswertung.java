package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Buchungsabfrage;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoauswertung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.AbweichungVomAuszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontoberechnung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Monatsbilanz;
import de.bochmann.haushaltsbuch.finanzen.saldo.Kontosalden;
import de.bochmann.haushaltsbuch.finanzen.saldo.Salden;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Kontostand und Zählungen der Bankkonten aus Buchungen, übernommenen Auszügen und Salden, für die Antworten des
 * Kontos, die Prüfungen beim Buchen und die Import-Vorschau. Alle rechnen mit denselben {@link Salden} aus
 * {@link Kontosalden}, damit das Konto
 * nach der Übernahme so dasteht, wie die Vorschau es gezeigt hat.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Buchungsauswertung implements Buchungsabfrage {

	private final BuchungRepository buchungen;

	private final Kontosalden salden;

	/** Für den laufenden Monat der Einnahmen und Ausgaben (FÜ-3). */
	private final Clock clock;

	Buchungsauswertung(BuchungRepository buchungen, Kontosalden salden, Clock clock) {
		this.buchungen = buchungen;
		this.salden = salden;
		this.clock = clock;
	}

	@Override
	public Map<UUID, Kontoauswertung> auswerten(Collection<UUID> bankkontoIds) {
		if (bankkontoIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<Buchungszeile>> zeilen = buchungen.findZeilen(bankkontoIds).stream()
				.collect(Collectors.groupingBy(Buchungszeile::bankkontoId));
		Map<UUID, Salden> saldenJeKonto = salden.salden(bankkontoIds);
		YearMonth aktuellerMonat = YearMonth.now(clock);
		Map<UUID, Kontoauswertung> auswertungen = new HashMap<>();
		for (UUID id : bankkontoIds) {
			List<Buchungszeile> zeilenDesKontos = zeilen.getOrDefault(id, List.of());
			Salden saldenDesKontos = saldenJeKonto.get(id);
			Kontowerte werte = werte(zeilenDesKontos, saldenDesKontos);
			KontostandAm lautAuszug = lautAuszug(zeilenDesKontos, werte);
			AbweichungVomAuszug abweichung = lautAuszug == null ? null
					: Kontoberechnung.abweichungVomAuszug(kontobuchungen(zeilenDesKontos), lautAuszug.datum());
			List<Kontobuchung> kontobuchungen = kontobuchungen(zeilenDesKontos);
			Monatsbilanz monat = werte.kontostand() == null ? null : Monatsbilanz.aus(kontobuchungen, aktuellerMonat);
			auswertungen.put(id, new Kontoauswertung(werte, zeilenDesKontos.size(),
					saldenDesKontos.eingegebenerKontostand(), lautAuszug, abweichung, monat));
		}
		return auswertungen;
	}

	@Override
	public void eingegebenenKontostandKorrigieren(UUID bankkontoId, BigDecimal betrag) {
		salden.eingegebenenKorrigieren(bankkontoId, betrag);
	}

	/**
	 * Buchungen mit Texten und Salden eines Kontos für die Import-Vorschau, die selbst mit den gelesenen Auszügen
	 * rechnet und die Dubletten sucht.
	 *
	 * @param bankkontoId ein Konto des aktuellen Haushalts, das der Nutzer bearbeiten darf; geprüft hat der Aufrufer
	 */
	public Kontogrundlage grundlage(UUID bankkontoId) {
		return new Kontogrundlage(buchungen.findBestand(bankkontoId), salden.salden(bankkontoId));
	}

	/**
	 * Wie viele Buchungen eines Kontos in den Auszügen stehen, für die Liste „Importe“ (IL-1); eine in mehreren zählt
	 * einmal.
	 *
	 * @param bankkontoId wie bei {@link #grundlage}
	 */
	public long anzahlInAuszuegen(UUID bankkontoId, Set<UUID> kontoauszugIds) {
		return kontoauszugIds.isEmpty() ? 0 : buchungen.countInAuszuegen(bankkontoId, kontoauszugIds);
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
