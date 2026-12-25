package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Kontostand eines Bankkontos, ohne Spring und Datenbank (ADR 0014, ADR 0045): Gespeichert sind nur Buchungen, Auszüge
 * und der bekannte Kontostand, alles andere entsteht hier beim Lesen.
 * <ul>
 *   <li><b>Anfangsbestand</b> (KS-1, KS-3): bekannter Kontostand minus alle Buchungen bis zu seinem Tag, die in einem
 *   Auszug stehen. Buchungen von Hand zählen dabei nicht, sonst hätten sie keine Wirkung auf den Kontostand (KS-10).
 *   Er steht am Tag vor der ersten Buchung und vor dem ersten Auszug, höchstens aber am Tag des bekannten Kontostands.
 *   Fragt die erste Buchung von Hand nach dem Kontostand davor (BE-6), ist das genau ihr Vortag; dieser Tag bleibt,
 *   auch wenn sich die Buchung verschiebt (KB-7).</li>
 *   <li><b>Kontostand:</b> Anfangsbestand plus alle Buchungen.</li>
 *   <li><b>Stand</b> (KS-9): der letzte Tag mit Auszug; Buchungen von Hand danach zählen als „+ n Buchungen von
 *   Hand“.</li>
 * </ul>
 * Ausgleiche und Salden aus Auszügen kommen mit der Import-Vorschau dazu (#323).
 */
public final class Kontoberechnung {

	private Kontoberechnung() {
	}

	/**
	 * @param buchungen alle gespeicherten Buchungen des Kontos, in beliebiger Reihenfolge
	 * @param auszuege die Zeiträume aller Auszüge des Kontos, auch überlappende
	 * @param bekannterKontostand aus einem Saldo oder vom Nutzer eingegeben; ohne ihn gibt es keinen Anfangsbestand
	 */
	public static Kontowerte werte(List<Kontobuchung> buchungen, List<Auszugszeitraum> auszuege,
			@Nullable KontostandAm bekannterKontostand) {
		List<Auszugszeitraum> abgedeckt = zusammengefasst(auszuege);
		LocalDate stand = abgedeckt.isEmpty() ? null : abgedeckt.getLast().bis();
		int vonHand = (int) buchungen.stream()
				.filter(buchung -> buchung.herkunft() == Buchungsherkunft.VON_HAND)
				.filter(buchung -> stand == null || buchung.datum().isAfter(stand))
				.count();
		LocalDate tagDesAnfangsbestands = bekannterKontostand == null ? null
				: tagDesAnfangsbestands(buchungen, auszuege, bekannterKontostand);
		LocalDate ersterBuchungstag = tagDesAnfangsbestands == null ? null : tagDesAnfangsbestands.plusDays(1);
		if (buchungen.isEmpty()) {
			return new Kontowerte(null, stand, vonHand, null, ersterBuchungstag, abgedeckt);
		}
		BigDecimal summe = summe(buchungen.stream());
		if (bekannterKontostand == null) {
			return new Kontowerte(summe, stand, vonHand, null, null, abgedeckt);
		}
		BigDecimal bisZumBekannten = summe(buchungen.stream()
				.filter(Kontobuchung::imAuszug)
				.filter(buchung -> !buchung.datum().isAfter(bekannterKontostand.datum())));
		var anfangsbestand = new KontostandAm(tagDesAnfangsbestands,
				bekannterKontostand.betrag().subtract(bisZumBekannten));
		return new Kontowerte(Geld.normiert(anfangsbestand.betrag().add(summe)), stand, vonHand, anfangsbestand,
				ersterBuchungstag, abgedeckt);
	}

	private static LocalDate tagDesAnfangsbestands(List<Kontobuchung> buchungen, List<Auszugszeitraum> auszuege,
			KontostandAm bekannterKontostand) {
		Stream<LocalDate> ersteTage = Stream.concat(buchungen.stream().map(Kontobuchung::datum),
				auszuege.stream().map(Auszugszeitraum::von));
		return Stream.concat(Stream.of(bekannterKontostand.datum()), ersteTage.map(tag -> tag.minusDays(1)))
				.min(Comparator.naturalOrder())
				.orElseThrow();
	}

	private static BigDecimal summe(Stream<Kontobuchung> buchungen) {
		return buchungen.map(Kontobuchung::betrag).reduce(Geld.NULL, BigDecimal::add);
	}

	/** Sortiert; überlappende und aneinandergrenzende Zeiträume werden einer. */
	private static List<Auszugszeitraum> zusammengefasst(List<Auszugszeitraum> auszuege) {
		List<Auszugszeitraum> sortiert = auszuege.stream()
				.sorted(Comparator.comparing(Auszugszeitraum::von).thenComparing(Auszugszeitraum::bis))
				.toList();
		List<Auszugszeitraum> zusammen = new ArrayList<>();
		for (Auszugszeitraum zeitraum : sortiert) {
			if (!zusammen.isEmpty() && !zeitraum.von().isAfter(zusammen.getLast().bis().plusDays(1))) {
				Auszugszeitraum letzter = zusammen.removeLast();
				LocalDate bis = zeitraum.bis().isAfter(letzter.bis()) ? zeitraum.bis() : letzter.bis();
				zusammen.add(new Auszugszeitraum(letzter.von(), bis));
			}
			else {
				zusammen.add(zeitraum);
			}
		}
		return List.copyOf(zusammen);
	}

}
