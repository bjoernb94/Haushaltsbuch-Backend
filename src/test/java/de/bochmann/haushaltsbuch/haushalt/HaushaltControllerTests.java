package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Haushalt einrichten (Schritt 2 der Registrierung), lesen und seine Währung und Komponenten ändern. */
@IntegrationTest
class HaushaltControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private HaushaltRepository haushaltRepository;

	@Test
	void richtetHaushaltEinUndGibtKomponentenFrei() throws Exception {
		UUID nutzerId = UUID.randomUUID();
		var nutzer = anmeldung(nutzerId);

		mockMvc.perform(einrichten(nutzer, "\"EUR\"", "[\"VERTRAGSUEBERSICHT\", \"PORTFOLIO\"]"))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "http://localhost/api/haushalt"))
				.andExpect(content().json("""
						{"waehrung": "EUR", "komponenten": ["VERTRAGSUEBERSICHT", "PORTFOLIO"], "version": 0}
						""", JsonCompareMode.STRICT));

		assertThat(haushaltRepository.findByMitglied(nutzerId)).hasValueSatisfying(haushalt -> {
			assertThat(haushalt.getWaehrung()).isEqualTo(Waehrung.EUR);
			assertThat(haushalt.getAngelegtVon()).isEqualTo(nutzerId);
		});
		mockMvc.perform(get("/api/haushalt").with(nutzer))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"waehrung": "EUR", "komponenten": ["VERTRAGSUEBERSICHT", "PORTFOLIO"], "version": 0}
						""", JsonCompareMode.STRICT));
		mockMvc.perform(get("/api/vertraege").with(nutzer)).andExpect(status().isOk());
		// Der neue Haushalt hat seinen Kategorienkatalog, obwohl die Anfrage ohne Haushalt begann (#414).
		mockMvc.perform(get("/api/kategorien").with(nutzer))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(15));
	}

	/** Ohne Haushalt keine Komponenten: Fachmodule bleiben gesperrt. */
	@Test
	void ohneHaushaltKeinZugriffAufFachmodule() throws Exception {
		mockMvc.perform(get("/api/vertraege").with(anmeldung(UUID.randomUUID())))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

	@Test
	void schonVorhandenerHaushaltKonflikt() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(einrichten(haushalt.anmeldung(), "\"EUR\"", "[\"VERTRAGSUEBERSICHT\"]"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));

		mockMvc.perform(get("/api/haushalt").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.komponenten").value(contains("PORTFOLIO")));
	}

	@Test
	void ohneKomponenteUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "\"EUR\"", "[]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("komponenten"))
				.andExpect(jsonPath("$.felder[0].code").value("NotEmpty"));
	}

	/** {@code null} in der Menge lehnt schon Jackson beim Lesen ab, nicht erst die Validierung. */
	@Test
	void nullAlsKomponenteUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "\"EUR\"", "[\"PORTFOLIO\", null]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void unbekannteKomponenteUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "\"EUR\"", "[\"KALENDER\"]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	/** Unbekannte Währung als Feldfehler, nicht als unlesbare Anfrage (ADR 0030). */
	@Test
	void unbekannteWaehrungUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "\"XAU\"", "[\"PORTFOLIO\"]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("waehrung"))
				.andExpect(jsonPath("$.felder[0].code").value("ErlaubteWaehrung"));
	}

	@Test
	void ohneWaehrungUngueltig() throws Exception {
		mockMvc.perform(einrichten(anmeldung(UUID.randomUUID()), "null", "[\"PORTFOLIO\"]"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("waehrung"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	@Test
	void ohneAnmeldungNichtErlaubt() throws Exception {
		mockMvc.perform(post("/api/haushalt").with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"waehrung\": \"EUR\", \"komponenten\": [\"PORTFOLIO\"]}"))
				.andExpect(status().isUnauthorized());
	}

	/** Komponenten in der Reihenfolge der Aufzählung, wie die SPA sie anzeigt. */
	@Test
	void liestHaushaltMitSortiertenKomponenten() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO, Komponente.FINANZUEBERSICHT);

		mockMvc.perform(get("/api/haushalt").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"waehrung": "EUR", "komponenten": ["FINANZUEBERSICHT", "PORTFOLIO"], "version": 0}
						""", JsonCompareMode.STRICT));
	}

	/** Registriert, aber Schritt 2 (Haushalt einrichten) fehlt noch: daran erkennt die SPA, dass sie ihn zeigt. */
	@Test
	void ohneHaushaltKeinHaushalt() throws Exception {
		var nutzer = anmeldung(UUID.randomUUID());

		mockMvc.perform(get("/api/haushalt").with(nutzer))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("KEIN_HAUSHALT"));
		mockMvc.perform(waehrungAendern(nutzer, "\"EUR\"", "0"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("KEIN_HAUSHALT"));
		mockMvc.perform(komponentenAendern(nutzer, "[\"PORTFOLIO\"]", "0"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("KEIN_HAUSHALT"));
	}

	@Test
	void lesenOhneAnmeldungNichtErlaubt() throws Exception {
		mockMvc.perform(get("/api/haushalt")).andExpect(status().isUnauthorized());
	}

	/** Ein Token ohne gültiges {@code sub} (hier keine UUID) gilt als nicht angemeldet ({@code @NutzerId}). */
	@Test
	void tokenOhneGueltigeNutzerIdNichtAngemeldet() throws Exception {
		mockMvc.perform(get("/api/haushalt").with(oidcLogin().idToken(token -> token.subject("keine-uuid"))))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("NICHT_ANGEMELDET"));
	}

	/**
	 * Ein echter Wechsel ergibt eine neue Version; dass bestehende Verträge ihre Währung behalten und die Übersicht
	 * umrechnet, prüft {@code VertragControllerTests#haushaltswaehrungAendernRechnetDieUebersichtUm}.
	 */
	@Test
	void waehrungAendern() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(waehrungAendern(haushalt.anmeldung(), "\"ISK\"", "0"))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"waehrung": "ISK", "komponenten": ["PORTFOLIO"], "version": 1}
						""", JsonCompareMode.STRICT));
		assertThat(haushaltRepository.findById(haushalt.haushaltId()))
				.hasValueSatisfying(h -> assertThat(h.getWaehrung()).isEqualTo(Waehrung.ISK));
	}

	@Test
	void dieselbeWaehrungLaesstVersionUnveraendert() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(waehrungAendern(haushalt.anmeldung(), "\"EUR\"", "0"))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"waehrung": "EUR", "komponenten": ["PORTFOLIO"], "version": 0}
						""", JsonCompareMode.STRICT));
		assertThat(haushaltRepository.findById(haushalt.haushaltId()))
				.hasValueSatisfying(h -> assertThat(h.getVersion()).isZero());
	}

	/** Die Version gilt für den ganzen Haushalt (ADR 0034): Eine Änderung der Komponenten macht sie veraltet. */
	@Test
	void waehrungAendernNachKomponentenKonflikt() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);
		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"VERTRAGSUEBERSICHT\"]", "0"))
				.andExpect(status().isOk());

		mockMvc.perform(waehrungAendern(haushalt.anmeldung(), "\"ISK\"", "0"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	/** Und umgekehrt: Eine Änderung der Währung macht die Version der Komponenten veraltet. */
	@Test
	void komponentenAendernNachWaehrungKonflikt() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);
		mockMvc.perform(waehrungAendern(haushalt.anmeldung(), "\"ISK\"", "0")).andExpect(status().isOk());

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"VERTRAGSUEBERSICHT\"]", "0"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	@Test
	void waehrungAendernUnbekannteWaehrungUngueltig() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(waehrungAendern(haushalt.anmeldung(), "\"XAU\"", "0"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("waehrung"))
				.andExpect(jsonPath("$.felder[0].code").value("ErlaubteWaehrung"));
	}

	@Test
	void waehrungAendernOhneVersionUngueltig() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(waehrungAendern(haushalt.anmeldung(), "\"EUR\"", "null"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("version"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	@Test
	void komponentenAendern() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"VERTRAGSUEBERSICHT\", \"FINANZUEBERSICHT\"]", "0"))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{"waehrung": "EUR", "komponenten": ["FINANZUEBERSICHT", "VERTRAGSUEBERSICHT"], "version": 1}
						""", JsonCompareMode.STRICT));
		mockMvc.perform(get("/api/haushalt").with(haushalt.anmeldung()))
				.andExpect(content().json("""
						{"waehrung": "EUR", "komponenten": ["FINANZUEBERSICHT", "VERTRAGSUEBERSICHT"], "version": 1}
						""", JsonCompareMode.STRICT));
	}

	/** Ausschalten sperrt nur den Zugriff; nach dem Einschalten sind die Verträge wieder da. */
	@Test
	void komponenteAusschaltenSperrtZugriffUndBehaeltDaten() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT, Komponente.PORTFOLIO);
		mockMvc.perform(post("/api/vertraege").with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(vertrag(haushalt)))
				.andExpect(status().isCreated());

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"PORTFOLIO\"]", "0")).andExpect(status().isOk());
		mockMvc.perform(get("/api/vertraege").with(haushalt.anmeldung()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"PORTFOLIO\", \"VERTRAGSUEBERSICHT\"]", "1"))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/vertraege").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].anbieter").value("Versicherer"));
	}

	@Test
	void komponentenAendernVeralteteVersionKonflikt() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);
		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"FINANZUEBERSICHT\"]", "0"))
				.andExpect(status().isOk());

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"VERTRAGSUEBERSICHT\"]", "0"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	@Test
	void gleicheKomponentenLassenVersionUnveraendert() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO, Komponente.FINANZUEBERSICHT);

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"PORTFOLIO\", \"FINANZUEBERSICHT\"]", "0"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(0));
		assertThat(haushaltRepository.findById(haushalt.haushaltId()))
				.hasValueSatisfying(h -> assertThat(h.getVersion()).isZero());
	}

	@Test
	void komponentenAendernOhneKomponenteUngueltig() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[]", "0"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("komponenten"))
				.andExpect(jsonPath("$.felder[0].code").value("NotEmpty"));
	}

	/** {@code null} in der Menge lehnt schon Jackson beim Lesen ab, nicht erst die Validierung. */
	@Test
	void komponentenAendernNullInDerListeUngueltig() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"PORTFOLIO\", null]", "0"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void komponentenAendernUnbekannteKomponenteUngueltig() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"KALENDER\"]", "0"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void komponentenAendernOhneVersionUngueltig() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO);

		mockMvc.perform(komponentenAendern(haushalt.anmeldung(), "[\"PORTFOLIO\"]", "null"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("version"))
				.andExpect(jsonPath("$.felder[0].code").value("NotNull"));
	}

	private static RequestPostProcessor anmeldung(UUID nutzerId) {
		return oidcLogin().idToken(token -> token.subject(nutzerId.toString()));
	}

	private static MockHttpServletRequestBuilder einrichten(RequestPostProcessor nutzer, String waehrung,
			String komponenten) {
		return post("/api/haushalt").with(csrf()).with(nutzer)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"waehrung\": %s, \"komponenten\": %s}".formatted(waehrung, komponenten));
	}

	private static MockHttpServletRequestBuilder waehrungAendern(RequestPostProcessor nutzer, String waehrung,
			String version) {
		return put("/api/haushalt/waehrung").with(csrf()).with(nutzer)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"waehrung\": %s, \"version\": %s}".formatted(waehrung, version));
	}

	private static MockHttpServletRequestBuilder komponentenAendern(RequestPostProcessor nutzer, String komponenten,
			String version) {
		return put("/api/haushalt/komponenten").with(csrf()).with(nutzer)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"komponenten\": %s, \"version\": %s}".formatted(komponenten, version));
	}

	/** Mit der Standardkategorie {@code VERSICHERUNG} aus dem Katalog des Haushalts. */
	private String vertrag(TestHaushalt haushalt) {
		return """
				{"anbieter": "Versicherer", "bezeichnung": null, "kategorieId": "%s", "vertragsnummer": null,
				 "waehrung": "EUR", "preise": [{"gueltigAb": "2026-01-01", "betrag": "10.00"}], "zahlweise": "MONATLICH",
				 "zahlungsweg": "LASTSCHRIFT", "einmalkosten": [], "preissteigerung": null, "preisgarantieBis": null,
				 "erinnerungSonderkuendigung": false, "kuendbar": true, "beginn": "2026-01-01", "laufzeitende": null,
				 "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": 0, "gekuendigtZum": null,
				 "notiz": null}
				""".formatted(TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG));
	}

}
