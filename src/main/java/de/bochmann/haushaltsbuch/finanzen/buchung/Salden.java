package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Die gespeicherten Salden eines Kontos so, wie {@code finanzen.berechnung.Kontoberechnung} sie nimmt: Anfangs- und
 * Endsaldo an ihrem Auszug, der Kontostand vor der ersten Buchung (BE-6) als bekannter Kontostand. So rechnet das
 * Konto nach der Übernahme genau wie vorher die Vorschau (ADR 0052).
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
		Map<UUID, Saldo> anfang = new HashMap<>();
		Map<UUID, Saldo> ende = new HashMap<>();
		KontostandAm bekannt = null;
		for (Saldo saldo : salden) {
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
							betrag(endsaldo), endsaldo != null && endsaldo.isEingegeben());
				})
				.toList();
		return new Salden(mitSalden, bekannt, neuester(salden)
				.filter(Saldo::isEingegeben)
				.map(Saldo::stand)
				.orElse(null));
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
