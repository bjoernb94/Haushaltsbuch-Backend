package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import de.bochmann.haushaltsbuch.anmeldung.Passwortregel;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Übersetzt die Passwortrichtlinie des Realms ({@code passwordPolicy}, z.&nbsp;B.
 * {@code length(8) and digits(1) and notUsername}) in {@link Passwortregel}n.
 * <p>
 * Zerlegt wird wie in Keycloak: Regeln sind durch {@code " and "} getrennt, der Wert steht in Klammern; ohne Wert
 * gilt der Standardwert von Keycloak (26.8). Codes und Parameter folgen den Feldregeln: Mindest- und Höchstlänge
 * sind {@code Size} mit {@code min} bzw. {@code max}, ein regulärer Ausdruck ist {@code Pattern} mit {@code regexp}
 * (wie in Keycloak muss das ganze Passwort passen). Der Benutzername ist bei uns die E-Mail-Adresse, darum werden
 * {@code notUsername} und {@code notEmail} beide zu {@code NichtEmail}.
 * <p>
 * Regeln, die nicht den Inhalt des Passworts betreffen (Hashing, Ablauf, Alter der Anmeldung), fallen weg.
 * Unbekannte Regeln werden mit ihrer Keycloak-ID als Code durchgereicht (Wert als {@code wert}) und geloggt: Die
 * SPA hat für sie keinen Text, sie gehören hier ergänzt.
 * <p>
 * Lehnt Keycloak ein Passwort ab, nennt es nur die erste verletzte Regel, und zwar als Message-Key ohne Wert
 * (z.&nbsp;B. {@code invalidPasswordMinLengthMessage}). {@link #verletzteRegel} findet dazu die Regel samt Parametern
 * in der Richtlinie.
 */
final class KeycloakPasswortrichtlinie {

	private static final Logger log = LoggerFactory.getLogger(KeycloakPasswortrichtlinie.class);

	/** Keycloak-IDs der Regeln, die nichts über den Inhalt des Passworts sagen. */
	private static final Set<String> OHNE_INHALT = Set.of("hashAlgorithm", "hashIterations",
			"forceExpiredPasswordChange", "maxAuthAge", "recoveryCodesWarningThreshold");

	/**
	 * Message-Keys, mit denen Keycloak (26.8) ein Passwort ablehnt, je Keycloak-ID der Regel. {@code passwordAge}
	 * hat keinen eigenen Key; den allgemeinen nutzt in Keycloak keine andere Regel.
	 */
	private static final Map<String, String> REGEL_JE_FEHLER = Map.ofEntries(
			Map.entry("invalidPasswordMinLengthMessage", "length"),
			Map.entry("invalidPasswordMaxLengthMessage", "maxLength"),
			Map.entry("invalidPasswordMinDigitsMessage", "digits"),
			Map.entry("invalidPasswordMinLowerCaseCharsMessage", "lowerCase"),
			Map.entry("invalidPasswordMinUpperCaseCharsMessage", "upperCase"),
			Map.entry("invalidPasswordMinSpecialCharsMessage", "specialChars"),
			Map.entry("invalidPasswordNotUsernameMessage", "notUsername"),
			Map.entry("invalidPasswordNotEmailMessage", "notEmail"),
			Map.entry("invalidPasswordNotContainsUsernameMessage", "notContainsUsername"),
			Map.entry("invalidPasswordRegexPatternMessage", "regexPattern"),
			Map.entry("invalidPasswordHistoryMessage", "passwordHistory"),
			Map.entry("invalidPasswordGenericMessage", "passwordAge"),
			Map.entry("invalidPasswordBlacklistedMessage", "passwordBlacklist"));

	private KeycloakPasswortrichtlinie() {
	}

	/** Ob Keycloak mit diesem Fehler ({@code error} der Antwort) ein Passwort wegen der Richtlinie ablehnt. */
	static boolean istPasswortfehler(@Nullable String fehler) {
		return fehler != null && REGEL_JE_FEHLER.containsKey(fehler);
	}

	/**
	 * Die Regel, gegen die ein von Keycloak abgelehntes Passwort verstößt, mit den Parametern aus der Richtlinie.
	 *
	 * @param richtlinie {@code passwordPolicy} des Realms
	 * @param fehler {@code error} aus der Antwort von Keycloak, z.&nbsp;B. {@code invalidPasswordMinLengthMessage}
	 * @return leer, wenn der Fehler kein bekannter Passwortfehler ist oder die Regel nicht (mehr) in der Richtlinie
	 *         steht
	 */
	static Optional<Passwortregel> verletzteRegel(@Nullable String richtlinie, @Nullable String fehler) {
		String id = fehler == null ? null : REGEL_JE_FEHLER.get(fehler);
		if (id == null || richtlinie == null) {
			return Optional.empty();
		}
		for (String teil : richtlinie.split(" and ")) {
			if (id(teil.trim()).equals(id)) {
				return regel(teil.trim());
			}
		}
		return Optional.empty();
	}

	/** @param richtlinie {@code passwordPolicy} des Realms; fehlt bei einem Realm ohne Richtlinie */
	static List<Passwortregel> regeln(@Nullable String richtlinie) {
		if (richtlinie == null || richtlinie.isBlank()) {
			return List.of();
		}
		// Gleiche Regeln nur einmal, z. B. notUsername und notEmail.
		Set<Passwortregel> regeln = new LinkedHashSet<>();
		for (String teil : richtlinie.split(" and ")) {
			regel(teil.trim()).ifPresent(regeln::add);
		}
		return new ArrayList<>(regeln);
	}

	private static Optional<Passwortregel> regel(String teil) {
		int klammer = teil.indexOf('(');
		String id = id(teil);
		String wert = klammer < 0 || !teil.endsWith(")") ? null : teil.substring(klammer + 1, teil.length() - 1).trim();
		if (wert != null && (wert.isEmpty() || wert.equals("undefined"))) {
			// Die Admin-Konsole speichert Regeln ohne Wert als "notUsername(undefined)".
			wert = null;
		}
		if (id.isEmpty() || OHNE_INHALT.contains(id)) {
			return Optional.empty();
		}
		return Optional.of(switch (id) {
			case "length" -> new Passwortregel("Size", Map.of("min", zahl(wert, 8)));
			case "maxLength" -> new Passwortregel("Size", Map.of("max", zahl(wert, 64)));
			case "digits" -> new Passwortregel("Ziffern", Map.of("min", zahl(wert, 1)));
			case "lowerCase" -> new Passwortregel("Kleinbuchstaben", Map.of("min", zahl(wert, 1)));
			case "upperCase" -> new Passwortregel("Grossbuchstaben", Map.of("min", zahl(wert, 1)));
			case "specialChars" -> new Passwortregel("Sonderzeichen", Map.of("min", zahl(wert, 1)));
			case "notUsername", "notEmail" -> new Passwortregel("NichtEmail", Map.of());
			case "notContainsUsername" -> new Passwortregel("EnthaeltNichtEmail", Map.of());
			case "regexPattern" -> new Passwortregel("Pattern", Map.of("regexp", wert == null ? "" : wert));
			case "passwordHistory" -> new Passwortregel("PasswortHistorie", Map.of("anzahl", zahl(wert, 3)));
			case "passwordAge" -> new Passwortregel("PasswortHistorieTage", Map.of("tage", zahl(wert, 30)));
			case "passwordBlacklist" -> new Passwortregel("NichtGesperrt", Map.of());
			default -> {
				log.warn("Unknown password policy {} in realm, passed through unchanged.", id);
				yield new Passwortregel(id, wert == null ? Map.of() : Map.of("wert", wert));
			}
		});
	}

	private static String id(String teil) {
		int klammer = teil.indexOf('(');
		return klammer < 0 ? teil : teil.substring(0, klammer).trim();
	}

	private static int zahl(@Nullable String wert, int standard) {
		if (wert == null) {
			return standard;
		}
		try {
			return Integer.parseInt(wert);
		}
		catch (NumberFormatException e) {
			throw new IllegalStateException("Password policy value is not a number: " + wert, e);
		}
	}

}
