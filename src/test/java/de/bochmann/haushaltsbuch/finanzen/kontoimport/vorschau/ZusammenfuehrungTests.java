package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bestandsbuchung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fälle der {@link Zusammenfuehrung}, die die Vorschau nicht zeigt, nur der Plan: in welchen Dateien eine neue Buchung
 * steht und was zusammengeführt und was nur zugeordnet wird. Die Dubletten stehen fest, statt gesucht zu werden.
 */
class ZusammenfuehrungTests {

	private static final LocalDate TAG = LocalDate.of(2026, 11, 10);

	private static final Bestandsbuchung VON_HAND = new Bestandsbuchung(UUID.randomUUID(), TAG, new BigDecimal("-3.33"),
			Buchungsherkunft.VON_HAND, "Kiosk", null, null, Bankangaben.KEINE);

	private static final Bestandsbuchung AUS_AUSZUG = new Bestandsbuchung(UUID.randomUUID(), TAG,
			new BigDecimal("-3.33"), Buchungsherkunft.IMPORT, null, "Kiosk", null,
			new Bankangaben("Lastschrift", null, null, null));

	/** Die neue Buchung der ersten Datei steht auch im Auszug der zweiten, die sonst noch eine neue Buchung hat. */
	@Test
	void dubletteEinerNeuenBuchungStehtInBeidenDateien() {
		List<Vorschaudatei> dateien = List.of(datei(zeile(TAG, "-3.33")),
				datei(zeile(TAG, "-3.33"), zeile(TAG.plusDays(1), "-7.00")));
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0, 1), Map.of(new Dublettenabgleich.Stelle(1, 0),
				new Dublettenabgleich.Dublette(Treffer.EINDEUTIG, new Dublettenabgleich.Gegenstueck(null,
						new Dublettenabgleich.Stelle(0, 0)))));

		var ergebnis = zusammenfuehren(List.of(), dateien, abgleich, List.of());

		assertThat(ergebnis.neue()).extracting(Uebernahmeplan.NeueBuchung::dateien)
				.containsExactly(List.of(0, 1), List.of(1));
		assertThat(ergebnis.schonVorhanden()).isOne();
		assertThat(ergebnis.kontobuchungen()).hasSize(2);
	}

	/**
	 * Dieselbe neue Buchung in zwei Dateien: Die vordere gibt Name und Verwendungszweck, fehlende Angaben der Bank kommen
	 * aus der hinteren (#412); was die vordere nennt, bleibt. Die hintere ist nur aus Dubletten und deshalb ausgelassen,
	 * wie meist bei PDF und CSV desselben Monats.
	 */
	@Test
	void neueBuchungErgaenztAngabenDerBankAusWeitererDatei() {
		Vorschaudatei.Zeile csv = new Vorschaudatei.Zeile(TAG, new BigDecimal("-3.33"), "Kiosk", "Einkauf",
				new Bankangaben("Lastschrift", null, "REF-CSV", null));
		Vorschaudatei.Zeile pdf = new Vorschaudatei.Zeile(TAG, new BigDecimal("-3.33"), "Kiosk Nord", "Einkauf 10.11.",
				new Bankangaben("Lastschrift SEPA", "MANDAT-1", "REF-PDF", null));
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0, 1), Map.of(new Dublettenabgleich.Stelle(1, 0),
				new Dublettenabgleich.Dublette(Treffer.EINDEUTIG, new Dublettenabgleich.Gegenstueck(null,
						new Dublettenabgleich.Stelle(0, 0)))));

		var ergebnis = zusammenfuehren(List.of(), List.of(datei(csv), datei(pdf)), abgleich, List.of());

		assertThat(ergebnis.neue()).singleElement().satisfies(neu -> {
			assertThat(neu.dateien()).containsExactly(0);
			assertThat(neu.buchung().nameLautBank()).isEqualTo("Kiosk");
			assertThat(neu.buchung().verwendungszweck()).isEqualTo("Einkauf");
			assertThat(neu.buchung().bankangaben()).isEqualTo(new Bankangaben("Lastschrift", "MANDAT-1", "REF-CSV",
					null));
		});
	}

	/** Eine unsichere Dublette einer ausgelassenen Datei ergänzt nichts: Über sie hat niemand entschieden. */
	@Test
	void unsichereDubletteEinerAusgelassenenDateiErgaenztNichts() {
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0, 1), Map.of(new Dublettenabgleich.Stelle(1, 0),
				new Dublettenabgleich.Dublette(Treffer.UNSICHER_SCHON_IMPORTIERT, new Dublettenabgleich.Gegenstueck(
						null, new Dublettenabgleich.Stelle(0, 0)))));

		var ergebnis = zusammenfuehren(List.of(), List.of(datei(zeile(TAG, "-3.33")), datei(mitMandat(TAG))),
				abgleich, List.of());

		assertThat(ergebnis.neue()).singleElement().extracting(neu -> neu.buchung().bankangaben())
				.isEqualTo(Bankangaben.KEINE);
	}

	/**
	 * Eine eindeutige Dublette einer Buchung, die schon aus einem Auszug im Konto steht, vervollständigt deren leere
	 * Angaben der Bank (#413); der Buchungstext, den sie schon hat, bleibt.
	 */
	@Test
	void eindeutigeDubletteVervollstaendigtBuchungAusEinemAuszug() {
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0), Map.of(new Dublettenabgleich.Stelle(0, 0),
				vonBuchung(Treffer.EINDEUTIG, 0)));
		Vorschaudatei.Zeile zeile = new Vorschaudatei.Zeile(TAG, new BigDecimal("-3.33"), "Kiosk", null,
				new Bankangaben("Lastschrift SEPA", "MANDAT-1", null, null));

		var ergebnis = zusammenfuehren(List.of(AUS_AUSZUG), List.of(datei(zeile, zeile(TAG, "-7.00"))), abgleich,
				List.of());

		assertThat(ergebnis.vervollstaendigungen()).containsExactly(new Uebernahmeplan.Vervollstaendigung(
				AUS_AUSZUG.id(), new Bankangaben("Lastschrift", "MANDAT-1", null, null)));
		assertThat(ergebnis.zuordnungen()).containsExactly(new Uebernahmeplan.Zuordnung(AUS_AUSZUG.id(), 0));
		assertThat(ergebnis.zusammenfuehrungen()).isEmpty();
	}

	/**
	 * Steht die Buchung in mehreren Dateien, vervollständigen alle sie in der Rangfolge, auch eine ausgelassene aus
	 * lauter Dubletten: das Mandat aus der vorderen, die Referenz aus der hinteren.
	 */
	@Test
	void mehrereDateienVervollstaendigenInDerRangfolge() {
		List<Vorschaudatei> dateien = List.of(
				datei(new Vorschaudatei.Zeile(TAG, new BigDecimal("-3.33"), "Kiosk", null,
						new Bankangaben(null, "MANDAT-CSV", null, null)), zeile(TAG.plusDays(1), "-7.00")),
				datei(new Vorschaudatei.Zeile(TAG, new BigDecimal("-3.33"), "Kiosk", null,
						new Bankangaben(null, "MANDAT-PDF", "REF-PDF", null))));
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0, 1), Map.of(
				new Dublettenabgleich.Stelle(0, 0), vonBuchung(Treffer.EINDEUTIG, 0),
				new Dublettenabgleich.Stelle(1, 0), vonBuchung(Treffer.EINDEUTIG, 0)));

		var ergebnis = zusammenfuehren(List.of(AUS_AUSZUG), dateien, abgleich, List.of());

		assertThat(ergebnis.vervollstaendigungen()).containsExactly(new Uebernahmeplan.Vervollstaendigung(
				AUS_AUSZUG.id(), new Bankangaben("Lastschrift", "MANDAT-CSV", "REF-PDF", null)));
		assertThat(ergebnis.zuordnungen()).containsExactly(new Uebernahmeplan.Zuordnung(AUS_AUSZUG.id(), 0));
	}

	/** Unsichere Treffer vervollständigen nichts, auch zusammengeführt; zugeordnet wird die Buchung trotzdem. */
	@Test
	void unsichereDubletteVervollstaendigtNichts() {
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0), Map.of(new Dublettenabgleich.Stelle(0, 0),
				vonBuchung(Treffer.UNSICHER_SCHON_IMPORTIERT, 0)));

		var ergebnis = zusammenfuehren(List.of(AUS_AUSZUG), List.of(datei(mitMandat(TAG), zeile(TAG, "-7.00"))),
				abgleich, List.of());

		assertThat(ergebnis.vervollstaendigungen()).isEmpty();
		assertThat(ergebnis.zuordnungen()).containsExactly(new Uebernahmeplan.Zuordnung(AUS_AUSZUG.id(), 0));
	}

	/** „Beide behalten“ macht eine neue Buchung und lässt die vorhandene, wie sie ist. */
	@Test
	void beideBehaltenVervollstaendigtNichts() {
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0), Map.of(new Dublettenabgleich.Stelle(0, 0),
				vonBuchung(Treffer.EINDEUTIG, 0)));

		var ergebnis = zusammenfuehren(List.of(AUS_AUSZUG), List.of(datei(mitMandat(TAG), zeile(TAG, "-7.00"))),
				abgleich, List.of(new Vorschauberechnung.Dateieingabe(0, Dateiauswahl.BEIDE_BEHALTEN, List.of())));

		assertThat(ergebnis.vervollstaendigungen()).isEmpty();
		assertThat(ergebnis.neue()).hasSize(2);
	}

	/** Füllt die Datei keine leere Angabe, ist die Buchung nicht vervollständigt: Sie zählt nicht mit. */
	@Test
	void ohneLeereAngabeIstNichtsVervollstaendigt() {
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0), Map.of(new Dublettenabgleich.Stelle(0, 0),
				vonBuchung(Treffer.EINDEUTIG, 0)));
		Vorschaudatei.Zeile zeile = new Vorschaudatei.Zeile(TAG, new BigDecimal("-3.33"), "Kiosk", null,
				new Bankangaben("Lastschrift SEPA", null, null, null));

		var ergebnis = zusammenfuehren(List.of(AUS_AUSZUG), List.of(datei(zeile)), abgleich, List.of());

		assertThat(ergebnis.vervollstaendigungen()).isEmpty();
		assertThat(ergebnis.bringtBuchungen()).isFalse();
	}

	/** Wie bei einer neuen: Die zweite Dublette einer Buchung von Hand ergänzt die Angaben der Zusammenführung. */
	@Test
	void zusammengefuehrteBuchungVonHandErgaenztAngabenDerBankAusWeitererDatei() {
		List<Vorschaudatei> dateien = List.of(datei(zeile(TAG, "-3.33"), zeile(TAG.plusDays(2), "-9.00")),
				datei(mitMandat(TAG), zeile(TAG.plusDays(1), "-7.00")));
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0, 1), Map.of(
				new Dublettenabgleich.Stelle(0, 0), vonBuchung(Treffer.EINDEUTIG, 0),
				new Dublettenabgleich.Stelle(1, 0), vonBuchung(Treffer.EINDEUTIG, 0)));

		var ergebnis = zusammenfuehren(List.of(VON_HAND), dateien, abgleich, List.of());

		assertThat(ergebnis.zusammenfuehrungen()).singleElement().satisfies(zusammenfuehrung -> {
			assertThat(zusammenfuehrung.datei()).isZero();
			assertThat(zusammenfuehrung.ausAuszug().bankangaben()).isEqualTo(new Bankangaben(null, "MANDAT-1", null,
					null));
		});
		assertThat(ergebnis.zuordnungen()).containsExactly(new Uebernahmeplan.Zuordnung(VON_HAND.id(), 1));
	}

	/** Eine Buchung von Hand wird nur mit der ersten Zeile zusammengeführt, die zweite wird ihr zugeordnet. */
	@Test
	void zweiteDubletteDerselbenBuchungVonHandWirdZugeordnet() {
		List<Vorschaudatei> dateien = List.of(datei(zeile(TAG.plusDays(1), "-3.33"), zeile(TAG.plusDays(2), "-3.33")));
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0), Map.of(
				new Dublettenabgleich.Stelle(0, 0), vonBuchung(Treffer.UNSICHER_VON_HAND, 0),
				new Dublettenabgleich.Stelle(0, 1), vonBuchung(Treffer.UNSICHER_VON_HAND, 0)));

		var ergebnis = zusammenfuehren(List.of(VON_HAND), dateien, abgleich, List.of());

		assertThat(ergebnis.zusammenfuehrungen()).singleElement().satisfies(zusammenfuehrung -> {
			assertThat(zusammenfuehrung.buchung()).isEqualTo(VON_HAND.id());
			assertThat(zusammenfuehrung.ausAuszug().datum()).isEqualTo(TAG.plusDays(1));
		});
		assertThat(ergebnis.zusammengefuehrt()).isEqualTo(Map.of(0, TAG.plusDays(1)));
		assertThat(ergebnis.zuordnungen()).containsExactly(new Uebernahmeplan.Zuordnung(VON_HAND.id(), 0));
		assertThat(ergebnis.neue()).isEmpty();
		assertThat(ergebnis.schonVorhanden()).isEqualTo(2);
	}

	@Test
	void dubletteEinerBuchungAusEinemAuszugWirdZugeordnet() {
		List<Vorschaudatei> dateien = List.of(datei(zeile(TAG, "-3.33"), zeile(TAG.plusDays(1), "-7.00")));
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0), Map.of(new Dublettenabgleich.Stelle(0, 0),
				vonBuchung(Treffer.EINDEUTIG, 0)));

		var ergebnis = zusammenfuehren(List.of(AUS_AUSZUG), dateien, abgleich, List.of());

		assertThat(ergebnis.zuordnungen()).containsExactly(new Uebernahmeplan.Zuordnung(AUS_AUSZUG.id(), 0));
		assertThat(ergebnis.zusammenfuehrungen()).isEmpty();
		assertThat(ergebnis.neue()).hasSize(1);
	}

	/** „Beide behalten“ macht eine neue Buchung; die Buchung von Hand fragt danach nicht mehr als nicht gefunden. */
	@Test
	void beideBehaltenMachtDieDubletteZurNeuenBuchung() {
		List<Vorschaudatei> dateien = List.of(datei(zeile(TAG, "-3.33")));
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0), Map.of(new Dublettenabgleich.Stelle(0, 0),
				vonBuchung(Treffer.UNSICHER_VON_HAND, 0)));

		var ergebnis = zusammenfuehren(List.of(VON_HAND), dateien, abgleich,
				List.of(new Vorschauberechnung.Dateieingabe(0, Dateiauswahl.BEIDE_BEHALTEN, List.of())));

		assertThat(ergebnis.beideBehalten()).containsExactly(0);
		assertThat(ergebnis.neue()).hasSize(1);
		assertThat(ergebnis.zusammenfuehrungen()).isEmpty();
		assertThat(ergebnis.schonVorhanden()).isZero();
	}

	@Test
	void zeilenEinerAusgelassenenDateiSindSchonVorhanden() {
		List<Vorschaudatei> dateien = List.of(datei(zeile(TAG, "-3.33")));
		var abgleich = new Dublettenabgleich.Ergebnis(List.of(0), Map.of(new Dublettenabgleich.Stelle(0, 0),
				vonBuchung(Treffer.EINDEUTIG, 0)));

		var ergebnis = zusammenfuehren(List.of(AUS_AUSZUG), dateien, abgleich, List.of());

		assertThat(ergebnis.schonVorhanden()).isOne();
		assertThat(ergebnis.zuordnungen()).isEmpty();
		assertThat(ergebnis.neue()).isEmpty();
	}

	private static Zusammenfuehrung.Ergebnis zusammenfuehren(List<Bestandsbuchung> buchungen,
			List<Vorschaudatei> dateien, Dublettenabgleich.Ergebnis abgleich,
			List<Vorschauberechnung.Dateieingabe> eingaben) {
		var auswahlen = Dateiauswahlen.waehlen(dateien, abgleich, abgleich.rangfolge(), eingaben);
		return Zusammenfuehrung.zusammenfuehren(buchungen, dateien, abgleich, auswahlen);
	}

	private static Dublettenabgleich.Dublette vonBuchung(Treffer treffer, int buchung) {
		return new Dublettenabgleich.Dublette(treffer, new Dublettenabgleich.Gegenstueck(buchung, null));
	}

	static Vorschaudatei datei(Vorschaudatei.Zeile... zeilen) {
		return new Vorschaudatei("Umsaetze.csv", null, Dateiergebnis.GELESEN, null, null, null, null, List.of(zeilen));
	}

	private static Vorschaudatei.Zeile mitMandat(LocalDate datum) {
		return new Vorschaudatei.Zeile(datum, new BigDecimal("-3.33"), "Kiosk", null,
				new Bankangaben(null, "MANDAT-1", null, null));
	}

	static Vorschaudatei.Zeile zeile(LocalDate datum, String betrag) {
		return new Vorschaudatei.Zeile(datum, new BigDecimal(betrag), "Kiosk", null, Bankangaben.KEINE);
	}

}
