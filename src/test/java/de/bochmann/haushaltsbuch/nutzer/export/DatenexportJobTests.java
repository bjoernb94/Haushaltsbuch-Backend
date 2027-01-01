package de.bochmann.haushaltsbuch.nutzer.export;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.TestNutzer;
import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.anmeldung.Kontoangaben;
import de.bochmann.haushaltsbuch.finanzen.Testibans;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.nutzer.konto.NutzerRepository;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.mail.Mail;
import de.bochmann.haushaltsbuch.shared.mail.Mailversand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.ResourceAccessException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Der Job im Hintergrund (#82), direkt aufgerufen; sein Zeitplan ist in Tests abgeschaltet. Er arbeitet alle fälligen
 * Aufträge ab, auch die anderer Tests, deshalb sucht jeder Test seine Mail am Empfänger.
 */
@IntegrationTest
class DatenexportJobTests {

	private static final String VERTRAG = """
			{"anbieter": "Anbieter, \\"Nord\\"", "bezeichnung": "Tarif %s",
			 "kategorieId": "KATEGORIE", "vertragsnummer": "0012",
			 "waehrung": "EUR", "preise": [{"gueltigAb": "2024-01-01", "betrag": "13.99"}],
			 "zahlweise": "MONATLICH", "zahlungsweg": "KREDITKARTE",
			 "einmalkosten": [{"bezeichnung": "Gerät", "betrag": "49.99", "faelligAm": "2024-01-01"}],
			 "preissteigerung": null, "preisgarantieBis": null, "erinnerungSonderkuendigung": true,
			 "kuendbar": true, "beginn": "2024-01-01", "laufzeitende": null,
			 "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": 1, "gekuendigtZum": null,
			 "notiz": "Zeile eins\\nZeile zwei"}
			""";

	private static final String BANKKONTO = """
			{"bankSchluessel": "ING", "bankName": null, "name": "%s", "kontotyp": "TAGESGELD", "waehrung": "EUR",
			 "iban": "%s", "zinssatz": "2.25"}
			""";

	@Autowired
	private DatenexportJob job;

	@Autowired
	private DatenexportService datenexportService;

	@Autowired
	private NutzerRepository nutzerRepository;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private Identitaetsanbieter identitaetsanbieter;

	@Autowired
	private Mailversand mailversand;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private Clock clock;

	private UUID nutzerId;

	private String email;

	@BeforeEach
	void setUp() {
		nutzerId = TestNutzer.anlegen(jdbc);
		email = "export-" + nutzerId + "@example.org";
		when(identitaetsanbieter.kontoLesen(nutzerId)).thenReturn(new Kontoangaben(email, "Max", "Muster"));
	}

	@Test
	void verschicktProfilUndHaushaltsdaten() throws Exception {
		UUID haushaltId = haushaltService.anlegen(nutzerId, Waehrung.EUR,
				Set.of(Komponente.VERTRAGSUEBERSICHT, Komponente.FINANZUEBERSICHT));
		var eigener = new TestHaushalt(nutzerId, haushaltId);
		UUID vertragId = vertragAnlegen(eigener, VERTRAG.formatted("eigen"));
		String iban = Testibans.deutsch(Testibans.ING, 1234567890L);
		UUID bankkontoId = anlegen(eigener, "/api/finanzen/bankkonten", BANKKONTO.formatted("Eigenes", iban));
		// Ein privates Konto eines anderen Mitglieds gehört nicht in den Export.
		var anderesMitglied = eigener.weiteresMitglied(jdbc);
		anlegen(anderesMitglied, "/api/finanzen/bankkonten",
				BANKKONTO.formatted("Privat anders", Testibans.deutsch(Testibans.ING, 42L)));
		jdbc.sql("""
						INSERT INTO vertrag_unterbrechung (id, vertrag_id, von, bis, art)
						VALUES (?, ?, DATE '2024-02-01', DATE '2024-02-29', 'KUENDIGUNG')""")
				.params(UUID.randomUUID(), vertragId)
				.update();
		// Kronen haben keine Nachkommastellen.
		UUID inKronen = vertragAnlegen(new TestHaushalt(nutzerId, haushaltId), VERTRAG.formatted("island")
				.replace("\"EUR\"", "\"ISK\"").replace("13.99", "1250").replace("49.99", "900"));
		// Daten ausgeschalteter Komponenten gehören dazu.
		jdbc.sql("DELETE FROM haushalt_komponente WHERE haushalt_id = ?").param(haushaltId).update();
		var fremder = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		UUID fremderVertrag = vertragAnlegen(fremder, VERTRAG.formatted("fremd"));
		UUID fremdeKategorie = TestKategorien.eigene(jdbc, fremder.haushaltId(), "Fremde");
		UUID versicherung = TestKategorien.id(jdbc, haushaltId, KategorieSchluessel.VERSICHERUNG);

		datenexportService.anfordern(nutzerId);
		job.ausfuehren();

		Mail mail = einzigeMail();
		assertThat(mail.sprache().getLanguage()).isEqualTo("de");
		assertThat(mail.anhaenge()).singleElement().satisfies(anhang -> {
			assertThat(anhang.dateiname()).matches("haushaltsbuch-export-\\d{4}-\\d{2}-\\d{2}\\.zip");
			assertThat(anhang.typ()).isEqualTo("application/zip");
		});
		Map<String, String> dateien = dateien(mail);
		assertThat(dateien).containsOnlyKeys("LIESMICH.txt", "profil.csv", "haushalt.csv", "kategorien.csv",
				"vertraege.csv", "vertrag_preise.csv", "vertrag_einmalkosten.csv", "vertrag_unterbrechungen.csv",
				"bankkonten.csv", "buchungen.csv", "buchungen_kontoauszuege.csv", "salden.csv",
				"kontoauszuege.csv");
		assertThat(dateien.values()).allSatisfy(inhalt -> assertThat(inhalt).startsWith("\uFEFF"));
		assertThat(dateien.get("LIESMICH.txt")).contains("Formatversion: 1", "- vertraege.csv: deine Verträge")
				.doesNotContain("{");
		assertThat(dateien.get("profil.csv")).contains(nutzerId + ",Max,Muster," + email + ",de,de-DE,");
		assertThat(dateien.get("haushalt.csv")).contains(haushaltId + ",,EUR,,");
		assertThat(dateien.get("kategorien.csv")).contains(versicherung + ",VERSICHERUNG,,AUSGABE,true,true,TUERKIS,false")
				.contains(",GEHALT,,EINNAHME,true,false,GRUEN,false");
		assertThat(dateien.get("vertraege.csv")).contains(vertragId + ",\"Anbieter, \"\"Nord\"\"\",Tarif eigen,"
				+ versicherung + ",0012,EUR,MONATLICH,KREDITKARTE,", "\"Zeile eins\nZeile zwei\"");
		assertThat(dateien.get("vertrag_preise.csv")).contains(vertragId + ",2024-01-01,13.99,EUR,false",
				inKronen + ",2024-01-01,1250,ISK,false");
		assertThat(dateien.get("vertrag_einmalkosten.csv")).contains(vertragId + ",Gerät,2024-01-01,49.99,EUR");
		assertThat(dateien.get("vertrag_unterbrechungen.csv")).contains(vertragId + ",2024-02-01,2024-02-29,KUENDIGUNG");
		assertThat(dateien.get("bankkonten.csv")).contains(bankkontoId + ",ING,ING,Eigenes,TAGESGELD,EUR," + iban
				+ ",2.25,DU,false,").doesNotContain("Privat anders", anderesMitglied.nutzerId().toString());
		assertThat(dateien.values()).allSatisfy(inhalt -> assertThat(inhalt).doesNotContain(
				fremder.haushaltId().toString(), fremder.nutzerId().toString(), fremderVertrag.toString(),
				fremdeKategorie.toString(), "Tarif fremd", "Fremde"));
		assertThat(exportstatus()).isEqualTo("VERSENDET");
	}

	@Test
	void ohneHaushaltNurDasProfilInDerSpracheDesKontos() throws Exception {
		jdbc.sql("UPDATE nutzer SET sprache = 'EN' WHERE id = ?").param(nutzerId).update();

		datenexportService.anfordern(nutzerId);
		job.ausfuehren();

		Mail mail = einzigeMail();
		assertThat(mail.sprache().getLanguage()).isEqualTo("en");
		Map<String, String> dateien = dateien(mail);
		assertThat(dateien).containsOnlyKeys("LIESMICH.txt", "profil.csv");
		assertThat(dateien.get("LIESMICH.txt")).contains("Format version: 1", "- profil.csv: your account");
	}

	/** Versuch, Mail und Log: Keycloak-ID statt E-Mail, und nach drei Versuchen ist Schluss. */
	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void dreiFehlversucheBisFehlgeschlagen(CapturedOutput ausgabe) {
		when(identitaetsanbieter.kontoLesen(nutzerId))
				.thenThrow(new KeycloakNichtErreichbarException(new ResourceAccessException("Read timed out")))
				.thenReturn(new Kontoangaben(email, "Max", "Muster"));
		doThrow(new IllegalStateException("Mail could not be sent."))
				.when(mailversand).senden(argThat(mail -> mail != null && mail.empfaenger().equals(email)));
		datenexportService.anfordern(nutzerId);

		job.ausfuehren();
		assertThat(exportstatus()).isEqualTo("OFFEN");
		// Noch in der Pause: kein weiterer Versuch.
		job.ausfuehren();
		assertThat(versuche()).isOne();

		pauseUeberspringen();
		job.ausfuehren();
		assertThat(exportstatus()).isEqualTo("OFFEN");
		pauseUeberspringen();
		job.ausfuehren();

		assertThat(exportstatus()).isEqualTo("FEHLGESCHLAGEN");
		assertThat(versuche()).isEqualTo(3);
		assertThat(ausgabe.getAll()).contains("Datenexport für Konto " + nutzerId + " gescheitert.")
				.doesNotContain(email);
	}

	/** Was ein beendetes Backend hinterlässt, steht nur in der Datenbank: ein Auftrag mit abgebrochenem Versuch. */
	@Test
	void offenerExportWirdNachNeustartVerschickt() {
		jdbc.sql("""
						INSERT INTO nutzer_datenexport (nutzer_id, status, angefordert_am, versuche, naechster_versuch_am)
						VALUES (?, 'OFFEN', now() - interval '1 hour', 1, now() - interval '59 minutes')""")
				.param(nutzerId)
				.update();

		job.ausfuehren();

		einzigeMail();
		assertThat(exportstatus()).isEqualTo("VERSENDET");
	}

	@Test
	void kontoLoeschenEntferntDenAuftrag() {
		datenexportService.anfordern(nutzerId);

		nutzerRepository.deleteById(nutzerId);
		job.ausfuehren();

		assertThat(jdbc.sql("SELECT count(*) FROM nutzer_datenexport WHERE nutzer_id = ?").param(nutzerId)
				.query(Integer.class).single()).isZero();
		verify(mailversand, never()).senden(argThat(mail -> mail.empfaenger().equals(email)));
	}

	@Test
	void sendetAusserhalbDerTransaktion() {
		haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.VERTRAGSUEBERSICHT));
		var inTransaktion = new LinkedHashMap<String, Boolean>();
		doAnswer(aufruf -> inTransaktion.put(aufruf.<Mail>getArgument(0).empfaenger(),
				TransactionSynchronizationManager.isActualTransactionActive())).when(mailversand).senden(any());

		datenexportService.anfordern(nutzerId);
		job.ausfuehren();

		assertThat(inTransaktion).containsEntry(email, false);
	}

	/** {@code KATEGORIE} im Vertrag wird die Standardkategorie {@code VERSICHERUNG} des Haushalts. */
	private UUID vertragAnlegen(TestHaushalt haushalt, String vertrag) throws Exception {
		return anlegen(haushalt, "/api/vertraege", vertrag.replace("KATEGORIE",
				TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG).toString()));
	}

	private UUID anlegen(TestHaushalt haushalt, String pfad, String body) throws Exception {
		String antwort = mockMvc.perform(post(pfad).with(csrf()).with(haushalt.anmeldung())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return UUID.fromString(JsonPath.read(antwort, "$.id"));
	}

	private Mail einzigeMail() {
		ArgumentCaptor<Mail> mails = ArgumentCaptor.captor();
		verify(mailversand, atLeast(1)).senden(mails.capture());
		List<Mail> eigene = mails.getAllValues().stream().filter(mail -> mail.empfaenger().equals(email)).toList();
		assertThat(eigene).hasSize(1);
		return eigene.getFirst();
	}

	private static Map<String, String> dateien(Mail mail) throws IOException {
		Map<String, String> dateien = new LinkedHashMap<>();
		try (var zip = new ZipInputStream(new ByteArrayInputStream(mail.anhaenge().getFirst().inhalt()))) {
			for (var eintrag = zip.getNextEntry(); eintrag != null; eintrag = zip.getNextEntry()) {
				dateien.put(eintrag.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
			}
		}
		return dateien;
	}

	/** Mit der Uhr der App, nicht mit {@code now()}: Geht die Uhr der Datenbank vor, wäre der Auftrag nicht fällig. */
	private void pauseUeberspringen() {
		jdbc.sql("UPDATE nutzer_datenexport SET naechster_versuch_am = ? WHERE nutzer_id = ?")
				.params(Timestamp.from(clock.instant()), nutzerId).update();
	}

	private String exportstatus() {
		return jdbc.sql("SELECT status FROM nutzer_datenexport WHERE nutzer_id = ?").param(nutzerId)
				.query(String.class).single();
	}

	private int versuche() {
		return jdbc.sql("SELECT versuche FROM nutzer_datenexport WHERE nutzer_id = ?").param(nutzerId)
				.query(Integer.class).single();
	}

}
