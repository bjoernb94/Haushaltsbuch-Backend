package de.bochmann.haushaltsbuch.finanzen.buchung;

import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Tag und Kategorie einer Buchung, ohne Texte und Betrag: für die Anzahl der offenen, die Kategorien im Konto und die
 * Monate mit Treffern eines {@link Kategoriefilter}s.
 *
 * @param kategorieId {@code null}, wenn die Buchung offen ist
 */
public record Kategoriezeile(LocalDate datum, @Nullable UUID kategorieId) {
}
