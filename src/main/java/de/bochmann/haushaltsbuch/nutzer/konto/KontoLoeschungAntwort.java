package de.bochmann.haushaltsbuch.nutzer.konto;

/**
 * @param kontoGeloescht ob auch das Konto in Keycloak gelöscht ist; {@code false}, wenn nur die Daten gelöscht sind
 *        und der Support das Konto von Hand entfernen muss
 */
record KontoLoeschungAntwort(boolean kontoGeloescht) {

}
