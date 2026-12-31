package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Kennzahlen der Finanzübersicht und der Startseite ({@code GET /api/finanzen/uebersicht}), die Zwischensumme je Bank
 * und die neuen Felder am Konto (FÜ-3, FÜ-4, FÜ-6, FÜ-7, FÜ-13, KO-8, KO-9, ST-1, ST-2). Die Rechnung im Einzelnen
 * prüfen {@code FinanzuebersichtTests} und {@code MonatsbilanzTests}; hier zählt, dass Buchungen, Importe, Kurse und
 * Sichtbarkeit richtig ankommen.
 */
@IntegrationTest
class FinanzuebersichtControllerTests {

	private static final AtomicLong KONTONUMMERN = new AtomicLong(5_000);

	/** Wie das {@code Clock}-Bean, das in Tests die echte Zeit hat. */
	private static final LocalDate HEUTE = LocalDate.now(ZoneId.of("Europe/Berlin"));

	private static final YearMonth MONAT = YearMonth.from(HEUTE);

	private static final YearMonth VORMONAT = MONAT.minusMonths(1);

	private static final YearMonth VORVORMONAT = VORMONAT.minusMonths(1);

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	private TestHaushalt haushalt;

	@BeforeEach
	void haushalt() {
		haushalt = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
	}

	// --- Hilfen ---

	private String konto(TestHaushalt als, String bank, String bankleitzahl, String name, String kontotyp,
			String waehrung) throws Exception {
		String body = """
				{"bankSchluessel": "%s", "bankName": null, "name": "%s", "kontotyp": "%s", "waehrung": "%s",
				 "iban": "%s", "zinssatz": null}
				""".formatted(bank, name, kontotyp, waehrung,
				Testibans.deutsch(bankleitzahl, KONTONUMMERN.getAndIncrement()));
		String antwort = mockMvc.perform(post("/api/finanzen/bankkonten").with(csrf()).with(als.anmeldung())
						.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(antwort, "$.id");
	}

	private String konto(String name, String kontotyp, String waehrung) throws Exception {
		return konto(haushalt, "ING", Testibans.ING, name, kontotyp, waehrung);
	}

	/** Ein übernommener Import mit einem Auszug über {@code von} bis {@code bis}, wie die Übernahme ihn hinterlässt. */
	private void auszug(TestHaushalt als, String kontoId, String format, LocalDate von, LocalDate bis) {
		UUID importId = UUID.randomUUID();
		UUID dateiId = UUID.randomUUID();
		Timestamp jetzt = Timestamp.from(Instant.now());
		jdbc.sql("""
				INSERT INTO kontoimport (id, haushalt_id, bankkonto_id, zustand, fehlversuche, letzte_aenderung_am,
				    version, angelegt_am, geaendert_am, uebernommen_am)
				VALUES (?, ?, ?, 'UEBERNOMMEN', 0, ?, 0, ?, ?, ?)""")
				.params(importId, als.haushaltId(), UUID.fromString(kontoId), jetzt, jetzt, jetzt, jetzt)
				.update();
		jdbc.sql("""
				INSERT INTO kontoimport_datei (id, haushalt_id, kontoimport_id, name, groesse, pruefsumme, format,
				    ergebnis, leseversuche, version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, ?, 1, ?, ?, 'GELESEN', 1, 0, ?, ?)""")
				.params(dateiId, als.haushaltId(), importId, "Auszug." + format.toLowerCase(), "0".repeat(64), format,
						jetzt, jetzt)
				.update();
		jdbc.sql("""
				INSERT INTO kontoauszug (id, haushalt_id, kontoimport_datei_id, von, bis, version, angelegt_am,
				    geaendert_am)
				VALUES (?, ?, ?, ?, ?, 0, ?, ?)""")
				.params(UUID.randomUUID(), als.haushaltId(), dateiId, von, bis, jetzt, jetzt)
				.update();
	}

	private void auszug(String kontoId, String format, LocalDate von, LocalDate bis) {
		auszug(haushalt, kontoId, format, von, bis);
	}

	/** Eine Buchung aus einem Auszug. */
	private void importiert(TestHaushalt als, String kontoId, String betrag, LocalDate datum) {
		gebucht(als, kontoId, betrag, datum, "IMPORT");
	}

	/** Eine Buchung mit {@code herkunft} {@code IMPORT} oder {@code VON_HAND}. */
	private void gebucht(TestHaushalt als, String kontoId, String betrag, LocalDate datum, String herkunft) {
		Timestamp jetzt = Timestamp.from(Instant.now());
		boolean vonHand = herkunft.equals("VON_HAND");
		jdbc.sql("""
				INSERT INTO buchung (id, haushalt_id, bankkonto_id, datum, betrag, name, name_laut_bank, herkunft,
				    version, angelegt_am, geaendert_am)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?)""")
				.params(UUID.randomUUID(), als.haushaltId(), UUID.fromString(kontoId), datum, new BigDecimal(betrag),
						vonHand ? "Bäcker" : null, vonHand ? null : "Bank", herkunft, jetzt, jetzt)
				.update();
	}

	private void importiert(String kontoId, String betrag, LocalDate datum) {
		importiert(haushalt, kontoId, betrag, datum);
	}

	/** Die Buchungen eines Kontos im laufenden Monat, mit Einnahmen und Ausgaben (KO-8). */
	private ResultActions buchungen(String kontoId) throws Exception {
		return mockMvc.perform(get("/api/finanzen/bankkonten/{id}/buchungen", kontoId).with(haushalt.anmeldung()))
				.andExpect(status().isOk());
	}

	private ResultActions buchungen(String kontoId, YearMonth monat) throws Exception {
		return mockMvc.perform(get("/api/finanzen/bankkonten/{id}/buchungen", kontoId).param("monat", monat.toString())
						.with(haushalt.anmeldung()))
				.andExpect(status().isOk());
	}

	private ResultActions uebersicht(TestHaushalt als) throws Exception {
		return mockMvc.perform(get("/api/finanzen/uebersicht").with(als.anmeldung())).andExpect(status().isOk());
	}

	/** Der letzte Werktag bis heute: An ihm gibt es bei {@code FesteKurse} den neuesten Kurs. */
	private static LocalDate letzterWerktag() {
		LocalDate tag = HEUTE;
		while (tag.getDayOfWeek() == DayOfWeek.SATURDAY || tag.getDayOfWeek() == DayOfWeek.SUNDAY) {
			tag = tag.minusDays(1);
		}
		return tag;
	}

	// --- Tests ---

	@Test
	void ohneKonten() throws Exception {
		uebersicht(haushalt)
				.andExpect(jsonPath("$.gesamtsaldo").value(nullValue()))
				.andExpect(jsonPath("$.girokonten").value(nullValue()))
				.andExpect(jsonPath("$.erspartes").value(nullValue()))
				.andExpect(jsonPath("$.veraenderung").value(nullValue()))
				.andExpect(jsonPath("$.veraenderungMonat").value(nullValue()))
				.andExpect(jsonPath("$.ausgelasseneKonten", empty()))
				.andExpect(jsonPath("$.aeltesterStand").value(nullValue()))
				.andExpect(jsonPath("$.kontenOhneBuchungen").value(false))
				.andExpect(jsonPath("$.umgerechnet").value(false))
				.andExpect(jsonPath("$.unvollstaendig").value(false))
				.andExpect(jsonPath("$.kursVom").value(nullValue()))
				.andExpect(jsonPath("$.startseite", empty()));
	}

	/**
	 * Girokonto mit zwei Monatsauszügen, Tagesgeld in USD mit einem, ein Girokonto mit altem Auszug bei einer anderen
	 * Bank und ein Konto ohne Buchungen. FesteKurse: 1 EUR = 1,10 USD.
	 */
	@Test
	void kennzahlenListeUndKonto() throws Exception {
		String giro = konto("Haushaltskonto", "GIROKONTO", "EUR");
		auszug(giro, "PDF", VORVORMONAT.atDay(1), VORVORMONAT.atEndOfMonth());
		auszug(giro, "PDF", VORMONAT.atDay(1), VORMONAT.atEndOfMonth());
		importiert(giro, "1000.00", VORVORMONAT.atDay(2));
		importiert(giro, "2500.00", VORMONAT.atDay(1));
		importiert(giro, "-300.50", VORMONAT.atDay(15));
		String dollar = konto("Rücklagen", "TAGESGELD", "USD");
		auszug(dollar, "PDF", VORMONAT.atDay(1), VORMONAT.atEndOfMonth());
		importiert(dollar, "100.00", VORMONAT.atDay(10));
		String alt = konto(haushalt, "DEUTSCHE_BANK", Testibans.DEUTSCHE_BANK, "Altes Girokonto", "GIROKONTO",
				"EUR");
		auszug(alt, "CSV", HEUTE.minusDays(120), HEUTE.minusDays(100));
		importiert(alt, "5.00", HEUTE.minusDays(120));
		importiert(alt, "-20.00", HEUTE.minusDays(100));
		String leer = konto("Neu", "GIROKONTO", "EUR");

		uebersicht(haushalt)
				// 3.199,50 € + 100 USD / 1,10
				.andExpect(jsonPath("$.gesamtsaldo.wert").value("3275.41"))
				.andExpect(jsonPath("$.gesamtsaldo.waehrung").value("EUR"))
				.andExpect(jsonPath("$.girokonten.wert").value("3184.50"))
				.andExpect(jsonPath("$.erspartes.wert").value("90.91"))
				// Im laufenden Monat nichts gebucht; das alte Girokonto zählt nicht (FÜ-7).
				.andExpect(jsonPath("$.veraenderung.wert").value("0.00"))
				.andExpect(jsonPath("$.veraenderungMonat").value(MONAT.toString()))
				.andExpect(jsonPath("$.ausgelasseneKonten[*].id", contains(alt)))
				.andExpect(jsonPath("$.ausgelasseneKonten[0].name").value("Altes Girokonto"))
				.andExpect(jsonPath("$.ausgelasseneKonten[0].grund").value("ALTER_AUSZUG"))
				.andExpect(jsonPath("$.aeltesterStand.id").value(alt))
				.andExpect(jsonPath("$.aeltesterStand.name").value("Altes Girokonto"))
				.andExpect(jsonPath("$.aeltesterStand.stand").value(HEUTE.minusDays(100).toString()))
				.andExpect(jsonPath("$.kontenOhneBuchungen").value(true))
				.andExpect(jsonPath("$.umgerechnet").value(true))
				.andExpect(jsonPath("$.unvollstaendig").value(false))
				.andExpect(jsonPath("$.kursVom").value(letzterWerktag().toString()))
				.andExpect(jsonPath("$.startseite[*].id", contains(alt, giro, dollar, leer)))
				.andExpect(jsonPath("$.startseite[0].tageOhneNeuenAuszug").value(100))
				.andExpect(jsonPath("$.startseite[0].bank.schluessel").value("DEUTSCHE_BANK"))
				.andExpect(jsonPath("$.startseite[0].kontotyp").value("GIROKONTO"))
				.andExpect(jsonPath("$.startseite[1].kontostand.wert").value("3199.50"))
				.andExpect(jsonPath("$.startseite[1].kontostandUmgerechnet").value(nullValue()))
				.andExpect(jsonPath("$.startseite[2].kontostand.wert").value("100.00"))
				.andExpect(jsonPath("$.startseite[2].kontostand.waehrung").value("USD"))
				.andExpect(jsonPath("$.startseite[2].kontostandUmgerechnet.wert").value("90.91"))
				.andExpect(jsonPath("$.startseite[2].stand").value(VORMONAT.atEndOfMonth().toString()))
				.andExpect(jsonPath("$.startseite[3].kontostand").value(nullValue()));

		mockMvc.perform(get("/api/finanzen/bankkonten").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].bank.schluessel", contains("DEUTSCHE_BANK", "ING")))
				.andExpect(jsonPath("$[0].zwischensumme").value(nullValue()))
				.andExpect(jsonPath("$[0].bankkonten[0].tageOhneNeuenAuszug").value(100))
				.andExpect(jsonPath("$[1].zwischensumme.wert").value("3290.41"))
				.andExpect(jsonPath("$[1].zwischensumme.waehrung").value("EUR"))
				.andExpect(jsonPath("$[1].bankkonten[*].id", contains(giro, leer, dollar)))
				.andExpect(jsonPath("$[1].bankkonten[0].kontostandUmgerechnet").value(nullValue()))
				.andExpect(jsonPath("$[1].bankkonten[0].tageOhneNeuenAuszug").value(nullValue()))
				.andExpect(jsonPath("$[1].bankkonten[2].kontostandUmgerechnet.wert").value("90.91"))
				.andExpect(jsonPath("$[1].bankkonten[2].kontostandUmgerechnet.waehrung").value("EUR"));

		buchungen(giro)
				.andExpect(jsonPath("$.monate[0].monat").value(MONAT.toString()))
				.andExpect(jsonPath("$.monate[0].einnahmen").value("0.00"));
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", giro).with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.kontostandUmgerechnet").value(nullValue()))
				.andExpect(jsonPath("$.tageOhneNeuenAuszug").value(nullValue()));
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", dollar).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.kontostandUmgerechnet.wert").value("90.91"));
		mockMvc.perform(get("/api/finanzen/bankkonten/{id}", alt).with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.tageOhneNeuenAuszug").value(100));
		// KO-9: ohne Buchungen keine Einnahmen und Ausgaben.
		buchungen(leer).andExpect(jsonPath("$.monate", empty()));
	}

	/**
	 * KO-8, FÜ-3: Einnahmen und Ausgaben im laufenden Kalendermonat, aus Auszügen und von Hand, auch wenn kein Auszug
	 * den Monat ganz enthält; der Vormonat zählt nicht.
	 */
	@Test
	void laufenderMonat() throws Exception {
		String giro = konto("Haushaltskonto", "GIROKONTO", "EUR");
		auszug(giro, "CSV", VORMONAT.atDay(20), MONAT.atDay(1));
		importiert(giro, "999.00", VORMONAT.atDay(20));
		importiert(giro, "2500.00", MONAT.atDay(1));
		importiert(giro, "-300.50", MONAT.atDay(1));
		String bargeld = konto("Bargeld", "GIROKONTO", "EUR");
		gebucht(haushalt, bargeld, "-20.00", MONAT.atDay(1), "VON_HAND");

		// Die Liste der Buchungen rechnet wie die Finanzübersicht (Monatsbilanz).
		buchungen(giro)
				.andExpect(jsonPath("$.monate[0].monat").value(MONAT.toString()))
				.andExpect(jsonPath("$.monate[0].einnahmen").value("2500.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("300.50"));
		buchungen(giro, VORMONAT)
				.andExpect(jsonPath("$.monate[0].einnahmen").value("999.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("0.00"));
		// Nur von Hand gebucht: zählt auf dem Konto und in der Veränderung mit.
		buchungen(bargeld)
				.andExpect(jsonPath("$.monate[0].einnahmen").value("0.00"))
				.andExpect(jsonPath("$.monate[0].ausgaben").value("20.00"));
		uebersicht(haushalt)
				.andExpect(jsonPath("$.veraenderung.wert").value("2179.50"))
				.andExpect(jsonPath("$.veraenderungMonat").value(MONAT.toString()))
				.andExpect(jsonPath("$.ausgelasseneKonten", empty()));
	}

	/**
	 * Pflicht-Test zur Trennung der Haushalte und Zugriff aus #318: Konten eines anderen Haushalts und private Konten
	 * anderer Mitglieder zählen nie mit; ein für den Haushalt sichtbares schon.
	 */
	@Test
	void nurSichtbareKontenZaehlen() throws Exception {
		String eigenes = konto("Haushaltskonto", "GIROKONTO", "EUR");
		importiert(eigenes, "100.00", HEUTE);
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);
		String fremdes = konto(fremder, "ING", Testibans.ING, "Fremd", "GIROKONTO", "EUR");
		importiert(fremder, fremdes, "1000.00", HEUTE);
		var anderes = haushalt.weiteresMitglied(jdbc);
		String privates = konto(anderes, "ING", Testibans.ING, "Privat", "TAGESGELD", "EUR");
		importiert(anderes, privates, "50.00", HEUTE);

		uebersicht(haushalt)
				.andExpect(jsonPath("$.gesamtsaldo.wert").value("100.00"))
				.andExpect(jsonPath("$.erspartes.wert").value("0.00"))
				.andExpect(jsonPath("$.startseite[*].id", contains(eigenes)));
		uebersicht(fremder)
				.andExpect(jsonPath("$.gesamtsaldo.wert").value("1000.00"))
				.andExpect(jsonPath("$.startseite", hasSize(1)));

		jdbc.sql("UPDATE bankkonto SET sichtbar_fuer_haushalt = TRUE WHERE id = ?").param(UUID.fromString(privates))
				.update();
		uebersicht(haushalt)
				.andExpect(jsonPath("$.gesamtsaldo.wert").value("150.00"))
				.andExpect(jsonPath("$.erspartes.wert").value("50.00"));
	}

	@Test
	void ohneKomponenteVerboten() throws Exception {
		var ohne = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(get("/api/finanzen/uebersicht").with(ohne.anmeldung())).andExpect(status().isForbidden());
	}

}
