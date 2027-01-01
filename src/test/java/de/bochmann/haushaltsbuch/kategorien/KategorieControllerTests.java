package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.shared.Komponente;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class KategorieControllerTests {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Test
	void liefertDenKatalogMitAllenAngaben() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		UUID ausgeblendet = TestKategorien.eigene(jdbc, haushalt.haushaltId(), "Alt", Kategorieart.AUSGABE, true,
				false, true);

		mockMvc.perform(get("/api/kategorien").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(16))
				.andExpect(jsonPath("$[2].id").value(
						TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG).toString()))
				.andExpect(jsonPath("$[2].version").value(0))
				.andExpect(jsonPath("$[2].schluessel").value("VERSICHERUNG"))
				.andExpect(jsonPath("$[2].name").doesNotExist())
				.andExpect(jsonPath("$[2].art").value("AUSGABE"))
				.andExpect(jsonPath("$[2].fuerBuchungen").value(true))
				.andExpect(jsonPath("$[2].fuerVertraege").value(true))
				.andExpect(jsonPath("$[2].farbe").value("TUERKIS"))
				.andExpect(jsonPath("$[2].ausgeblendet").value(false))
				.andExpect(jsonPath("$[13].id").value(ausgeblendet.toString()))
				.andExpect(jsonPath("$[13].name").value("Alt"))
				.andExpect(jsonPath("$[13].ausgeblendet").value(true))
				.andExpect(jsonPath("$[14].schluessel").value("GEHALT"))
				.andExpect(jsonPath("$[15].schluessel").value("UMBUCHUNG"));
	}

	/** Der Katalog gehört zu Verträgen und Buchungen, eine der beiden Komponenten reicht. */
	@Test
	void mitFinanzuebersichtErreichbar() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.FINANZUEBERSICHT);

		mockMvc.perform(get("/api/kategorien").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(15));
	}

	@Test
	void ohneVertragsUndFinanzuebersichtVerboten() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.PORTFOLIO, Komponente.VERSORGUNGSVERTRAEGE);

		mockMvc.perform(get("/api/kategorien").with(haushalt.anmeldung()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("KEIN_ZUGRIFF"));
	}

	@Test
	void ohneAnmeldungNichtAngemeldet() throws Exception {
		mockMvc.perform(get("/api/kategorien"))
				.andExpect(status().isUnauthorized());
	}

	/**
	 * Trennung der Haushalte: Kategorien eines anderen Haushalts fehlen. Ändern mit einer fremden ID:
	 * {@link KategorieBearbeitungTests}; dass eine fremde ID als unbekannt gilt, prüfen außerdem {@code KategorienTests}
	 * und das Speichern eines Vertrags ({@code VertragServiceTests}).
	 */
	@Test
	void kategorienAndererHaushalteFehlen() throws Exception {
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		var anderer = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		UUID fremde = TestKategorien.eigene(jdbc, anderer.haushaltId(), "Fremd");

		mockMvc.perform(get("/api/kategorien").with(haushalt.anmeldung()))
				.andExpect(jsonPath("$.length()").value(15))
				.andExpect(jsonPath("$[*].id").value(not(hasItem(fremde.toString()))))
				.andExpect(jsonPath("$[*].id").value(not(hasItem(
						TestKategorien.id(jdbc, anderer.haushaltId(), KategorieSchluessel.SONSTIGES).toString()))));
	}

}
