package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Der vom Nutzer eingegebene Kontostand für „Konto bearbeiten“ (KB-7); siehe {@code docs/api/finanzen.md}, Abschnitt
 * „Bankkonto abrufen“.
 *
 * @param betrag in der Währung des Kontos
 */
record EingegebenerKontostandAntwort(LocalDate datum, BigDecimal betrag) {
}
