package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dublettenauswahl;

/**
 * Die gespeicherte Auswahl einer einzelnen Dublette. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt
 * „Dubletten“.
 */
public record DubletteneinzelauswahlAntwort(int position, Dublettenauswahl auswahl) {
}
