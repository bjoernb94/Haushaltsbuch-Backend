package de.bochmann.haushaltsbuch.nutzer;

import de.bochmann.haushaltsbuch.shared.Komponente;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Email;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Das {@link RegistrierungAnfrage#EMAIL_MUSTER}, das auch die SPA prüft (#208). Was es annimmt, muss auch die eigene
 * Prüfung von {@code @Email} annehmen, sonst ließe die SPA Adressen durch, die das Backend ablehnt.
 */
class RegistrierungAnfrageTests {

	private static ValidatorFactory factory;

	private static Validator validator;

	/** {@code @Email} ohne Muster, also nur die Prüfung von Hibernate Validator. */
	record NurHibernate(@Email String email) {
	}

	@BeforeAll
	static void validator() {
		factory = Validation.buildDefaultValidatorFactory();
		validator = factory.getValidator();
	}

	@AfterAll
	static void schliessen() {
		factory.close();
	}

	@ParameterizedTest
	@ValueSource(strings = {"max@example.org", "Max.Muster@Example.ORG", "max+haushalt@mail.example.co.uk",
			"a_b%c-d@x-y.de", "a@b.cd"})
	void gueltig(String email) {
		assertThat(fehler(email)).isEmpty();
		assertThat(validator.validate(new NurHibernate(email))).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"keine-email", "a@localhost", "a@b.c", ".a@b.de", "a.@b.de", "a..b@b.de", "a@-b.de",
			"a@b-.de", "a@b..de", "a@b.de.", "a b@b.de", "a@b@c.de", "max@müller.de", "mäx@example.org", "a@b.d3",
			"\"a\"@b.de", "a@[127.0.0.1]", "a@b.de\n"})
	void ungueltig(String email) {
		assertThat(fehler(email)).containsExactly("Email");
	}

	@ParameterizedTest
	@ValueSource(ints = {64, 65})
	void hoechstens64ZeichenVorDemAt(int laenge) {
		String email = "a".repeat(laenge) + "@example.org";

		assertThat(fehler(email)).isEqualTo(laenge <= 64 ? Set.of() : Set.of("Email"));
		assertThat(validator.validate(new NurHibernate(email))).hasSize(laenge <= 64 ? 0 : 1);
	}

	@ParameterizedTest
	@ValueSource(ints = {63, 64})
	void domainteileHoechstens63Zeichen(int laenge) {
		String email = "max@" + "a".repeat(laenge) + ".de";

		assertThat(fehler(email)).isEqualTo(laenge <= 63 ? Set.of() : Set.of("Email"));
		assertThat(validator.validate(new NurHibernate(email))).hasSize(laenge <= 63 ? 0 : 1);
	}

	private static Set<String> fehler(String email) {
		var anfrage = new RegistrierungAnfrage(email, "geheim123", "Max", "Muster", Set.of(Komponente.PORTFOLIO));
		return validator.validate(anfrage).stream()
				.map(verstoss -> verstoss.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName())
				.collect(Collectors.toSet());
	}

}
