package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Buchungsabfrage;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoauswertung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontoberechnung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Kontostand und Zählungen der Bankkonten aus Buchungen und bekanntem Kontostand, für die Antworten des Kontos und die
 * Prüfungen beim Buchen. Kontoauszüge kommen mit dem Import dazu (#325); bis dahin rechnet
 * {@link Kontoberechnung} ohne.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Buchungsauswertung implements Buchungsabfrage {

	private final BuchungRepository buchungen;

	private final BekannterKontostandRepository kontostaende;

	Buchungsauswertung(BuchungRepository buchungen, BekannterKontostandRepository kontostaende) {
		this.buchungen = buchungen;
		this.kontostaende = kontostaende;
	}

	@Override
	public Map<UUID, Kontoauswertung> auswerten(Collection<UUID> bankkontoIds) {
		if (bankkontoIds.isEmpty()) {
			return Map.of();
		}
		Map<UUID, List<Buchungszeile>> zeilen = buchungen.findZeilen(bankkontoIds).stream()
				.collect(Collectors.groupingBy(Buchungszeile::bankkontoId));
		Map<UUID, BekannterKontostand> bekannte = kontostaende.findByBankkontoIdInOrderByBankkontoId(bankkontoIds)
				.stream()
				.collect(Collectors.toMap(BekannterKontostand::getBankkontoId, Function.identity()));
		Map<UUID, Kontoauswertung> auswertungen = new HashMap<>();
		for (UUID id : bankkontoIds) {
			List<Buchungszeile> zeilenDesKontos = zeilen.getOrDefault(id, List.of());
			Optional<BekannterKontostand> bekannt = Optional.ofNullable(bekannte.get(id));
			auswertungen.put(id, new Kontoauswertung(werte(zeilenDesKontos, bekannt), zeilenDesKontos.size(),
					bekannt.filter(BekannterKontostand::isEingegeben).map(BekannterKontostand::stand).orElse(null)));
		}
		return auswertungen;
	}

	@Override
	public void eingegebenenKontostandKorrigieren(UUID bankkontoId, BigDecimal betrag) {
		kontostaende.findByBankkontoId(bankkontoId)
				.filter(BekannterKontostand::isEingegeben)
				.orElseThrow(() -> new IllegalStateException("Bank account %s has no entered balance."
						.formatted(bankkontoId)))
				.betragKorrigieren(betrag);
	}

	/**
	 * Buchungen und bekannter Kontostand eines Kontos für die Import-Vorschau, die selbst mit den Auszügen rechnet.
	 *
	 * @param bankkontoId ein Konto des aktuellen Haushalts, das der Nutzer bearbeiten darf; geprüft hat der Aufrufer
	 */
	public Kontogrundlage grundlage(UUID bankkontoId) {
		return new Kontogrundlage(buchungen.findZeilen(List.of(bankkontoId)).stream()
				.map(Buchungszeile::kontobuchung)
				.toList(),
				kontostaende.findByBankkontoId(bankkontoId).map(BekannterKontostand::stand).orElse(null));
	}

	/** Die Werte eines Kontos; dieselbe Rechnung für Antworten, Prüfungen und die Vorschau beim Löschen. */
	public static Kontowerte werte(List<Buchungszeile> zeilen, Optional<BekannterKontostand> bekannt) {
		return Kontoberechnung.werte(zeilen.stream().map(Buchungszeile::kontobuchung).toList(), List.of(),
				bekannt.map(BekannterKontostand::stand).orElse(null));
	}

}
