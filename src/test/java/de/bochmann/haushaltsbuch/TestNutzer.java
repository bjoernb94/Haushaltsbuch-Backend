package de.bochmann.haushaltsbuch;

import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

/**
 * Ein registrierter Nutzer (Zeile in {@code nutzer}) für Tests außerhalb des Moduls {@code nutzer}, die sich über
 * {@code POST /api/anmeldung} anmelden: Die Anmeldung weist Konten ohne Nutzer ab ({@code KONTO_UNVOLLSTAENDIG}).
 * Per JDBC, weil das Modul dafür keine öffentliche API hat; die Registrierung braucht Keycloak.
 */
public final class TestNutzer {

	private TestNutzer() {
	}

	/** Legt einen Nutzer ohne Haushalt an, wie nach Schritt 1 der Registrierung. */
	public static UUID anlegen(JdbcClient jdbc) {
		UUID id = UUID.randomUUID();
		jdbc.sql("INSERT INTO nutzer (id, angelegt_am, sprache, format) VALUES (?, now(), 'DE', 'DE_DE')").param(id).update();
		return id;
	}

}
