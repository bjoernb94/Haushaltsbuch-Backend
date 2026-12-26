package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;

import java.util.UUID;

/** Nur was der Stand eines Kontos braucht ({@link Kontoimporte}), ohne Dateien. */
record Importzeile(UUID bankkontoId, UUID id, Importzustand zustand) {
}
