package de.bochmann.haushaltsbuch.finanzen.saldo;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Die gespeicherten Salden eines Kontos so, wie {@code finanzen.berechnung.Kontoberechnung} sie nimmt: Anfangs- und
 * Endsaldo an ihrem Auszug, der Kontostand vor der ersten Buchung (BE-6) als bekannter Kontostand. So rechnet das
 * Konto nach der Übernahme genau wie vorher die Vorschau (ADR 0052). Ein eingegebener Saldo, den ein Saldo aus einem
 * Auszug ersetzt (KS-12), bleibt gespeichert, zählt hier aber nicht; ohne den Auszug zählt er wieder (ADR 0053).
 *
 * @param auszuege die übernommenen Auszüge mit ihren Salden, in der Reihenfolge von {@link Auszugsabfrage}
 * @param bekannterKontostand der Kontostand vor der ersten Buchung, wenn es ihn gibt
 * @param eingegebenerKontostand der neueste Saldo, wenn der Nutzer ihn eingegeben hat: Den korrigiert „Konto
 *        bearbeiten“ (KB-7). Ist ein Saldo aus einem Auszug am selben Tag oder später, gibt es keinen (KS-12).
 */
public record Salden(List<Auszug> auszuege, @Nullable KontostandAm bekannterKontostand,
		@Nullable KontostandAm eingegebenerKontostand) {

	public static final Salden KEINE = new Salden(List.of(), null, null);

	public Salden {
		auszuege = List.copyOf(auszuege);
	}

	/** Ohne den Kontostand vor der ersten Buchung, wie nach dem Löschen der letzten Buchung (BE-6). */
	public Salden ohneBekanntenKontostand() {
		return new Salden(auszuege, null, bekannterKontostand != null
				&& bekannterKontostand.equals(eingegebenerKontostand) ? null : eingegebenerKontostand);
	}

	/**
	 * @param auszuege die übernommenen Auszüge eines Kontos
	 * @param salden alle Salden desselben Kontos; einer zu einem Auszug, der fehlt, zählt nicht
	 */
	static Salden aus(List<UebernommenerAuszug> auszuege, List<Saldo> salden) {
		List<Saldo> gueltige = gueltige(salden, auszuege.stream().map(UebernommenerAuszug::id)
				.collect(Collectors.toSet()));
		Map<UUID, Saldo> anfang = new HashMap<>();
		Map<UUID, Saldo> ende = new HashMap<>();
		KontostandAm bekannt = null;
		for (Saldo saldo : gueltige) {
			UUID auszug = saldo.getKontoauszugId();
			if (auszug == null) {
				bekannt = saldo.stand();
			}
			else if (saldo.getArt() == Saldoart.ANFANGSSALDO) {
				anfang.put(auszug, saldo);
			}
			else {
				ende.put(auszug, saldo);
			}
		}
		List<Auszug> mitSalden = auszuege.stream()
				.map(auszug -> {
					Saldo endsaldo = ende.get(auszug.id());
					return new Auszug(auszug.datei(), auszug.von(), auszug.bis(), betrag(anfang.get(auszug.id())),
							betrag(endsaldo), endsaldo != null && endsaldo.isEingegeben(), auszug.csv());
				})
				.toList();
		return new Salden(mitSalden, bekannt, neuester(gueltige)
				.filter(Saldo::isEingegeben)
				.map(Saldo::stand)
				.orElse(null));
	}

	/**
	 * Die Salden, die zählen: die zu einem der Auszüge oder ohne Auszug, und davon ohne die eingegebenen, die ein Saldo
	 * aus einem Auszug am selben Tag oder später ersetzt (KS-12).
	 *
	 * @param auszuege die IDs der übernommenen Auszüge des Kontos
	 */
	static List<Saldo> gueltige(List<Saldo> salden, Set<UUID> auszuege) {
		List<Saldo> vorhandene = salden.stream()
				.filter(saldo -> saldo.getKontoauszugId() == null || auszuege.contains(saldo.getKontoauszugId()))
				.toList();
		Optional<LocalDate> letzterAusAuszug = vorhandene.stream()
				.filter(saldo -> !saldo.isEingegeben())
				.map(Saldo::getDatum)
				.max(LocalDate::compareTo);
		return letzterAusAuszug.map(letzter -> vorhandene.stream()
						.filter(saldo -> !saldo.isEingegeben() || saldo.getDatum().isAfter(letzter))
						.toList())
				.orElse(vorhandene);
	}

	/** Der neueste Saldo; am selben Tag geht einer aus einem Auszug vor (KS-12). */
	static Optional<Saldo> neuester(List<Saldo> salden) {
		return salden.stream().max(Comparator.comparing(Saldo::getDatum)
				.thenComparing(saldo -> !saldo.isEingegeben()));
	}

	private static @Nullable BigDecimal betrag(@Nullable Saldo saldo) {
		return saldo == null ? null : saldo.getBetrag();
	}

}
