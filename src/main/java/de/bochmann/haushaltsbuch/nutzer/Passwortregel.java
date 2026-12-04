package de.bochmann.haushaltsbuch.nutzer;

import java.util.Map;

/**
 * Eine Regel der Passwortrichtlinie, im selben Format wie die Feldregeln ({@code felder} und {@code x-regeln}):
 * {@code code} und {@code parameter} bedeuten app-weit dasselbe, z.&nbsp;B. {@code Size} mit {@code min}.
 *
 * @param code Name der Regel, z.&nbsp;B. {@code Size} oder {@code Ziffern}
 * @param parameter Werte, aus denen die SPA ihren Text bildet, z.&nbsp;B. {@code min}; leer bei Regeln ohne Wert
 */
record Passwortregel(String code, Map<String, Object> parameter) {

	Passwortregel {
		parameter = Map.copyOf(parameter);
	}

}
