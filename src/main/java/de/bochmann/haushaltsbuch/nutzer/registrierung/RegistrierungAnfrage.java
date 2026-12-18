package de.bochmann.haushaltsbuch.nutzer.registrierung;

import de.bochmann.haushaltsbuch.nutzer.konto.ErlaubteSprache;
import de.bochmann.haushaltsbuch.nutzer.konto.ErlaubtesFormat;
import de.bochmann.haushaltsbuch.nutzer.konto.Format;
import de.bochmann.haushaltsbuch.nutzer.konto.Sprache;
import de.bochmann.haushaltsbuch.shared.eingabe.Unbereinigt;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Daten des Registrierungsformulars (Schritt 1, nur das Konto). Währung und Komponenten wählt der Nutzer danach beim
 * Einrichten des Haushalts ({@code POST /api/haushalt}). Sprache und Format schlägt die SPA aus dem Browser vor
 * (ADR 0036).
 * <p>
 * Höchstlängen wie in Keycloak (Spalten mit 255 Zeichen), damit zu lange Werte als
 * {@code VALIDIERUNG} abgelehnt werden statt erst von Keycloak. Die Regeln für das Passwort prüft nur Keycloak
 * (Passwortrichtlinie des Realms, ADR 0026); die SPA liest sie über {@code GET /api/nutzer/passwortrichtlinie}.
 */
record RegistrierungAnfrage(
		@NotNull @Email(regexp = RegistrierungAnfrage.EMAIL_MUSTER) @Size(max = 255) String email,
		@NotEmpty @Unbereinigt @Size(max = 255) String passwort,
		@NotNull @Size(max = 255) String vorname,
		@NotNull @Size(max = 255) String name,
		@NotNull @ErlaubteSprache @Schema(implementation = Sprache.class) String sprache,
		@NotNull @ErlaubtesFormat @Schema(implementation = Format.class) String format) {

	/**
	 * Muster für die E-Mail-Adresse, das die SPA aus der OpenAPI übernimmt ({@code pattern} und {@code regexp} in
	 * {@code x-regeln}, #208). Deshalb nur, was in Java und in JavaScript ({@code RegExp} mit {@code u}-Flag) dasselbe
	 * bedeutet, auch mit dem {@code v}-Flag des HTML-Attributs {@code pattern} (deshalb {@code \-} in Zeichenklassen):
	 * ASCII, keine Flags, verankert. Es ist strenger als die eigene Prüfung von {@code @Email} (die zusätzlich
	 * läuft) und die von Keycloak, damit die SPA nichts durchlässt, was das Backend ablehnt:
	 * <ul>
	 *   <li>vor dem {@code @} höchstens 64 Zeichen, Punkte nur zwischen anderen Zeichen;</li>
	 *   <li>Domain mit Endung ({@code a@localhost} gilt nicht), Teile bis 63 Zeichen, Bindestrich nicht am Rand;</li>
	 *   <li>keine Umlaut-Domains und kein Unicode.</li>
	 * </ul>
	 */
	static final String EMAIL_MUSTER = "^(?=[^@]{1,64}@)[A-Za-z0-9_%+\\-]+(?:\\.[A-Za-z0-9_%+\\-]+)*"
			+ "@(?:[A-Za-z0-9](?:[A-Za-z0-9\\-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,63}$";

	@Override
	public String toString() {
		// Passwort nicht versehentlich loggen.
		return "RegistrierungAnfrage[email=%s, vorname=%s, name=%s, sprache=%s, format=%s]"
				.formatted(email, vorname, name, sprache, format);
	}

}
