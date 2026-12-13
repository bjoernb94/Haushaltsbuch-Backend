package de.bochmann.haushaltsbuch.nutzer.registrierung;

import de.bochmann.haushaltsbuch.anmeldung.Passwortregel;

import java.util.List;

/** Passwortrichtlinie des Realms; ohne Richtlinie ist die Liste leer. */
record PasswortrichtlinieAntwort(List<Passwortregel> regeln) {

}
