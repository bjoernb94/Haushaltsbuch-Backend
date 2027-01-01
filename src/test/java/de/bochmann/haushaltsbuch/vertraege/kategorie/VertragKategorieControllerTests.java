package de.bochmann.haushaltsbuch.vertraege.kategorie;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.kategorien.Kategorieart;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Die Auswahlliste der heutigen SPA aus dem Katalog des Haushalts (bis #416). */
@IntegrationTest
class VertragKategorieControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	/** Nur die sieben Schlüssel, die die heutige SPA kennt, in ihrer Reihenfolge; die neuen fehlen. */
	@Test
	void liefertBisherigeStandardkategorienAusDemEigenenKatalog() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);

		mockMvc.perform(get("/api/vertraege/kategorien").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].schluessel").value(contains("STREAMING_ABOS", "SOFTWARE_APPS",
						"VERSICHERUNG", "MOBILFUNK_INTERNET", "MITGLIEDSCHAFTEN", "GEBUEHREN_BEITRAEGE", "SONSTIGES")))
				.andExpect(jsonPath("$[2].id").value(
						TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG).toString()))
				.andExpect(jsonPath("$[2].farbe").value("TUERKIS"))
				.andExpect(jsonPath("$[0].name").doesNotExist());
	}

	/** Eigene nach den Standardkategorien; nur für Buchungen und ausgeblendete fehlen. */
	@Test
	void eigeneFuerVertraegeDanach() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		UUID haushaltId = haushalt.haushaltId();
		TestKategorien.eigene(jdbc, haushaltId, "Haustier");
		TestKategorien.eigene(jdbc, haushaltId, "Auto");
		UUID nurBuchungen = TestKategorien.eigene(jdbc, haushaltId, "Bargeld", Kategorieart.AUSGABE, true, false,
				false);
		UUID ausgeblendet = TestKategorien.eigene(jdbc, haushaltId, "Alt", Kategorieart.AUSGABE, true, true, true);

		mockMvc.perform(get("/api/vertraege/kategorien").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$[7].name").value("Auto"))
				.andExpect(jsonPath("$[8].name").value("Haustier"))
				.andExpect(jsonPath("$.length()").value(9))
				.andExpect(jsonPath("$[*].id").value(not(hasItem(nurBuchungen.toString()))))
				.andExpect(jsonPath("$[*].id").value(not(hasItem(ausgeblendet.toString()))));
	}

	@Test
	void kategorienAndererHaushalteFehlen() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		var anderer = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		UUID fremde = TestKategorien.eigene(jdbc, anderer.haushaltId(), "Fremd");

		mockMvc.perform(get("/api/vertraege/kategorien").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.length()").value(7))
				.andExpect(jsonPath("$[*].id").value(not(hasItem(fremde.toString()))))
				.andExpect(jsonPath("$[*].id").value(not(hasItem(
						TestKategorien.id(jdbc, anderer.haushaltId(), KategorieSchluessel.VERSICHERUNG).toString()))));
	}

	@Test
	void ohneGebuchteKomponenteVerboten() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		mockMvc.perform(get("/api/vertraege/kategorien").with(haushalt.anmeldung()))
				.andExpect(status().isForbidden());
	}

}
