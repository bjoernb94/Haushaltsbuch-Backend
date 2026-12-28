package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * Die Buchungen von Hand, um die der Kontostand vom Kontostand laut Auszug abweicht, für den Info-Knopf am Kontostand
 * (KS-9); siehe {@code docs/api/finanzen.md}, Abschnitt „Bankkonto abrufen“.
 *
 * @param nichtImAuszug in der Währung des Kontos
 * @param vonHandNachStand in der Währung des Kontos
 */
record KontoAbweichungVomAuszugAntwort(@Nullable BigDecimal nichtImAuszug, @Nullable BigDecimal vonHandNachStand) {
}
