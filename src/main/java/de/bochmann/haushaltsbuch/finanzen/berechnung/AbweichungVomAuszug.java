package de.bochmann.haushaltsbuch.finanzen.berechnung;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;

/**
 * Was den Kontostand vom Kontostand laut Auszug trennt: Buchungen von Hand, die in keinem Auszug stehen (KS-9, KS-10).
 *
 * @param nichtImAuszug Summe der Buchungen von Hand bis einschließlich zum Stand, mit Vorzeichen; {@code null} ohne
 *        solche
 * @param vonHandNachStand Summe der Buchungen von Hand nach dem Stand, mit Vorzeichen; {@code null} ohne solche
 */
public record AbweichungVomAuszug(@Nullable BigDecimal nichtImAuszug, @Nullable BigDecimal vonHandNachStand) {
}
