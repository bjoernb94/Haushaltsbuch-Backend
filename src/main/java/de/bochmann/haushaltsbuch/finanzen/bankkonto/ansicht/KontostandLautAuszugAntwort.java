package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Der Kontostand am Ende des letzten Tags mit Kontoauszug, wie ihn die Auszüge ergeben, für den Info-Knopf am
 * Kontostand (KS-9); siehe {@code docs/api/finanzen.md}, Abschnitt „Bankkonto abrufen“.
 *
 * @param betrag in der Währung des Kontos
 */
record KontostandLautAuszugAntwort(LocalDate datum, BigDecimal betrag) {
}
