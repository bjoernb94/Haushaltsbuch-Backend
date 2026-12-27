package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.NichtGefundenAuswahl;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Die Auswahl für eine Buchung von Hand, die in den Auszügen fehlt, in {@link KontoimportEntscheidungen}. Bedeutung
 * der Felder: {@code docs/api/finanzen.md}, Abschnitt „Entscheidungen speichern“.
 */
record KontoimportNichtGefundenEntscheidung(
		@NotNull UUID buchungId,
		@NotNull NichtGefundenAuswahl auswahl) {
}
