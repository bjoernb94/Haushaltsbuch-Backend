package de.bochmann.haushaltsbuch.shared.openapi;

import com.jayway.jsonpath.JsonPath;
import de.bochmann.haushaltsbuch.IntegrationTest;
import de.bochmann.haushaltsbuch.TestHaushalt;
import de.bochmann.haushaltsbuch.TestKategorien;
import de.bochmann.haushaltsbuch.haushalt.HaushaltService;
import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahl;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.eingabe.Unbereinigt;
import de.bochmann.haushaltsbuch.shared.fehler.Regelparameter;
import de.bochmann.haushaltsbuch.shared.zeit.Datum;
import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import jakarta.validation.Validator;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import jakarta.validation.metadata.ConstraintDescriptor;
import jakarta.validation.metadata.ContainerElementTypeDescriptor;
import jakarta.validation.metadata.PropertyDescriptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * OpenAPI-Beschreibung der API ({@link OpenApiConfig} und die Klassen, die sie registriert). Wie die Modul-Doku eingecheckt; die GitHub
 * Action schlägt fehl, wenn {@code docs/openapi.json} nicht dem Build entspricht.
 */
@IntegrationTest
@SuppressWarnings("unchecked")
class OpenApiExportTests {

	private static final Path DATEI = Path.of("docs/openapi.json");

	private static final Path API_DOKU = Path.of("docs/api.md");

	private static final Set<String> HTTP_METHODEN = Set.of("get", "put", "post", "delete", "patch", "head", "options");

	private static final Pattern ERSTE_SPALTE_IN_BACKTICKS = Pattern.compile("\\|\\s*`([^`]+)`");

	private static final JsonMapper JSON = JsonMapper.builder().build();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private Clock clock;

	@Autowired
	private Validator validator;

	/** Der von Spring Boot, mit {@code Textbereinigung}. */
	@Autowired
	private JsonMapper jsonMapper;

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping handlerMapping;

	/** Schreibt die Beschreibung nach {@code docs/openapi.json}; ändert sich die API, zeigt der Diff das. */
	@Test
	void schreibtBeschreibung() throws Exception {
		String json = mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		Files.writeString(DATEI, json.strip() + "\n");
	}

	@Test
	void beschreibtAnmeldung() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				// Öffentlich, aber schreibend: nur CSRF-Token.
				.andExpect(jsonPath("$.paths['/api/anmeldung'].post.security[0].csrf").exists())
				.andExpect(jsonPath("$.paths['/api/anmeldung'].post.security[0].session").doesNotExist())
				// Öffentlich: 401 nur mit eigenem Code (falsches Passwort), nie NICHT_ANGEMELDET.
				.andExpect(jsonPath("$.paths['/api/anmeldung'].post.responses.401.content['application/problem+json'].schema.allOf[1].properties.code.enum")
						.value(contains("ANMELDUNG_UNGUELTIG")))
				// Lesend mit Anmeldung: nur Session.
				.andExpect(jsonPath("$.paths['/api/nutzer/ich'].get.security[0].session").exists())
				.andExpect(jsonPath("$.paths['/api/nutzer/ich'].get.security[0].csrf").doesNotExist())
				// Abmeldung kommt aus der Filterkette und antwortet auch ohne Anmeldung mit 204.
				.andExpect(jsonPath("$.paths['/api/abmeldung'].post.security[0].csrf").exists())
				.andExpect(jsonPath("$.paths['/api/abmeldung'].post.responses.204").exists())
				.andExpect(jsonPath("$.paths['/api/abmeldung'].post.responses.401").doesNotExist())
				.andExpect(jsonPath("$.servers[*].url", contains("/")));
	}

	@Test
	void beschreibtFehlerantworten() throws Exception {
		String problem = "#/components/schemas/Problem";
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(jsonPath("$.paths['/api/nutzer/ich'].get.responses.401.content['application/problem+json'].schema.allOf[0].$ref")
						.value(problem))
				.andExpect(jsonPath("$.paths['/api/nutzer/ich'].get.responses.401.content['application/problem+json'].schema.allOf[1].properties.code.enum")
						.value(contains("NICHT_ANGEMELDET")))
				// KEIN_ZUGRIFF nur unter den Pfaden der Komponenten, CSRF nur bei schreibenden Anfragen.
				.andExpect(jsonPath("$.paths['/api/nutzer/ich'].get.responses.403").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/nutzer/ich'].get.responses.400").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/nutzer/ich'].get.responses.500.description")
						.value("Internal Server Error: INTERNER_FEHLER."))
				.andExpect(jsonPath("$.paths['/api/vertraege'].get.responses.403.content['application/problem+json'].schema.allOf[1].properties.code.enum")
						.value(contains("KEIN_ZUGRIFF")))
				.andExpect(jsonPath("$.paths['/api/registrierung'].post.responses.400.content['application/problem+json'].schema.allOf[0].$ref")
						.value(problem))
				.andExpect(jsonPath("$.components.schemas.Problem.properties.code").exists())
				.andExpect(jsonPath("$.components.schemas.Problem.properties.felder.items.$ref")
						.value("#/components/schemas/Feldfehler"))
				// Sonst erzeugt openapi-typescript Record<string, never> statt beliebiger Attribute.
				.andExpect(jsonPath("$.components.schemas.Feldfehler.properties.parameter.additionalProperties").value(true));
	}

	/** Eigene Codes aus {@link Fehlerantwort} stehen neben den allgemeinen desselben Status. */
	@Test
	void beschreibtEigeneFehlercodes() throws Exception {
		String codes = "content['application/problem+json'].schema.allOf[1].properties.code.enum";
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(jsonPath("$.paths['/api/anmeldung'].post.responses.401." + codes).value(contains("ANMELDUNG_UNGUELTIG")))
				.andExpect(jsonPath("$.paths['/api/anmeldung'].post.responses.403." + codes).value(contains(
						"ANMELDUNG_GESPERRT", "ANMELDUNG_NICHT_EINGERICHTET", "CSRF_TOKEN_UNGUELTIG", "KONTO_UNVOLLSTAENDIG")))
				.andExpect(jsonPath("$.paths['/api/anmeldung'].post.responses.403.description").value(
						"Forbidden: ANMELDUNG_GESPERRT, ANMELDUNG_NICHT_EINGERICHTET, CSRF_TOKEN_UNGUELTIG, KONTO_UNVOLLSTAENDIG."))
				.andExpect(jsonPath("$.paths['/api/anmeldung'].post.responses.503." + codes).value(contains("KEYCLOAK_NICHT_ERREICHBAR")))
				.andExpect(jsonPath("$.paths['/api/registrierung'].post.responses.400." + codes)
						.value(contains("ANFRAGE_UNGUELTIG", "REGISTRIERUNG_ABGELEHNT", "VALIDIERUNG")))
				.andExpect(jsonPath("$.paths['/api/registrierung'].post.responses.409." + codes).value(contains("EMAIL_BEREITS_VERGEBEN")))
				.andExpect(jsonPath("$.paths['/api/nutzer/passwortrichtlinie'].get.responses.503." + codes)
						.value(contains("KEYCLOAK_NICHT_ERREICHBAR")))
				.andExpect(jsonPath("$.paths['/api/haushalt'].get.responses.404." + codes).value(contains("KEIN_HAUSHALT")))
				.andExpect(jsonPath("$.paths['/api/haushalt'].post.responses.409." + codes).value(contains("KONFLIKT")))
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}/wiederaufnahme'].post.responses.409." + codes)
						.value(contains("KONFLIKT", "WIEDERAUFNAHME_NICHT_MOEGLICH")))
				// Nur intern, um die Annotationen bis zum Zusammenführen zu merken.
				.andExpect(jsonPath("$.paths[*][*]['x-fehlerantworten']").isEmpty());
	}

	/**
	 * Was ein Code bedeutet, steht nur in der Doku; jeder Code der Beschreibung muss dort vorkommen, sonst fehlt der
	 * SPA die Erklärung.
	 */
	@Test
	void jederFehlercodeIstDokumentiert() throws Exception {
		Set<String> codes = new TreeSet<>(JsonPath.<List<String>>read(beschreibung(),
				"$.paths[*][*].responses[*].content['application/problem+json'].schema.allOf[1].properties.code.enum[*]"));
		StringBuilder doku = new StringBuilder(Files.readString(Path.of("docs/api.md")));
		try (var dateien = Files.list(Path.of("docs/api"))) {
			for (Path datei : dateien.filter(datei -> datei.toString().endsWith(".md")).toList()) {
				doku.append(Files.readString(datei));
			}
		}

		assertThat(codes).contains("VALIDIERUNG", "INTERNER_FEHLER", "EMAIL_BEREITS_VERGEBEN", "WIEDERAUFNAHME_NICHT_MOEGLICH");
		assertThat(codes).allSatisfy(code -> assertThat(doku).as("`%s` in docs/api.md oder docs/api/*.md", code)
				.contains("`" + code + "`"));
	}

	/**
	 * Die Tabelle „Endpunkte“ in {@code docs/api.md} nennt genau die Endpunkte der Beschreibung; {@code /actuator}
	 * steht nicht in der Beschreibung und ist ausgenommen.
	 */
	@Test
	void jederEndpunktStehtInDerApiDoku() throws Exception {
		Map<String, Map<String, Object>> pfade = (Map<String, Map<String, Object>>) beschreibung().get("paths");
		List<String> beschrieben = new ArrayList<>();
		pfade.forEach((pfad, operationen) -> operationen.keySet().stream()
				.filter(HTTP_METHODEN::contains)
				.forEach(methode -> beschrieben.add(methode.toUpperCase(Locale.ROOT) + " " + pfad)));
		List<String> dokumentiert = abschnitt("## Endpunkte").stream()
				.map(zeile -> ERSTE_SPALTE_IN_BACKTICKS.matcher(zeile))
				.filter(Matcher::lookingAt)
				.map(treffer -> treffer.group(1))
				.filter(endpunkt -> !endpunkt.contains("/actuator"))
				.toList();

		assertThat(beschrieben).contains("POST /api/anmeldung", "GET /api/vertraege/{id}");
		assertThat(dokumentiert).as("Tabelle „Endpunkte“ in docs/api.md").containsExactlyInAnyOrderElementsOf(beschrieben);
	}

	/**
	 * Jede Komponente mit Endpunkten hat {@code docs/api/<modul>.md} und eine Zeile in der Tabelle der Fachmodule am
	 * Anfang von {@code docs/api.md}.
	 */
	@Test
	void jedesFachmodulHatEinApiDokument() throws Exception {
		Set<String> pfade = ((Map<String, Object>) beschreibung().get("paths")).keySet();
		List<String> fachmodule = abschnitt("# API für die SPA");
		List<Komponente> mitEndpunkten = Arrays.stream(Komponente.values())
				.filter(komponente -> pfade.stream().anyMatch(pfad -> pfad.equals(komponente.apiPfad())
						|| pfad.startsWith(komponente.apiPfad() + "/")))
				.toList();

		assertThat(mitEndpunkten).contains(Komponente.VERTRAGSUEBERSICHT);
		assertThat(mitEndpunkten).allSatisfy(komponente -> {
			String dokument = "api/" + komponente.apiPfad().substring(komponente.apiPfad().lastIndexOf('/') + 1) + ".md";
			assertThat(Path.of("docs", dokument)).as("Dokument zu %s", komponente).isRegularFile();
			assertThat(fachmodule).as("Zeile zu %s mit Link auf %s in der Tabelle der Fachmodule in docs/api.md",
							komponente, dokument)
					.anyMatch(zeile -> zeile.contains("`" + komponente.name() + "`") && zeile.contains("](" + dokument + ")"));
		});
	}

	@Test
	void beschreibtFachendpunkteWieSieAntworten() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(jsonPath("$.paths['/api/vertraege'].post.responses.201").exists())
				.andExpect(jsonPath("$.paths['/api/vertraege'].post.responses.200").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].get.parameters[0].schema.format").value("uuid"))
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].get.responses.400").exists())
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].get.responses.404").exists())
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].get.responses.409").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].put.responses.409").exists())
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].delete.responses.204").exists())
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].delete.responses.200").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].delete.responses.409").exists())
				// Version im Body: auch eine Aktion per POST kann veraltet sein, Anlegen nicht.
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}/wiederaufnahme'].post.responses.409").exists())
				.andExpect(jsonPath("$.paths['/api/vertraege'].post.responses.409").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/vertraege/vorschau'].post.responses.409").doesNotExist())
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].delete.parameters[?(@.name == 'version')].required")
						.value(contains(true)))
				.andExpect(jsonPath("$.paths['/api/vertraege/{id}'].put.requestBody.content['application/json'].schema.$ref")
						.value("#/components/schemas/VertragAenderung"))
				.andExpect(jsonPath("$.components.schemas.VertragAenderung.required").value(hasItem("version")))
				.andExpect(jsonPath("$.components.schemas.VertragAnfrage.properties.version").doesNotExist())
				// Beträge im Vertrag sind Dezimal-Strings (ADR 0037), die Währung steht einmal am Vertrag (ADR 0030).
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.betrag.type").value("string"))
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.betrag.pattern")
						.value(Dezimalzahlen.MUSTER))
				.andExpect(jsonPath("$.components.schemas.VertragAntwort.properties.betrag.type").value("string"))
				.andExpect(jsonPath("$.components.schemas.VertragAntwort.properties.betrag.pattern")
						.value(Dezimalzahlen.MUSTER))
				// Datumswerte in Anfragen sind Strings mit Feldregel (ADR 0038), in der OpenAPI wie LocalDate mit Muster.
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.gueltigAb.format").value("date"))
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.gueltigAb.pattern")
						.value(Datumswerte.MUSTER))
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.gueltigAb['x-regeln'][*].code")
						.value(contains("Datum", "NotNull", "PlausiblesDatum")))
				.andExpect(jsonPath("$.components.schemas.Betrag.properties.wert.type").value("string"))
				.andExpect(jsonPath("$.components.schemas.Betrag.properties.waehrung.$ref")
						.value("#/components/schemas/Waehrung"));
	}

	@Test
	void beschreibtEnumsAlsEigeneSchemas() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(jsonPath("$.components.schemas.Zahlweise.enum").isArray())
				.andExpect(jsonPath("$.components.schemas.Komponente.enum").isArray())
				.andExpect(jsonPath("$.components.schemas.VertragAntwort.properties.zahlweise.$ref")
						.value("#/components/schemas/Zahlweise"))
				// Nullable: Verweis oder null.
				.andExpect(jsonPath("$.components.schemas.VertragAntwort.properties.zahlungsweg.oneOf[0].$ref")
						.value("#/components/schemas/Zahlungsweg"))
				.andExpect(jsonPath("$.components.schemas.VertragAntwort.properties.zahlungsweg.oneOf[1].type").value("null"))
				.andExpect(jsonPath("$.components.schemas.KategorieSchluessel.enum").value(hasItem("VERSICHERUNG")))
				// In Anfragen ein String mit ErlaubteWaehrung, beschrieben wie in Antworten.
				.andExpect(jsonPath("$.components.schemas.Waehrung.enum").value(contains("EUR", "USD", "GBP", "CHF", "DKK", "SEK",
						"NOK", "PLN", "CZK", "HUF", "RON", "ISK", "TRY")))
				.andExpect(jsonPath("$.components.schemas.VertragAnfrage.properties.waehrung.$ref")
						.value("#/components/schemas/Waehrung"))
				.andExpect(jsonPath("$.components.schemas.VertragAntwort.properties.waehrung.$ref")
						.value("#/components/schemas/Waehrung"))
				// Sprache und Format: Tags statt Namen der Konstanten, in Anfragen wie bei der Währung.
				.andExpect(jsonPath("$.components.schemas.Sprache.enum").value(contains("de", "en")))
				.andExpect(jsonPath("$.components.schemas.Format.enum").value(contains("de-DE", "en-GB", "en-US")))
				.andExpect(jsonPath("$.components.schemas.ProfilAntwort.properties.sprache.$ref")
						.value("#/components/schemas/Sprache"))
				.andExpect(jsonPath("$.components.schemas.NutzerSpracheAenderung.properties.sprache.$ref")
						.value("#/components/schemas/Sprache"))
				.andExpect(jsonPath("$.components.schemas.RegistrierungAnfrage.properties.format.$ref")
						.value("#/components/schemas/Format"));
	}

	@Test
	void inErfolgsantwortenIstJedesFeldPflicht() throws Exception {
		Map<String, Object> api = beschreibung();
		Set<String> namen = new TreeSet<>();
		for (Map<String, Object> eintrag : JsonPath.<List<Map<String, Object>>>read(api, "$.paths[*][*].responses")) {
			eintrag.forEach((status, antwort) -> {
				if (status.startsWith("2")) {
					sammleSchemas(antwort, schemas(api), namen);
				}
			});
		}

		assertThat(namen).contains("VertragAntwort", "VertragBerechnet", "Kuendigung", "AnstehendeKuendigung", "Betrag",
				"ProfilAntwort", "VertragKategorieAntwort").doesNotContain("Problem", "Feldfehler");
		for (String name : namen) {
			if (schemas(api).get(name).get("properties") instanceof Map<?, ?> felder) {
				assertThat((List<String>) schemas(api).get(name).get("required")).as(name)
						.containsExactlyInAnyOrderElementsOf((Set<String>) felder.keySet());
			}
		}
	}

	@Test
	void inAnfragenIstNullableWasNichtPflichtIst() throws Exception {
		Map<String, Object> api = beschreibung();
		Set<String> namen = new TreeSet<>();
		sammleSchemas(JsonPath.read(api, "$.paths[*][*].requestBody"), schemas(api), namen);

		assertThat(namen).contains("VertragAnfrage", "VertragAenderung", "VertragVorschauAnfrage", "VertragPreisAnfrage");
		for (String name : namen) {
			if (schemas(api).get(name).get("properties") instanceof Map<?, ?> felder) {
				var pflicht = (List<String>) schemas(api).get(name).getOrDefault("required", List.of());
				felder.forEach((feld, schema) -> assertThat(nullable((Map<String, Object>) schema)).as(name + "." + feld)
						.isEqualTo(!pflicht.contains(feld)));
			}
		}
	}

	/**
	 * Was {@code required} ist, prüft auch eine Regel ({@code NotNull} oder {@code NotEmpty}), damit ein fehlender Wert
	 * ein Feldfehler ist und die SPA alle Pflichtfelder aus {@code x-regeln} kennt (#208).
	 */
	@Test
	void jedesPflichtfeldEinerAnfrageHatEineRegel() throws Exception {
		Map<String, Object> api = beschreibung();
		Set<String> namen = new TreeSet<>();
		sammleSchemas(JsonPath.read(api, "$.paths[*][*].requestBody"), schemas(api), namen);

		assertThat(namen).contains("RegistrierungAnfrage", "VertragAnfrage", "VertragPreisAnfrage");
		for (String name : namen) {
			var felder = (Map<String, Map<String, Object>>) schemas(api).get(name).get("properties");
			for (String pflicht : (List<String>) schemas(api).get(name).getOrDefault("required", List.of())) {
				assertThat(regeln(felder.get(pflicht))).as(name + "." + pflicht)
						.extracting(regel -> regel.get("code"))
						.containsAnyOf("NotNull", "NotEmpty");
			}
		}
	}

	/** Muster der E-Mail als Standardangabe und als Parameter der Regel, für die SPA (#208). */
	@Test
	void beschreibtMusterDerEmail() throws Exception {
		Map<String, Object> email = JsonPath.read(beschreibung(), "$.components.schemas.RegistrierungAnfrage.properties.email");

		assertThat((String) email.get("pattern")).startsWith("^").endsWith("$");
		assertThat(regeln(email)).filteredOn(regel -> "Email".equals(regel.get("code")))
				.extracting(regel -> ((Map<String, Object>) regel.get("parameter")).get("regexp"))
				.containsExactly(email.get("pattern"));
	}

	/** {@code min = 0} von {@code @Size(max = …)} sagt nichts; springdoc schriebe es trotzdem. */
	@Test
	void keineMindestlaengeNull() throws Exception {
		Map<String, Object> api = beschreibung();

		assertThat(JsonPath.<List<Object>>read(api, "$..minLength")).doesNotContain(0);
		assertThat(JsonPath.<List<Object>>read(api, "$..minItems")).doesNotContain(0);
	}

	/** Fällt auf, wenn an einem Feld {@code @Nullable} vergessen wurde: Die Beschreibung wäre dann falsch. */
	@Test
	void jedesNullInEinerAntwortIstBeschrieben() throws Exception {
		Map<String, Object> api = beschreibung();
		var haushalt = TestHaushalt.anlegen(haushaltService, Komponente.VERTRAGSUEBERSICHT);
		UUID kategorie = TestKategorien.id(jdbc, haushalt.haushaltId(), KategorieSchluessel.VERSICHERUNG);
		LocalDate heute = LocalDate.now(clock);
		String nurPflichtfelder = """
				{"anbieter": "Streamingdienst", "kategorieId": "%s", "waehrung": "EUR",
				 "preise": [{"gueltigAb": "%2$s", "betrag": "10"}],
				 "zahlweise": "MONATLICH", "beginn": "%2$s", "einmalkosten": [], "erinnerungSonderkuendigung": true,
				 "kuendbar": true%3$s}
				""";

		for (String zusatz : List.of("",
				// Beendet, mit Vertragsende.
				", \"gekuendigtZum\": \"%s\"".formatted(heute.minusDays(1)),
				// Mit Kündigungsfrist, erscheint auch in der Übersicht.
				", \"laufzeitende\": \"%s\", \"verlaengerung\": \"ZWOELF_MONATE\"".formatted(heute.plusMonths(6)),
				// Mit Preissteigerung in Prozent (ohne Betrag) und Garantie: Prognose und Preisverlauf.
				", \"preissteigerung\": {\"art\": \"PROZENT\", \"prozent\": \"2.5\", \"rhythmus\": \"JAEHRLICH\", \"naechsteAm\": \"%s\"}, \"preisgarantieBis\": \"%s\""
						.formatted(heute.plusMonths(2), heute.plusMonths(1)))) {
			String antwort = mockMvc.perform(post("/api/vertraege").with(csrf()).with(haushalt.anmeldung())
							.contentType(MediaType.APPLICATION_JSON)
							.content(nurPflichtfelder.formatted(kategorie, heute.minusYears(1), zusatz)))
					.andExpect(status().isCreated())
					.andReturn().getResponse().getContentAsString();
			pruefeNull(JsonPath.read(antwort, "$"), Map.of("$ref", "#/components/schemas/VertragAntwort"), schemas(api),
					"VertragAntwort");
		}
		String uebersicht = mockMvc.perform(get("/api/vertraege/uebersicht").with(haushalt.anmeldung()))
				.andExpect(status().isOk())
				// Die Frist muss wirklich dabei sein, sonst prüft der Test AnstehendeKuendigung nicht.
				.andExpect(jsonPath("$.naechsteKuendigungsfristen.length()").value(1))
				.andReturn().getResponse().getContentAsString();
		pruefeNull(JsonPath.read(uebersicht, "$"), Map.of("$ref", "#/components/schemas/VertragsuebersichtAntwort"),
				schemas(api), "VertragsuebersichtAntwort");
		// Die Vorschau eines leeren und eines halb ausgefüllten Formulars: fast alles null.
		for (String formular : List.of("{\"kuendbar\": true}", """
				{"kuendbar": true, "zahlweise": "MONATLICH", "anteilProzent": "50",
				 "preise": [{"betrag": "10"}]}""")) {
			String vorschau = mockMvc.perform(post("/api/vertraege/vorschau").with(csrf()).with(haushalt.anmeldung())
							.contentType(MediaType.APPLICATION_JSON)
							.content(formular))
					.andExpect(status().isOk())
					.andReturn().getResponse().getContentAsString();
			pruefeNull(JsonPath.read(vorschau, "$"), Map.of("$ref", "#/components/schemas/VertragVorschauAntwort"),
					schemas(api), "VertragVorschauAntwort");
		}
	}

	/**
	 * Jede Feldregel jeder Anfrage steht in der OpenAPI, damit die SPA sie vorab prüfen kann (ADR 0025): in
	 * {@code x-regeln} mit denselben {@code parameter}n wie im Feldfehler, Regeln an Listeneinträgen an {@code items}.
	 * Die Anfragen kommen aus den Controllern, nicht aus der Beschreibung, damit auch eine fehlende auffällt.
	 */
	@Test
	void jedeFeldregelIstBeschrieben() throws Exception {
		Map<String, Map<String, Object>> schemas = schemas(beschreibung());
		Set<Class<?>> klassen = anfrageklassen();
		assertThat(klassen).extracting(Class::getSimpleName)
				.contains("VertragAnfrage", "VertragPreisAnfrage", "VertragVorschauPreis", "RegistrierungAnfrage");

		for (Class<?> klasse : klassen) {
			var felder = (Map<String, Map<String, Object>>) schemas.get(klasse.getSimpleName()).get("properties");
			for (PropertyDescriptor eigenschaft : validator.getConstraintsForClass(klasse).getConstrainedProperties()) {
				String pfad = klasse.getSimpleName() + "." + eigenschaft.getPropertyName();
				Map<String, Object> feld = felder.get(eigenschaft.getPropertyName());
				assertThat(feld).as(pfad).isNotNull();
				var constraints = Regelparameter.einzelregeln(eigenschaft.getConstraintDescriptors());
				assertThat(regeln(feld)).as(pfad).containsExactlyInAnyOrderElementsOf(regeln(constraints));
				constraints.forEach(constraint -> pruefeStandardangabe(feld, constraint, pfad));
				for (var eintrag : eigenschaft.getConstrainedContainerElementTypes()) {
					assertThat(regeln((Map<String, Object>) feld.get("items"))).as(pfad + "[]")
							.containsExactlyInAnyOrderElementsOf(regeln(Regelparameter.einzelregeln(eintrag.getConstraintDescriptors())));
				}
			}
		}
	}

	@Test
	void beschreibtEigeneRegelnMitParametern() throws Exception {
		mockMvc.perform(get("/v3/api-docs"))
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.gueltigAb['x-regeln'][?(@.code == 'PlausiblesDatum')].parameter")
						.value(contains(Map.of("von", "1900-01-01", "bis", "2199-12-31"))))
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.betrag['x-regeln'][*].code")
						.value(contains("Dezimalzahl", "Digits", "NotNull", "Positive")))
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.betrag['x-regeln'][?(@.code == 'Dezimalzahl')].parameter.muster")
						.value(contains(Dezimalzahlen.MUSTER)))
				.andExpect(jsonPath("$.components.schemas.VertragAnfrage.properties.waehrung['x-regeln'][?(@.code == 'ErlaubteWaehrung')].parameter.waehrungen[0]")
						.value(contains("EUR")))
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.betrag['x-regeln'][?(@.code == 'Digits')].parameter.integer")
						.value(contains(17)))
				.andExpect(jsonPath("$.components.schemas.VertragPreisAnfrage.properties.betrag['x-regeln'][?(@.code == 'Digits')].parameter.fraction")
						.value(contains(2)))
				// @NotEmpty neben @Size(max = …): springdoc allein schriebe minItems 0.
				.andExpect(jsonPath("$.components.schemas.VertragAnfrage.properties.preise.minItems").value(1))
				.andExpect(jsonPath("$.components.schemas.VertragAnfrage.properties.preise.items['x-regeln'][0].code")
						.value("NotNull"))
				.andExpect(jsonPath("$.components.schemas.AnmeldungAnfrage.properties.passwort['x-unbereinigt']").value(true))
				.andExpect(jsonPath("$.components.schemas.AnmeldungAnfrage.properties.email['x-unbereinigt']").doesNotExist());
	}

	/**
	 * Die SPA bereinigt genau die Texte, die das Backend bereinigt (#210). Ob es das tut, ermittelt der Test an Jackson
	 * selbst: Ein Text mit Leerraum je Feld der Anfrage, ankommen muss er getrimmt ({@code x-bereinigt}), unverändert
	 * ({@code x-unbereinigt}) oder gar nicht, weil das Feld kein Text ist (z. B. ein Enum). Datum und Dezimalwert sind
	 * Strings, aber keine Texte (ADR 0038): unverändert und ohne Kennzeichen, weil ihre Feldregel
	 * {@code @Unbereinigt} trägt.
	 */
	@Test
	void jederBereinigteTextIstGekennzeichnet() throws Exception {
		Map<String, Map<String, Object>> schemas = schemas(beschreibung());
		Set<String> bereinigt = new TreeSet<>();

		for (Class<?> klasse : anfrageklassen()) {
			var felder = (Map<String, Map<String, Object>>) schemas.get(klasse.getSimpleName()).get("properties");
			for (Field feld : klasse.getDeclaredFields()) {
				if (Modifier.isStatic(feld.getModifiers())) {
					continue;
				}
				String pfad = klasse.getSimpleName() + "." + feld.getName();
				Map<String, Object> schema = felder.get(feld.getName());
				if (feld.getAnnotation(Unbereinigt.class) == null
						&& MergedAnnotations.from(feld).isPresent(Unbereinigt.class)) {
					assertThat(gelesen(klasse, feld, "  x  ")).as(pfad).isEqualTo("  x  ");
					assertThat(schema).as(pfad).doesNotContainKeys("x-bereinigt", "x-unbereinigt");
					continue;
				}
				boolean liste = typen(schema).contains("array");
				Object gelesen = gelesen(klasse, feld, liste ? List.of("  x  ") : "  x  ");
				Object text = liste ? gelesen instanceof List<?> eintraege && eintraege.size() == 1 ? eintraege.getFirst() : null
						: gelesen;
				Map<String, Object> markiert = liste ? (Map<String, Object>) schema.get("items") : schema;
				assertThat(markiert.get("x-bereinigt")).as(pfad).isEqualTo("x".equals(text) ? true : null);
				assertThat(schema.get("x-unbereinigt")).as(pfad).isEqualTo("  x  ".equals(text) ? true : null);
				if ("x".equals(text)) {
					bereinigt.add(pfad);
				}
			}
		}

		assertThat(bereinigt).contains("VertragAnfrage.notiz", "VertragAnfrage.waehrung", "RegistrierungAnfrage.email",
				"AnmeldungAnfrage.email")
				.doesNotContain("VertragPreisAnfrage.gueltigAb", "VertragPreisAnfrage.betrag", "AnmeldungAnfrage.passwort");
	}

	/**
	 * Kein Dezimalwert ist eine JSON-Zahl (ADR 0037): In JavaScript und Swift würde er zur Gleitkommazahl. Nur
	 * Ganzzahlen bleiben Zahlen ({@code integer}).
	 */
	@Test
	void keinDezimalwertIstEineZahl() throws Exception {
		Map<String, Object> api = beschreibung();
		List<Object> typen = JsonPath.read(api, "$..type");

		assertThat(typen).isNotEmpty().allSatisfy(typ -> assertThat(typ instanceof List<?> liste ? liste : List.of(typ))
				.doesNotContain("number"));
		assertThat(JsonPath.<List<Object>>read(api, "$..format")).doesNotContain("double", "float");
	}

	/** Nur Anfragen werden bereinigt; in Schemas, die nur in Antworten vorkommen, wäre die Angabe irreführend. */
	@Test
	void bereinigtNurInAnfragen() throws Exception {
		Map<String, Object> api = beschreibung();
		Set<String> anfragen = new TreeSet<>();
		sammleSchemas(JsonPath.read(api, "$.paths[*][*].requestBody"), schemas(api), anfragen);
		Set<String> nurAntworten = new TreeSet<>(schemas(api).keySet());
		nurAntworten.removeAll(anfragen);

		assertThat(nurAntworten).contains("VertragAntwort", "ProfilAntwort");
		for (String name : nurAntworten) {
			assertThat(JsonPath.<List<Object>>read(schemas(api).get(name), "$..['x-bereinigt']")).as(name).isEmpty();
		}
	}

	/** Wert des Felds, nachdem Jackson {@code {"feld": wert}} gelesen hat; {@code null}, wenn das nicht geht. */
	private Object gelesen(Class<?> klasse, Field feld, Object wert) throws Exception {
		Object anfrage;
		try {
			anfrage = jsonMapper.readValue(JSON.writeValueAsString(Map.of(feld.getName(), wert)), klasse);
		}
		catch (tools.jackson.core.JacksonException e) {
			return null;
		}
		feld.setAccessible(true);
		return feld.get(anfrage);
	}

	/** Was JSON Schema ausdrücken kann, steht zusätzlich als Standardangabe da (Werte prüft springdoc selbst). */
	private static void pruefeStandardangabe(Map<String, Object> feld, ConstraintDescriptor<?> constraint, String pfad) {
		boolean liste = typen(feld).contains("array");
		List<String> angaben = switch (constraint.getAnnotation()) {
			case NotEmpty ignored -> List.of(liste ? "minItems" : "minLength");
			case Size size -> List.of(liste ? "maxItems" : "maxLength");
			case Min ignored -> List.of("minimum");
			case Max ignored -> List.of("maximum");
			// An einem Dezimal-String (ADR 0037) gälten minimum und maximum nicht; die Grenzen stehen nur in x-regeln.
			case DecimalMin min -> typen(feld).contains("string") ? List.of()
					: List.of(min.inclusive() ? "minimum" : "exclusiveMinimum");
			case DecimalMax max -> typen(feld).contains("string") ? List.of()
					: List.of(max.inclusive() ? "maximum" : "exclusiveMaximum");
			case Dezimalzahl ignored -> List.of("pattern");
			case Datum ignored -> List.of("format", "pattern");
			case Email email -> ".*".equals(email.regexp()) ? List.of("format") : List.of("format", "pattern");
			default -> List.of();
		};
		angaben.forEach(angabe -> assertThat(feld).as(pfad + " " + Regelparameter.code(constraint)).containsKey(angabe));
		if (constraint.getAnnotation() instanceof NotEmpty) {
			assertThat(((Number) feld.get(angaben.getFirst())).intValue()).as(pfad).isPositive();
		}
	}

	private static List<String> typen(Map<String, Object> feld) {
		return switch (feld.get("type")) {
			case List<?> liste -> (List<String>) liste;
			case String typ -> List.of(typ);
			case null, default -> List.of();
		};
	}

	private static List<Map<String, Object>> regeln(Map<String, Object> feld) {
		return (List<Map<String, Object>>) feld.getOrDefault("x-regeln", List.of());
	}

	/** Wie im Feldfehler; über JSON, damit Zahlen und Listen so verglichen werden, wie sie in der Datei stehen. */
	private static List<Map<String, Object>> regeln(List<ConstraintDescriptor<?>> constraints) {
		return constraints.stream()
				.map(constraint -> Map.of("code", Regelparameter.code(constraint), "parameter",
						JsonPath.<Map<String, Object>>read(JSON.writeValueAsString(Regelparameter.parameter(constraint)), "$")))
				.distinct()
				.toList();
	}

	/** Request-Bodys aller Controller und alles, was die Validierung von dort aus prüft ({@code @Valid}). */
	private Set<Class<?>> anfrageklassen() {
		Set<Class<?>> klassen = new HashSet<>();
		handlerMapping.getHandlerMethods().values().forEach(methode -> {
			for (MethodParameter parameter : methode.getMethodParameters()) {
				if (parameter.hasParameterAnnotation(RequestBody.class)) {
					sammleKlassen(parameter.getParameterType(), klassen);
				}
			}
		});
		return klassen;
	}

	private void sammleKlassen(Class<?> klasse, Set<Class<?>> klassen) {
		if (!klasse.getName().startsWith("de.bochmann.haushaltsbuch.") || !klassen.add(klasse)) {
			return;
		}
		for (PropertyDescriptor eigenschaft : validator.getConstraintsForClass(klasse).getConstrainedProperties()) {
			if (eigenschaft.isCascaded()) {
				sammleKlassen(eigenschaft.getElementClass(), klassen);
			}
			eigenschaft.getConstrainedContainerElementTypes().stream()
					.filter(ContainerElementTypeDescriptor::isCascaded)
					.forEach(eintrag -> sammleKlassen(eintrag.getElementClass(), klassen));
		}
	}

	/** Zeilen von {@code docs/api.md} unter der Überschrift bis zur nächsten. */
	private static List<String> abschnitt(String ueberschrift) throws Exception {
		List<String> zeilen = Files.readAllLines(API_DOKU);
		int anfang = zeilen.indexOf(ueberschrift);
		assertThat(anfang).as("Überschrift „%s“ in docs/api.md", ueberschrift).isNotNegative();
		List<String> abschnitt = new ArrayList<>();
		for (String zeile : zeilen.subList(anfang + 1, zeilen.size())) {
			if (zeile.startsWith("#")) {
				break;
			}
			abschnitt.add(zeile);
		}
		return abschnitt;
	}

	private Map<String, Object> beschreibung() throws Exception {
		return JsonPath.read(mockMvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString(), "$");
	}

	private static Map<String, Map<String, Object>> schemas(Map<String, Object> api) {
		return JsonPath.read(api, "$.components.schemas");
	}

	private static String refName(Object ref) {
		return ((String) ref).substring(((String) ref).lastIndexOf('/') + 1);
	}

	/** Alle Schemas, die von {@code knoten} aus über {@code $ref} erreichbar sind. */
	private static void sammleSchemas(Object knoten, Map<String, Map<String, Object>> schemas, Set<String> namen) {
		if (knoten instanceof List<?> liste) {
			liste.forEach(wert -> sammleSchemas(wert, schemas, namen));
		}
		else if (knoten instanceof Map<?, ?> objekt) {
			objekt.forEach((schluessel, wert) -> {
				if ("$ref".equals(schluessel)) {
					// Nur Schemas, nicht z. B. Header (#/components/headers/...).
					if (((String) wert).startsWith("#/components/schemas/") && namen.add(refName(wert))) {
						sammleSchemas(schemas.get(refName(wert)), schemas, namen);
					}
				}
				else {
					sammleSchemas(wert, schemas, namen);
				}
			});
		}
	}

	private static boolean nullable(Map<String, Object> schema) {
		return schema.get("type") instanceof List<?> typen && typen.contains("null")
				|| schema.get("oneOf") instanceof List<?> varianten
				&& varianten.stream().anyMatch(variante -> "null".equals(((Map<?, ?>) variante).get("type")));
	}

	/** Geht die Antwort und ihr Schema gemeinsam durch: Jedes Feld ist beschrieben, jedes {@code null} nullable. */
	private static void pruefeNull(Object wert, Map<String, Object> schema, Map<String, Map<String, Object>> schemas,
			String pfad) {
		if (schema.get("$ref") != null) {
			pruefeNull(wert, schemas.get(refName(schema.get("$ref"))), schemas, pfad);
		}
		else if (wert == null) {
			assertThat(nullable(schema)).as(pfad + " ist null, aber nicht nullable beschrieben").isTrue();
		}
		else if (schema.get("oneOf") instanceof List<?> varianten) {
			pruefeNull(wert, (Map<String, Object>) varianten.getFirst(), schemas, pfad);
		}
		else if (wert instanceof List<?> liste) {
			liste.forEach(eintrag -> pruefeNull(eintrag, (Map<String, Object>) schema.get("items"), schemas, pfad + "[]"));
		}
		else if (wert instanceof Map<?, ?> objekt) {
			var felder = (Map<String, Map<String, Object>>) schema.get("properties");
			objekt.forEach((name, feld) -> {
				assertThat(felder).as(pfad).containsKey((String) name);
				pruefeNull(feld, felder.get(name), schemas, pfad + "." + name);
			});
		}
	}

}
