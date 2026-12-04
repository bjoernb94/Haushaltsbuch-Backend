package de.bochmann.haushaltsbuch.shared.fehler;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Zentrale Fehlerbehandlung ohne Spring-Kontext, mit einem Controller nur für diesen Test. Die
 * Anbindung an die echten Endpunkte und die Security prüfen die jeweiligen Controller-Tests.
 */
class FehlerBehandlungTests {

	private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
			.setControllerAdvice(new FehlerBehandlung())
			.build();

	@Test
	void nichtGefunden() throws Exception {
		mockMvc.perform(get("/test/nicht-gefunden"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("NICHT_GEFUNDEN"))
				.andExpect(jsonPath("$.detail").value("Buchung 42 not found."));
	}

	@Test
	void unerwarteterFehlerOhneInterna() throws Exception {
		mockMvc.perform(get("/test/unerwartet"))
				.andExpect(status().isInternalServerError())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("INTERNER_FEHLER"))
				.andExpect(jsonPath("$.detail").value("An unexpected error occurred."));
	}

	@Test
	void ungueltigeFelderMitCodeUndParametern() throws Exception {
		mockMvc.perform(post("/test/validierung")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\": \"keine-email\", \"passwort\": \"\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.detail").value("Request contains invalid fields."))
				.andExpect(jsonPath("$.felder.length()").value(3))
				.andExpect(jsonPath("$.felder[?(@.feld == 'email')].code").value("Email"))
				// Ein leeres Passwort verletzt beide Constraints.
				.andExpect(jsonPath("$.felder[?(@.feld == 'passwort')].code")
						.value(containsInAnyOrder("NotEmpty", "Size")))
				// Nur gesetzte Attribute, nicht max, message, groups …
				.andExpect(jsonPath("$.felder[?(@.code == 'Size')].parameter").value(
						containsInAnyOrder(Map.of("min", 8))))
				.andExpect(jsonPath("$.felder[?(@.code == 'Email')].parameter").value(
						containsInAnyOrder(Map.of())));
	}

	@Test
	void fachlicherFeldfehlerWieValidierung() throws Exception {
		mockMvc.perform(get("/test/ungueltige-eingabe"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.detail").value("Category 42 not found."))
				.andExpect(jsonPath("$.felder.length()").value(1))
				.andExpect(jsonPath("$.felder[0].feld").value("kategorieId"))
				.andExpect(jsonPath("$.felder[0].code").value("Unbekannt"))
				.andExpect(jsonPath("$.felder[0].parameter").isMap())
				.andExpect(jsonPath("$.felder[0].parameter").isEmpty());
	}

	/** Ohne flush() im Service verstößt das Aggregat erst beim Commit; das bleibt 400. */
	@Test
	void verstossBeimCommitWieValidierung() throws Exception {
		mockMvc.perform(get("/test/commit-ungueltig"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder[0].feld").value("laufzeitende"));
		mockMvc.perform(get("/test/commit-fehlgeschlagen"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNER_FEHLER"));
	}

	/** Aggregatregeln melden alle Verstöße auf einmal, mit Pfaden in Listen und ohne Feld. */
	@Test
	void mehrereVerstoesseMitPfadenUndParametern() throws Exception {
		mockMvc.perform(get("/test/aggregatregeln"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder.length()").value(3))
				.andExpect(jsonPath("$.felder[0].feld").value("preise[2].gueltigAb"))
				.andExpect(jsonPath("$.felder[0].code").value("NachVertragsende"))
				.andExpect(jsonPath("$.felder[0].parameter.vertragsende").value("2026-12-31"))
				.andExpect(jsonPath("$.felder[1].feld").value("laufzeitende"))
				.andExpect(jsonPath("$.felder[2].feld").doesNotExist())
				.andExpect(jsonPath("$.felder[2].code").value("OhneFeld"));
	}

	@Test
	void regelUeberMehrereFelderHaengtAmFeld() throws Exception {
		mockMvc.perform(post("/test/zeitraum")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"beginn\": \"2026-10-31\", \"ende\": \"2026-10-01\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDIERUNG"))
				.andExpect(jsonPath("$.felder.length()").value(1))
				.andExpect(jsonPath("$.felder[0].feld").value("ende"))
				.andExpect(jsonPath("$.felder[0].code").value("EndeNachBeginn"));
	}

	@Test
	void unlesbarerBody() throws Exception {
		mockMvc.perform(post("/test/validierung")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{kaputt"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("ANFRAGE_UNGUELTIG"));
	}

	@Test
	void falscheMethode() throws Exception {
		mockMvc.perform(post("/test/nicht-gefunden"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.code").value("METHODE_NICHT_ERLAUBT"));
	}

	@Test
	void veralteteVersion() throws Exception {
		mockMvc.perform(get("/test/konflikt"))
				.andExpect(status().isConflict())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	@Test
	void gleichzeitigeAenderung() throws Exception {
		mockMvc.perform(get("/test/gleichzeitig"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	/** Gleichzeitiges Anlegen, das nur die Datenbank bemerkt (ADR 0024), auch erst beim Commit. */
	@Test
	void eindeutigkeitVerletztIstKonflikt() throws Exception {
		mockMvc.perform(get("/test/datenbankregel/UNIQUE"))
				.andExpect(status().isConflict())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
		mockMvc.perform(get("/test/datenbankregel-beim-commit/UNIQUE"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("KONFLIKT"));
	}

	/** Lässt die Anwendung durch, was ein CHECK ablehnt, fehlt dort eine Regel: ein Fehler im Programm. */
	@Test
	void andereDatenbankregelVerletztIstInternerFehler() throws Exception {
		mockMvc.perform(get("/test/datenbankregel/CHECK"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNER_FEHLER"))
				.andExpect(jsonPath("$.detail").value("An unexpected error occurred."));
		mockMvc.perform(get("/test/datenbankregel-beim-commit/NOT_NULL"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNER_FEHLER"));
	}

	@RestController
	static class TestController {

		private static DataIntegrityViolationException datenbankregel(ConstraintKind art) {
			return new DataIntegrityViolationException("could not execute statement",
					new ConstraintViolationException("could not execute statement", new SQLException("Interna"),
							art, "tabelle_regel"));
		}

		@GetMapping("/test/datenbankregel/{art}")
		void datenbankregelVerletzt(@PathVariable ConstraintKind art) {
			throw datenbankregel(art);
		}

		@GetMapping("/test/datenbankregel-beim-commit/{art}")
		void datenbankregelBeimCommit(@PathVariable ConstraintKind art) {
			throw new TransactionSystemException("Could not commit JPA transaction",
					new RuntimeException(datenbankregel(art).getCause()));
		}

		record Anfrage(@NotEmpty @Email String email, @NotEmpty @Size(min = 8) String passwort) {
		}

		@EndeNachBeginn
		record Zeitraum(LocalDate beginn, LocalDate ende) {
		}

		@GetMapping("/test/nicht-gefunden")
		void nichtGefunden() {
			throw new NichtGefundenException("Buchung 42 not found.");
		}

		@GetMapping("/test/konflikt")
		void konflikt() {
			throw new KonfliktException("Vertrag 42 was modified in the meantime.");
		}

		@GetMapping("/test/gleichzeitig")
		void gleichzeitig() {
			throw new ObjectOptimisticLockingFailureException(Object.class, 42);
		}

		@GetMapping("/test/unerwartet")
		void unerwartet() {
			throw new IllegalStateException("Interna, die nicht in die Antwort gehören");
		}

		@PostMapping("/test/validierung")
		void validierung(@Valid @RequestBody Anfrage anfrage) {
		}

		@GetMapping("/test/ungueltige-eingabe")
		void ungueltigeEingabe() {
			throw new UngueltigeEingabeException("kategorieId", "Unbekannt", "Category 42 not found.");
		}

		@GetMapping("/test/commit-ungueltig")
		void commitUngueltig() {
			throw new TransactionSystemException("Could not commit JPA transaction", new RuntimeException(
					new UngueltigeEingabeException("laufzeitende", "LaufzeitendeNachBeginn", "Invalid.")));
		}

		@GetMapping("/test/commit-fehlgeschlagen")
		void commitFehlgeschlagen() {
			throw new TransactionSystemException("Could not commit JPA transaction", new IllegalStateException());
		}

		@GetMapping("/test/aggregatregeln")
		void aggregatregeln() {
			throw new UngueltigeEingabeException(List.of(
					new Verstoss(Verstoss.pfad("preise", 2, "gueltigAb"), "NachVertragsende",
							Map.of("vertragsende", LocalDate.of(2026, 12, 31))),
					new Verstoss("laufzeitende", "LaufzeitendeNachBeginn"),
					new Verstoss(null, "OhneFeld")), "Contract violates its rules.");
		}

		@PostMapping("/test/zeitraum")
		void zeitraum(@Valid @RequestBody Zeitraum zeitraum) {
		}

	}

	/** Beispiel für eine Regel über zwei Felder, die den Verstoß an ein Feld hängt. */
	@Target(ElementType.TYPE)
	@Retention(RetentionPolicy.RUNTIME)
	@Constraint(validatedBy = EndeNachBeginnValidator.class)
	@interface EndeNachBeginn {

		String message() default "end before begin";

		Class<?>[] groups() default {};

		Class<? extends Payload>[] payload() default {};

	}

	public static class EndeNachBeginnValidator implements ConstraintValidator<EndeNachBeginn, TestController.Zeitraum> {

		@Override
		public boolean isValid(TestController.Zeitraum zeitraum, ConstraintValidatorContext kontext) {
			if (zeitraum.beginn() == null || zeitraum.ende() == null || !zeitraum.ende().isBefore(zeitraum.beginn())) {
				return true;
			}
			kontext.disableDefaultConstraintViolation();
			kontext.buildConstraintViolationWithTemplate(kontext.getDefaultConstraintMessageTemplate())
					.addPropertyNode("ende")
					.addConstraintViolation();
			return false;
		}

	}

}
