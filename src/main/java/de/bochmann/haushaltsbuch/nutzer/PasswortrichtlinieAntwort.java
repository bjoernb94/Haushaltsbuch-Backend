package de.bochmann.haushaltsbuch.nutzer;

import java.util.List;

/** Passwortrichtlinie des Realms; ohne Richtlinie ist die Liste leer. */
record PasswortrichtlinieAntwort(List<Passwortregel> regeln) {

}
