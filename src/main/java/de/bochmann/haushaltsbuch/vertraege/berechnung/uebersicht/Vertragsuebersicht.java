package de.bochmann.haushaltsbuch.vertraege.berechnung.uebersicht;

import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Kurs;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Berechnungsgrundlage;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Vertragswerte;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Einmalkosten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.kosten.Kosten;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Kuendigungsart;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Vertragsstatus;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Kennzahlen über alle Verträge eines Haushalts zum Stichtag der Berechnung, für die Startseite und die Seite
 * „Verträge“. Bei geteilten Verträgen zählen die Kosten nur mit dem eigenen Anteil.
 * <p>
 * Die Summen stehen in der Haushaltswährung (ADR 0033): Jeder Vertrag zählt in seiner Währung, ein Betrag in einer
 * anderen wird mit dem Kurs seines Tages umgerechnet ({@link Kurse}), {@code kostenProMonat} mit dem heutigen (also
 * dem neuesten), {@code kostenImJahr} je Abbuchung und {@code einmalkostenImJahr} je Fälligkeit, künftige mit dem
 * neuesten. Summiert wird ungerundet, gerundet (ADR 0011) erst die Summe auf die Stellen der Haushaltswährung. Fehlt
 * für einen Vertrag ein Kurs, fehlt er in der Summe ganz, und {@code unvollstaendig} ist gesetzt.
 *
 * @param <T> der Vertrag, wie ihn der Aufrufer für {@code naechsteKuendigungsfristen} braucht
 * @param laufendeVertraege Verträge, die begonnen haben und nicht beendet oder storniert sind (gekündigte zählen bis
 *        zum Ende mit, noch nicht begonnene ab ihrem Beginn)
 * @param kostenProMonat Summe über die laufenden Verträge; 0 ohne solche
 * @param kostenImJahr Summe der Abbuchungen im Kalenderjahr über alle Verträge mit Abbuchungen im Jahr: laufende, im
 *        Jahr beendete und noch nicht begonnene; 0 ohne solche
 * @param kostenImJahrMitPrognose ob ein Vertrag mit Prognose in {@code kostenImJahr} eingeht
 * @param einmalkostenImJahr Summe der im Kalenderjahr fälligen Einmalkosten über alle Verträge, auch beendete; 0
 *        ohne solche Einträge
 * @param umgerechnet ob eine der Summen einen umgerechneten Betrag enthält
 * @param unvollstaendig ob in einer der Summen ein Vertrag fehlt, weil es für ihn keinen Kurs gab
 * @param kursVom Tag des neuesten Kurses, mit dem umgerechnet wurde; leer ohne Umrechnung
 * @param hatAnteile ob ein Vertrag in {@code kostenProMonat}, {@code kostenImJahr} oder {@code einmalkostenImJahr}
 *        nur mit einem Anteil unter 100&nbsp;% zählt
 * @param hatNichtBegonnene ob ein Vertrag wegen eines späteren Beginns nicht in {@code kostenProMonat} zählt
 * @param naechsteKuendigungsfristen die {@value #FRISTEN} ersten mit {@link Kuendigungsart#KUENDIGEN_BIS}, auch noch
 *        nicht begonnene, in der Reihenfolge der übergebenen Verträge
 */
public record Vertragsuebersicht<T>(
		int laufendeVertraege,
		Betrag kostenProMonat,
		Betrag kostenImJahr,
		boolean kostenImJahrMitPrognose,
		Betrag einmalkostenImJahr,
		boolean umgerechnet,
		boolean unvollstaendig,
		@Nullable LocalDate kursVom,
		boolean hatAnteile,
		boolean hatNichtBegonnene,
		List<T> naechsteKuendigungsfristen) {

	public static final int FRISTEN = 5;

	/**
	 * Ein gespeicherter Vertrag mit seiner Grundlage und den daraus berechneten Werten; gespeichert ist alles
	 * vollständig, Betrag und Kosten im Jahr sind also gesetzt.
	 *
	 * @param waehrung die des Vertrags; in ihr sind alle Werte
	 */
	public record Eintrag<T>(T vertrag, Waehrung waehrung, Berechnungsgrundlage grundlage, Vertragswerte werte) {
	}

	/** Die Kurse in die Haushaltswährung; ohne Spring, damit Tests sie festlegen können. */
	@FunctionalInterface
	public interface Kurse {

		/**
		 * Der Kurs von {@code waehrung} in die Haushaltswährung am Tag oder, ohne Kurs an ihm, der letzte davor (für
		 * Tage in der Zukunft der neueste); nur für Tage im Jahr des Stichtags gefragt.
		 *
		 * @return leer, wenn es keinen gibt (EZB nicht erreichbar und nichts im Cache)
		 */
		Optional<Kurs> am(Waehrung waehrung, LocalDate tag);

	}

	/**
	 * @param vertraege alle Verträge des Haushalts in der Reihenfolge der Liste
	 * @param heute der Stichtag, für den die Werte gerechnet sind; sein Jahr ist das laufende
	 * @param haushaltswaehrung die Währung der Summen
	 * @param kurse von der Währung eines Vertrags in die Haushaltswährung
	 */
	public static <T> Vertragsuebersicht<T> aus(List<Eintrag<T>> vertraege, LocalDate heute, Waehrung haushaltswaehrung,
			Kurse kurse) {
		int jahr = heute.getYear();
		var umrechnung = new Umrechnung(haushaltswaehrung, kurse);
		var laufende = vertraege.stream()
				.filter(Vertragsuebersicht::laeuft)
				.toList();
		// Beendete und noch nicht begonnene zählen mit, sobald sie im Jahr Abbuchungen haben (Preise sind größer 0),
		// stornierte haben keine; enthält die laufenden.
		var imJahrVertraege = vertraege.stream()
				.filter(vertrag -> laeuft(vertrag) || vertrag.werte().kostenImJahr().signum() != 0)
				.toList();
		// Alle Verträge, auch beendete, mit Einmalkosten im Jahr (Beträge sind größer 0).
		var mitEinmalkosten = vertraege.stream()
				.filter(vertrag -> !einmalkostenImJahr(vertrag, jahr).isEmpty())
				.toList();
		// Je Vertrag der ungerundete Anteil am exakten Jahreswert; gerundet wird erst die Summe (ADR 0011), nicht
		// eigenerAnteil der Werte. Der Anteil wirkt auf jeden Betrag einzeln, das ändert an der Summe nichts.
		BigDecimal proJahr = umrechnung.summe(laufende, vertrag -> List.of(new AmTag(heute,
				Kosten.proJahr(vertrag.werte().betrag(), vertrag.grundlage().daten().zahlweise()))));
		BigDecimal imJahr = umrechnung.summe(imJahrVertraege, vertrag -> vertrag.werte().abbuchungenImJahr().stream()
				.map(abbuchung -> new AmTag(abbuchung.datum(), abbuchung.betrag())).toList());
		BigDecimal einmalImJahr = umrechnung.summe(mitEinmalkosten, vertrag -> einmalkostenImJahr(vertrag, jahr).stream()
				.map(eintrag -> new AmTag(eintrag.faelligAm(), eintrag.betrag())).toList());
		boolean hatAnteile = Stream.concat(imJahrVertraege.stream(), mitEinmalkosten.stream())
				.anyMatch(vertrag -> vertrag.grundlage().anteil().geteilt());
		boolean hatNichtBegonnene = vertraege.stream()
				.anyMatch(vertrag -> vertrag.werte().status() == Vertragsstatus.NICHT_BEGONNEN);
		// Beendete und stornierte haben nie KUENDIGEN_BIS.
		var fristen = vertraege.stream()
				.filter(vertrag -> vertrag.werte().kuendigung().art() == Kuendigungsart.KUENDIGEN_BIS)
				.limit(FRISTEN)
				.map(Eintrag::vertrag)
				.toList();
		int stellen = haushaltswaehrung.nachkommastellen();
		return new Vertragsuebersicht<>(laufende.size(),
				new Betrag(Kosten.proMonat(proJahr, stellen), haushaltswaehrung),
				new Betrag(imJahr, haushaltswaehrung).gerundet(),
				imJahrVertraege.stream().anyMatch(vertrag -> vertrag.werte().kostenImJahrMitPrognose()),
				new Betrag(einmalImJahr, haushaltswaehrung).gerundet(), umrechnung.umgerechnet,
				umrechnung.unvollstaendig, umrechnung.kursVom, hatAnteile, hatNichtBegonnene, fristen);
	}

	/** Begonnen und weder beendet noch storniert (Stand heute). */
	private static boolean laeuft(Eintrag<?> vertrag) {
		var status = vertrag.werte().status();
		return status == Vertragsstatus.AKTIV || status == Vertragsstatus.GEKUENDIGT;
	}

	/** Die im Jahr fälligen Einmalkosten des Vertrags, voll. */
	private static List<Einmalkosten> einmalkostenImJahr(Eintrag<?> vertrag, int jahr) {
		return Einmalkosten.imJahr(vertrag.grundlage().einmalkosten(), jahr);
	}

	/** Ein Betrag in der Währung des Vertrags, der mit dem Kurs vom {@code tag} umgerechnet wird. */
	private record AmTag(LocalDate tag, BigDecimal betrag) {
	}

	/**
	 * Rechnet Beträge in die Haushaltswährung um und merkt sich, ob umgerechnet wurde, ob ein Vertrag fehlt und den
	 * neuesten verwendeten Kurs.
	 */
	private static final class Umrechnung {

		private final Waehrung ziel;

		private final Kurse kurse;

		private boolean umgerechnet;

		private boolean unvollstaendig;

		private @Nullable LocalDate kursVom;

		Umrechnung(Waehrung ziel, Kurse kurse) {
			this.ziel = ziel;
			this.kurse = kurse;
		}

		/**
		 * Summe der Beträge aller Verträge in der Haushaltswährung, je Vertrag mit seinem Anteil, ungerundet. Lässt
		 * sich ein Betrag eines Vertrags nicht umrechnen, fehlt der ganze Vertrag.
		 *
		 * @param betraege je Vertrag seine Beträge mit dem Tag, dessen Kurs gilt, in der Währung des Vertrags und voll
		 */
		<T> BigDecimal summe(List<Eintrag<T>> vertraege, Function<Eintrag<T>, List<AmTag>> betraege) {
			BigDecimal summe = Geld.NULL;
			for (var vertrag : vertraege) {
				var anteil = vertrag.grundlage().anteil();
				var umgerechnet = umgerechnet(vertrag.waehrung(), betraege.apply(vertrag));
				if (umgerechnet.isPresent()) {
					summe = summe.add(anteil.von(umgerechnet.get()));
				}
				else {
					unvollstaendig = true;
				}
			}
			return summe;
		}

		/** Die Summe der Beträge in der Haushaltswährung; leer, wenn für einen kein Kurs da ist. */
		private Optional<BigDecimal> umgerechnet(Waehrung waehrung, List<AmTag> betraege) {
			BigDecimal summe = Geld.NULL;
			if (waehrung == ziel) {
				for (var betrag : betraege) {
					summe = summe.add(betrag.betrag());
				}
				return Optional.of(summe);
			}
			List<Kurs> verwendet = new ArrayList<>();
			for (var betrag : betraege) {
				var kurs = kurse.am(waehrung, betrag.tag());
				if (kurs.isEmpty()) {
					return Optional.empty();
				}
				verwendet.add(kurs.get());
				summe = summe.add(kurs.get().umgerechnet(betrag.betrag()));
			}
			// Erst wenn der Vertrag ganz zählt.
			for (var kurs : verwendet) {
				umgerechnet = true;
				if (kursVom == null || kurs.datum().isAfter(kursVom)) {
					kursVom = kurs.datum();
				}
			}
			return Optional.of(summe);
		}

	}

}
