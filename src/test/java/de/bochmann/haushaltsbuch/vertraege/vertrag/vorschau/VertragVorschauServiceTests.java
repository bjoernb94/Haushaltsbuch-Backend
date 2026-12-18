package de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau;

import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Kuendigungsart;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Erhoehungsrhythmus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preiszeilenart;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static de.bochmann.haushaltsbuch.shared.geld.GeldTestwerte.geld;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Die Vorschau mit halb ausgefüllten Formularen; ohne Spring, sie liest keine gespeicherten Verträge. */
class VertragVorschauServiceTests {

	private final Clock clock = Clock.system(ZoneId.of("Europe/Berlin"));

	private final VertragVorschauService service = new VertragVorschauService(clock, haushaltInEuro());

	/** Ohne {@code waehrung} rechnet die Vorschau in der des Haushalts. */
	private static HaushaltKontext haushaltInEuro() {
		HaushaltKontext haushalt = mock(HaushaltKontext.class);
		when(haushalt.waehrung()).thenReturn(Waehrung.EUR);
		return haushalt;
	}

	/** Ein Datum wie in einer Anfrage, {@code null} als {@code null}. */
	private static String iso(LocalDate datum) {
		return datum == null ? null : datum.toString();
	}

	@Test
	void vorschauMitFehlendenWerten() {
		var leer = new VertragVorschauAnfrage(null, null, null, null, null, null, null, null, true, null, null, null, null, null, null);

		var vorschau = service.vorschau(leer);

		assertThat(vorschau.kuendigung().art()).isEqualTo(Kuendigungsart.KEINE_LAUFZEIT);
		assertThat(vorschau).isEqualTo(new VertragVorschauAntwort(null, List.of(), null, null, null, List.of(), null,
				vorschau.kuendigung(), null));
	}

	/** Was fehlt, bleibt leer; der Rest wird trotzdem berechnet. */
	@Test
	void vorschauMitTeilweisenAngaben() {
		LocalDate heute = LocalDate.now(clock);
		var preis = List.of(new VertragVorschauPreis(iso(heute), "10.00", null));
		var ohneBeginn = new VertragVorschauAnfrage(null, preis, Zahlweise.MONATLICH, "50", null, null,
				null, null, true, null, null, null, null, null, null);
		var ohneZahlweise = new VertragVorschauAnfrage(null, preis, null, "50", null,
				null, null, null, true, iso(heute), null, null, null, null, null);

		var ohneBeginnVorschau = service.vorschau(ohneBeginn);
		var ohneZahlweiseVorschau = service.vorschau(ohneZahlweise);

		// Ohne Beginn keine Preise: Der erste gilt ab dem Beginn, spätere gälten sonst rückwirkend.
		assertThat(ohneBeginnVorschau.betrag()).isNull();
		assertThat(ohneBeginnVorschau.preise()).isEmpty();
		assertThat(ohneBeginnVorschau.kostenProMonat()).isNull();
		assertThat(ohneBeginnVorschau.eigenerAnteil()).isNull();
		assertThat(ohneBeginnVorschau.kuendigung().art()).isEqualTo(Kuendigungsart.KEINE_LAUFZEIT);
		assertThat(ohneZahlweiseVorschau.betrag()).isEqualTo(geld("10.00"));
		assertThat(ohneZahlweiseVorschau.kostenProMonat()).isNull();
		// Der Anteil am Betrag braucht nur Preis und Anteil, der pro Monat zusätzlich die Zahlweise.
		assertThat(ohneZahlweiseVorschau.eigenerAnteil())
				.isEqualTo(new VertragVorschauAntwort.VertragVorschauEigenerAnteil(geld("5.00"), null));
	}

	/** Unvollständige Zeilen ignoriert die Vorschau, statt sie abzulehnen. */
	@Test
	void vorschauIgnoriertUnvollstaendigeZeilen() {
		LocalDate heute = LocalDate.now(clock);
		var preise = List.of(new VertragVorschauPreis(iso(heute), "10.00", null), new VertragVorschauPreis(iso(heute.plusDays(5)), null, null),
				new VertragVorschauPreis(null, "11.00", null));
		var einmalkosten = List.of(new VertragVorschauEinmalkosten("Router", "99.99", null),
				new VertragVorschauEinmalkosten(null, "5.00", iso(heute)),
				new VertragVorschauEinmalkosten("Anschluss", "49.00", iso(heute)));
		// Prozent ohne Prozentsatz; der Betrag gehört zur anderen Art und zählt nicht.
		var steigerung = new VertragVorschauPreissteigerung(Steigerungsart.PROZENT, null, "1.00",
				Erhoehungsrhythmus.JAEHRLICH, iso(heute));

		var vorschau = service.vorschau(new VertragVorschauAnfrage(null, preise, Zahlweise.MONATLICH,
				null, einmalkosten, steigerung, null, null, true, iso(heute), null, null, null, null, null));

		assertThat(vorschau.betrag()).isEqualTo(geld("10.00"));
		assertThat(vorschau.preise())
				.containsExactly(new VertragVorschauPreisAntwort(heute, geld("10.00"), Preiszeilenart.AKTUELL, false, false));
		assertThat(vorschau.naechstePreisaenderung()).isNull();
		assertThat(vorschau.prognose()).isEmpty();
		assertThat(vorschau.einmalkosten()).isEqualTo(geld("49.00"));
	}

	/** Ohne Preis summieren die Einmalkosten in ihrer eigenen Währung; ohne vollständige Zeile bleiben sie leer. */
	@Test
	void vorschauEinmalkostenOhnePreis() {
		var nurEinmalkosten = new VertragVorschauAnfrage(null, null, null, null,
				List.of(new VertragVorschauEinmalkosten("Router", "99.99", iso(LocalDate.now(clock)))), null, null, null, true,
				null, null, null, null, null, null);
		var nichtsVollstaendig = new VertragVorschauAnfrage(null, List.of(new VertragVorschauPreis(null, "10.00", null)), null,
				null, List.of(new VertragVorschauEinmalkosten("Router", null, null)), null, null, null, true, null, null,
				null, null, null, null);

		assertThat(service.vorschau(nurEinmalkosten).einmalkosten()).isEqualTo(geld("99.99"));
		assertThat(service.vorschau(nurEinmalkosten).betrag()).isNull();
		assertThat(service.vorschau(nichtsVollstaendig).einmalkosten()).isNull();
	}

	/**
	 * In ISK (ohne Nachkommastellen) rundet die Vorschau auf ganze Kronen: Stufen der Preissteigerung (1000 → 1025 →
	 * 1050,625 → 1051), Kosten pro Monat (1051 ÷ 12 = 87,58 → 88) und der Anteil (1051 × 33,3 % = 349,98 → 350).
	 */
	@Test
	void rundetAufDieStellenDerWaehrung() {
		LocalDate beginn = LocalDate.now(clock).minusYears(2).withDayOfMonth(1);
		var anfrage = new VertragVorschauAnfrage("ISK", List.of(new VertragVorschauPreis(iso(beginn), "1000", null)),
				Zahlweise.JAEHRLICH, "33.3", null, new VertragVorschauPreissteigerung(Steigerungsart.PROZENT,
				"2.5", null, Erhoehungsrhythmus.JAEHRLICH, iso(beginn.plusYears(1))),
				null, null, true, iso(beginn), null, null, null, null, null);

		var vorschau = service.vorschau(anfrage);

		assertThat(vorschau.preise()).extracting(VertragVorschauPreisAntwort::betrag)
				.containsExactly(new BigDecimal("1000"), new BigDecimal("1025"), new BigDecimal("1051"));
		assertThat(vorschau.kostenProMonat()).isEqualTo(new BigDecimal("88"));
		assertThat(vorschau.eigenerAnteil())
				.isEqualTo(new VertragVorschauAntwort.VertragVorschauEigenerAnteil(new BigDecimal("350"),
						new BigDecimal("29")));
	}

	/**
	 * Die Vorschau prüft die Nachkommastellen wie das Speichern, ohne {@code waehrung} die der Währung des Haushalts
	 * (hier EUR).
	 */
	@Test
	void nachkommastellenDerWaehrungOderDesHaushalts() {
		LocalDate beginn = LocalDate.now(clock).withDayOfMonth(1);
		var preise = List.of(new VertragVorschauPreis(iso(beginn), "10.50", null));
		var mitIsk = new VertragVorschauAnfrage("ISK", preise, null, null, null, null, null, null, true, iso(beginn), null,
				null, null, null, null);
		var ohneWaehrung = new VertragVorschauAnfrage(null, preise, null, null, null, null, null, null, true, iso(beginn),
				null, null, null, null, null);
		var ohneWaehrungZuGenau = new VertragVorschauAnfrage(null,
				List.of(new VertragVorschauPreis(iso(beginn), "10.505", null)), null, null, null, null, null, null, true,
				iso(beginn), null, null, null, null, null);

		assertThatThrownBy(() -> service.vorschau(mitIsk))
				.isInstanceOfSatisfying(UngueltigeEingabeException.class, fehler -> assertThat(fehler.getVerstoesse())
						.containsExactly(new Verstoss("preise[0].betrag", "Nachkommastellen", Map.of("stellen", 0))));
		assertThat(service.vorschau(ohneWaehrung).betrag()).isEqualTo(geld("10.50"));
		assertThatThrownBy(() -> service.vorschau(ohneWaehrungZuGenau))
				.isInstanceOfSatisfying(UngueltigeEingabeException.class, fehler -> assertThat(fehler.getVerstoesse())
						.containsExactly(new Verstoss("preise[0].betrag", "Nachkommastellen", Map.of("stellen", 2))));
	}

}
