package de.bochmann.haushaltsbuch.nutzer.export;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestNutzer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Export anfordern und Stand lesen (#82); den Versand prüft {@link DatenexportJobTests}. */
@IntegrationTest
class DatenexportControllerTests {

	private static final String PFAD = "/api/nutzer/ich/export";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private DatenexportService datenexportService;

	@Autowired
	private JdbcClient jdbc;

	private UUID nutzerId;

	@BeforeEach
	void setUp() {
		nutzerId = TestNutzer.anlegen(jdbc);
	}

	@Test
	void ohneExportKeiner() throws Exception {
		stand().andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("KEINER"))
				.andExpect(jsonPath("$.angefordertAm").value(nullValue()))
				.andExpect(jsonPath("$.erneutMoeglichAb").value(nullValue()));
	}

	@Test
	void zweiteAnforderungLaesstDenOffenenExport() throws Exception {
		anfordern().andExpect(status().isAccepted())
				.andExpect(jsonPath("$.status").value("OFFEN"))
				.andExpect(jsonPath("$.angefordertAm").isNotEmpty())
				.andExpect(jsonPath("$.erneutMoeglichAb").value(nullValue()));
		// Aus der Datenbank, die Mikrosekunden statt Nanosekunden speichert.
		String angefordertAm = JsonPath.read(stand().andReturn().getResponse().getContentAsString(), "$.angefordertAm");

		anfordern().andExpect(status().isAccepted())
				.andExpect(jsonPath("$.status").value("OFFEN"))
				.andExpect(jsonPath("$.angefordertAm").value(angefordertAm));
	}

	/** Beide bekommen dieselbe Antwort, keine 409. */
	@Test
	void gleichzeitigeAnforderungenErgebenEinenExport() throws Exception {
		var eine = CompletableFuture.supplyAsync(() -> datenexportService.anfordern(nutzerId));
		var andere = CompletableFuture.supplyAsync(() -> datenexportService.anfordern(nutzerId));

		assertThat(eine.get(10, TimeUnit.SECONDS).status()).isEqualTo(Exportstatus.OFFEN);
		assertThat(andere.get(10, TimeUnit.SECONDS).status()).isEqualTo(Exportstatus.OFFEN);
	}

	@Test
	void innerhalbVon24StundenNachDemVersandZuFrueh() throws Exception {
		anfordern();
		setze("status = 'VERSENDET', versendet_am = TIMESTAMPTZ '2100-01-01T10:00:00Z'");

		anfordern().andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.code").value("EXPORT_ZU_FRUEH"));
		stand().andExpect(jsonPath("$.status").value("VERSENDET"))
				.andExpect(jsonPath("$.erneutMoeglichAb").value("2100-01-02T10:00:00Z"));

		setze("versendet_am = now() - interval '23 hours'");
		anfordern().andExpect(status().isTooManyRequests());

		setze("versendet_am = now() - interval '25 hours'");
		anfordern().andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("OFFEN"));
	}

	@Test
	void nachFehlschlagSofortWieder() throws Exception {
		anfordern();
		setze("status = 'FEHLGESCHLAGEN', versuche = 3");

		anfordern().andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("OFFEN"));
	}

	@Test
	void nurAngemeldet() throws Exception {
		mockMvc.perform(get(PFAD)).andExpect(status().isUnauthorized());
		mockMvc.perform(post(PFAD).with(csrf())).andExpect(status().isUnauthorized());
	}

	private ResultActions anfordern() throws Exception {
		return mockMvc.perform(post(PFAD).with(csrf()).with(anmeldung()));
	}

	private ResultActions stand() throws Exception {
		return mockMvc.perform(get(PFAD).with(anmeldung()));
	}

	private RequestPostProcessor anmeldung() {
		return oidcLogin().idToken(token -> token.subject(nutzerId.toString()));
	}

	private void setze(String werte) {
		jdbc.sql("UPDATE nutzer_datenexport SET " + werte + " WHERE nutzer_id = ?").param(nutzerId).update();
	}

}
