package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Eine Anfrage liest den Haushalt (ID, Währung, Komponenten) nur einmal (#251), obwohl Security-Konfiguration, Hibernate
 * und Summen ihn getrennt erfragen. Dass eine Änderung der Komponenten ab der nächsten Anfrage greift, prüft
 * {@code HaushaltControllerTests#komponenteAusschaltenSperrtZugriffUndBehaeltDaten}.
 * <p>
 * Ausnahme von der Regel in {@link IntegrationTest}: Der Spy auf {@link HaushaltStandLeser} erzeugt einen eigenen
 * Kontext. Er ist nur hier nötig, und der Leser ist modulintern, gehört also nicht in die gemeinsame Annotation.
 */
@IntegrationTest
class HaushaltStandAbfrageTests {

	@MockitoSpyBean
	private HaushaltStandLeser leser;

	@Autowired
	private HaushaltStandAbfrage abfrage;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcClient jdbc;

	@AfterEach
	void anfrageBeenden() {
		RequestContextHolder.resetRequestAttributes();
	}

	/** Die Übersicht braucht alle drei: Komponenten (Zugriff), ID (Hibernate) und Währung (Summen). */
	@Test
	void uebersichtLiestHaushaltEinmal() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(get("/api/vertraege/uebersicht").with(haushalt.anmeldung())).andExpect(status().isOk());

		verify(leser, times(1)).lesen(haushalt.nutzerId());
		verify(leser, never()).waehrungLesen(any());
	}

	/** Anlegen öffnet mehrere Sessions (Kategorie prüfen, speichern, Antwort). */
	@Test
	void anlegenLiestHaushaltEinmal() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(post("/api/vertraege").with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(vertrag(haushalt)))
				.andExpect(status().isCreated());

		verify(leser, times(1)).lesen(haushalt.nutzerId());
		verify(leser, never()).waehrungLesen(any());
	}

	@Test
	void jedeAnfrageLiestNeu() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(get("/api/vertraege").with(haushalt.anmeldung())).andExpect(status().isOk());
		mockMvc.perform(get("/api/vertraege").with(haushalt.anmeldung())).andExpect(status().isOk());

		verify(leser, times(2)).lesen(haushalt.nutzerId());
	}

	/**
	 * Ohne Anfrage (Jobs) merkt sich die Abfrage nichts. Spring setzt in Web-Tests auch außerhalb von MockMvc eine
	 * Anfrage ({@code ServletTestExecutionListener}); die wird hier entfernt.
	 */
	@Test
	void ohneAnfrageNichtsGemerkt() {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		RequestContextHolder.resetRequestAttributes();

		abfrage.haushaltVon(haushalt.nutzerId());
		abfrage.komponentenVon(haushalt.nutzerId());
		abfrage.waehrungVon(haushalt.haushaltId());

		verify(leser, times(2)).lesen(haushalt.nutzerId());
		verify(leser).waehrungLesen(haushalt.haushaltId());
	}

	/** Ändert eine Anfrage den Haushalt, gilt danach in derselben Anfrage der neue Stand. */
	@Test
	void aenderungInDerAnfrageVerwirftGemerktes() {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
		assertThat(abfrage.komponentenVon(haushalt.nutzerId())).containsExactly(Komponente.VERTRAGSUEBERSICHT);
		assertThat(abfrage.waehrungVon(haushalt.haushaltId())).contains(Waehrung.EUR);
		clearInvocations(leser);

		haushaltService.komponentenAendern(haushalt.nutzerId(), Set.of(Komponente.PORTFOLIO), 0);
		haushaltService.waehrungAendern(haushalt.nutzerId(), Waehrung.CHF, 1);

		assertThat(abfrage.komponentenVon(haushalt.nutzerId())).containsExactly(Komponente.PORTFOLIO);
		assertThat(abfrage.waehrungVon(haushalt.haushaltId())).contains(Waehrung.CHF);
		verify(leser, times(1)).lesen(haushalt.nutzerId());

		haushaltService.mitgliedEntfernen(haushalt.nutzerId());

		assertThat(abfrage.haushaltVon(haushalt.nutzerId())).isEmpty();
		assertThat(abfrage.komponentenVon(haushalt.nutzerId())).isEmpty();
	}

	/** Nutzer ohne Haushalt (zwischen den Schritten der Registrierung): leer, auch das wird gemerkt. */
	@Test
	void ohneHaushaltLeerUndGemerkt() {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		var ohne = UUID.randomUUID();
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));

		assertThat(abfrage.haushaltVon(ohne)).isEmpty();
		assertThat(abfrage.komponentenVon(ohne)).isEmpty();
		assertThat(abfrage.haushaltVon(haushalt.nutzerId())).contains(haushalt.haushaltId());

		verify(leser, times(1)).lesen(ohne);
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
