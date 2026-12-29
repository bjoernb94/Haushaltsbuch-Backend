package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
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
			Buchungsherkunft.VON_HAND, "Kiosk", null, null);

	private static final Bestandsbuchung AUS_AUSZUG = new Bestandsbuchung(UUID.randomUUID(), TAG,
			new BigDecimal("-3.33"), Buchungsherkunft.IMPORT, null, "Kiosk", null);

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

	static Vorschaudatei.Zeile zeile(LocalDate datum, String betrag) {
		return new Vorschaudatei.Zeile(datum, new BigDecimal(betrag), "Kiosk", null);
	}

}
