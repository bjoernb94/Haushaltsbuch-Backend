package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import de.bochmann.haushaltsbuch.anmeldung.Passwortregel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KeycloakPasswortrichtlinieTests {

	/** Die Richtlinie aus dem Realm-Export (docker/keycloak/import). */
	@Test
	void richtlinieDesRealms() {
		assertThat(KeycloakPasswortrichtlinie.regeln("length(8) and notUsername and notEmail and digits(1)"
				+ " and upperCase(1) and lowerCase(1) and specialChars(1) and passwordHistory(3)"))
				.containsExactly(
						new Passwortregel("Size", Map.of("min", 8)),
						new Passwortregel("NichtEmail", Map.of()),
						new Passwortregel("Ziffern", Map.of("min", 1)),
						new Passwortregel("Grossbuchstaben", Map.of("min", 1)),
						new Passwortregel("Kleinbuchstaben", Map.of("min", 1)),
						new Passwortregel("Sonderzeichen", Map.of("min", 1)),
						new Passwortregel("PasswortHistorie", Map.of("anzahl", 3)));
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = " ")
	void ohneRichtlinieKeineRegeln(String richtlinie) {
		assertThat(KeycloakPasswortrichtlinie.regeln(richtlinie)).isEmpty();
	}

	@Test
	void werteAusDerRichtlinie() {
		assertThat(KeycloakPasswortrichtlinie.regeln("length(12) and maxLength(40) and digits(2) and lowerCase(3)"
				+ " and upperCase(4) and specialChars(5) and passwordHistory(6) and passwordAge(7)"))
				.containsExactly(
						new Passwortregel("Size", Map.of("min", 12)),
						new Passwortregel("Size", Map.of("max", 40)),
						new Passwortregel("Ziffern", Map.of("min", 2)),
						new Passwortregel("Kleinbuchstaben", Map.of("min", 3)),
						new Passwortregel("Grossbuchstaben", Map.of("min", 4)),
						new Passwortregel("Sonderzeichen", Map.of("min", 5)),
						new Passwortregel("PasswortHistorie", Map.of("anzahl", 6)),
						new Passwortregel("PasswortHistorieTage", Map.of("tage", 7)));
	}

	/** Ohne Wert gilt der Standard von Keycloak; die Admin-Konsole speichert ihn als {@code (undefined)}. */
	@Test
	void standardwerteVonKeycloak() {
		assertThat(KeycloakPasswortrichtlinie.regeln("length and maxLength() and digits(undefined) and lowerCase"
				+ " and upperCase and specialChars and passwordHistory and passwordAge"))
				.containsExactly(
						new Passwortregel("Size", Map.of("min", 8)),
						new Passwortregel("Size", Map.of("max", 64)),
						new Passwortregel("Ziffern", Map.of("min", 1)),
						new Passwortregel("Kleinbuchstaben", Map.of("min", 1)),
						new Passwortregel("Grossbuchstaben", Map.of("min", 1)),
						new Passwortregel("Sonderzeichen", Map.of("min", 1)),
						new Passwortregel("PasswortHistorie", Map.of("anzahl", 3)),
						new Passwortregel("PasswortHistorieTage", Map.of("tage", 30)));
	}

	@Test
	void regelnOhneWert() {
		assertThat(KeycloakPasswortrichtlinie.regeln(
				"notUsername(undefined) and notContainsUsername(undefined) and passwordBlacklist(liste.txt)"))
				.containsExactly(
						new Passwortregel("NichtEmail", Map.of()),
						new Passwortregel("EnthaeltNichtEmail", Map.of()),
						new Passwortregel("NichtGesperrt", Map.of()));
	}

	/** Klammern im Ausdruck gehören zum Wert; mehrere Ausdrücke gelten alle. */
	@Test
	void regulaereAusdruecke() {
		assertThat(KeycloakPasswortrichtlinie.regeln("regexPattern(^(?!.*(.)\\1).*$) and regexPattern([^ ]+)"))
				.containsExactly(
						new Passwortregel("Pattern", Map.of("regexp", "^(?!.*(.)\\1).*$")),
						new Passwortregel("Pattern", Map.of("regexp", "[^ ]+")));
	}

	@Test
	void regelnOhneBezugZumInhaltFallenWeg() {
		assertThat(KeycloakPasswortrichtlinie.regeln("hashAlgorithm(pbkdf2-sha512) and hashIterations(210000)"
				+ " and forceExpiredPasswordChange(365) and maxAuthAge(300) and recoveryCodesWarningThreshold(4)"
				+ " and length(10)"))
				.containsExactly(new Passwortregel("Size", Map.of("min", 10)));
	}

	@Test
	void unbekannteRegelMitIdUndWert() {
		assertThat(KeycloakPasswortrichtlinie.regeln("eigeneRegel(42) and andereRegel"))
				.containsExactly(
						new Passwortregel("eigeneRegel", Map.of("wert", "42")),
						new Passwortregel("andereRegel", Map.of()));
	}

	/** Keycloak nennt nur den Message-Key; die Parameter kommen aus der Richtlinie. */
	@ParameterizedTest
	@CsvSource({
			"invalidPasswordMinLengthMessage, Size, min, 12",
			"invalidPasswordMaxLengthMessage, Size, max, 40",
			"invalidPasswordMinDigitsMessage, Ziffern, min, 2",
			"invalidPasswordMinLowerCaseCharsMessage, Kleinbuchstaben, min, 3",
			"invalidPasswordMinUpperCaseCharsMessage, Grossbuchstaben, min, 4",
			"invalidPasswordMinSpecialCharsMessage, Sonderzeichen, min, 5",
			"invalidPasswordHistoryMessage, PasswortHistorie, anzahl, 6",
			"invalidPasswordGenericMessage, PasswortHistorieTage, tage, 7"})
	void verletzteRegelMitWert(String fehler, String code, String parameter, int wert) {
		String richtlinie = "length(12) and maxLength(40) and digits(2) and lowerCase(3) and upperCase(4)"
				+ " and specialChars(5) and passwordHistory(6) and passwordAge(7)";

		assertThat(KeycloakPasswortrichtlinie.verletzteRegel(richtlinie, fehler))
				.contains(new Passwortregel(code, Map.of(parameter, wert)));
	}

	@ParameterizedTest
	@CsvSource({
			"invalidPasswordNotUsernameMessage, NichtEmail",
			"invalidPasswordNotEmailMessage, NichtEmail",
			"invalidPasswordNotContainsUsernameMessage, EnthaeltNichtEmail",
			"invalidPasswordBlacklistedMessage, NichtGesperrt"})
	void verletzteRegelOhneWert(String fehler, String code) {
		String richtlinie = "notUsername and notEmail(undefined) and notContainsUsername and passwordBlacklist(liste.txt)";

		assertThat(KeycloakPasswortrichtlinie.verletzteRegel(richtlinie, fehler))
				.contains(new Passwortregel(code, Map.of()));
	}

	@Test
	void verletzterAusdruck() {
		assertThat(KeycloakPasswortrichtlinie.verletzteRegel("length(8) and regexPattern([^ ]+)",
				"invalidPasswordRegexPatternMessage"))
				.contains(new Passwortregel("Pattern", Map.of("regexp", "[^ ]+")));
	}

	/** Z.&nbsp;B. weil die Richtlinie im Realm seit dem Lesen geändert wurde. */
	@Test
	void verletzteRegelNichtInDerRichtlinie() {
		assertThat(KeycloakPasswortrichtlinie.verletzteRegel("length(8)", "invalidPasswordMinDigitsMessage"))
				.isEmpty();
		assertThat(KeycloakPasswortrichtlinie.verletzteRegel(null, "invalidPasswordMinDigitsMessage")).isEmpty();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"invalid_request", "unknown_error", "length"})
	void keinPasswortfehler(String fehler) {
		assertThat(KeycloakPasswortrichtlinie.istPasswortfehler(fehler)).isFalse();
		assertThat(KeycloakPasswortrichtlinie.verletzteRegel("length(8)", fehler)).isEmpty();
	}

	@Test
	void keineZahlIstFehler() {
		assertThatThrownBy(() -> KeycloakPasswortrichtlinie.regeln("length(acht)"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("acht");
	}

}
