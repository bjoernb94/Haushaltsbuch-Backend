package de.bochmann.haushaltsbuch.kategorien;

import java.util.UUID;

/**
 * Eine Kategorie wird gelöscht und durch eine andere ersetzt (KT-9). Jedes Modul, das Kategorien zuordnet, stellt
 * darauf alles von {@code kategorieId} auf {@code ersatzId} um, auch was der Nutzer nicht sieht (HK-5), und erhöht
 * dabei die {@code version} der umgestellten Objekte, damit ein offenes Formular die gelöschte Kategorie nicht
 * zurückschreibt.
 * <p>
 * Wird synchron in der Transaktion des Löschens veröffentlicht (ADR 0028), vor dem Löschen: Listener
 * ({@code @EventListener}, ohne eigene Transaktion) laufen darin mit, ein Fehler rollt alles zurück. Bis zum Ende der
 * Transaktion sind beide Kategorien gesperrt: Die gelöschte lässt sich nicht mehr zuordnen, die Ersatzkategorie nicht
 * gleichzeitig ändern oder löschen.
 *
 * @param kategorieId die gelöschte Kategorie
 * @param ersatzId die Kategorie, die an ihre Stelle tritt; gleiche Art und passende Verwendung
 */
public record KategorieErsetzt(UUID kategorieId, UUID ersatzId) {

}
