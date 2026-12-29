package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandbestaetigung;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.ZusammenfuehrungTests.datei;
import static de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.ZusammenfuehrungTests.zeile;
import static org.assertj.core.api.Assertions.assertThat;

/** Frage und Vergleich ({@link Kontostandfrage}): zu welcher Datei der eingegebene Endsaldo gehört. */
class KontostandfrageTests {

	private static final LocalDate NOVEMBER = LocalDate.of(2026, 11, 10);

	private static final LocalDate DEZEMBER = LocalDate.of(2026, 12, 10);

	/** Die neueste Datei ist die mit dem spätesten Tag, nicht die zuletzt hochgeladene. */
	@Test
	void eingegebenerEndsaldoGehoertZurNeuestenDatei() {
		List<Vorschaudatei> dateien = List.of(datei(zeile(DEZEMBER, "-7.00")), datei(zeile(NOVEMBER, "-3.33")));

		var ergebnis = Kontostandfrage.stellen(dateien, List.of(1, 0), List.of(), List.of(), null,
				eingaben(null, "100.00"), true);

		assertThat(ergebnis.frage()).isNotNull();
		assertThat(ergebnis.frage().art()).isEqualTo(Kontostandfrageart.FRAGE);
		assertThat(ergebnis.frage().datum()).isEqualTo(DEZEMBER);
		assertThat(ergebnis.offen()).isFalse();
		assertThat(ergebnis.fuerPlan()).isEqualTo(new Uebernahmeplan.EingegebenerEndsaldo(0, new BigDecimal("100.00")));
	}

	/** Solange die Frage offen ist, wird mit null gerechnet, gespeichert wird nichts. */
	@Test
	void offeneFrageRechnetMitNull() {
		var ergebnis = Kontostandfrage.stellen(List.of(datei(zeile(NOVEMBER, "-3.33"))), List.of(0), List.of(),
				List.of(), null, eingaben(null, null), true);

		assertThat(ergebnis.offen()).isTrue();
		assertThat(ergebnis.endsaldo()).isZero();
		assertThat(ergebnis.fuerPlan()).isNull();
	}

	@Test
	void ohneNeueBuchungenKeineFrage() {
		var ergebnis = Kontostandfrage.stellen(List.of(datei(zeile(NOVEMBER, "-3.33"))), List.of(0), List.of(),
				List.of(), null, eingaben(null, "100.00"), false);

		assertThat(ergebnis).isEqualTo(Kontostandfrage.Ergebnis.KEINE);
		assertThat(ergebnis.endsaldo()).isNull();
	}

	/** Beim Vergleich zählt der Betrag nur mit „Nein“, ohne Antwort wird nichts eingegeben (KS-13). */
	@Test
	void vergleichNimmtDenBetragNurMitNein() {
		List<Vorschaudatei> dateien = List.of(datei(zeile(NOVEMBER, "-3.33")));
		List<Auszug> auszuege = List.of(new Auszug("Oktober.pdf", LocalDate.of(2026, 10, 1),
				LocalDate.of(2026, 10, 31), new BigDecimal("50.00"), new BigDecimal("50.00"), false), auszug(dateien));
		List<Kontobuchung> alle = List.of(new Kontobuchung(NOVEMBER, new BigDecimal("-3.33"),
				Buchungsherkunft.IMPORT));

		var ohneAntwort = Kontostandfrage.stellen(dateien, List.of(0), alle, auszuege, null,
				eingaben(null, "40.00"), true);
		var nein = Kontostandfrage.stellen(dateien, List.of(0), alle, auszuege, null,
				eingaben(Kontostandbestaetigung.NEIN, "40.00"), true);

		assertThat(ohneAntwort.frage()).isNotNull();
		assertThat(ohneAntwort.frage().art()).isEqualTo(Kontostandfrageart.VERGLEICH);
		assertThat(ohneAntwort.frage().antwortPflicht()).isFalse();
		assertThat(ohneAntwort.fuerPlan()).isNull();
		assertThat(nein.fuerPlan()).isEqualTo(new Uebernahmeplan.EingegebenerEndsaldo(0, new BigDecimal("40.00")));
	}

	private static Auszug auszug(List<Vorschaudatei> dateien) {
		var zeitraum = Vorschauberechnung.zeitraum(dateien, 0);
		return new Auszug("Umsaetze.csv", zeitraum.von(), zeitraum.bis(), null, null, false);
	}

	private static Vorschauberechnung.Eingaben eingaben(@Nullable Kontostandbestaetigung antwort, @Nullable String betrag) {
		return new Vorschauberechnung.Eingaben(antwort, betrag == null ? null : new BigDecimal(betrag), List.of(),
				List.of());
	}

}
