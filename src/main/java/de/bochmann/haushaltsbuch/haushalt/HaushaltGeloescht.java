package de.bochmann.haushaltsbuch.haushalt;

import java.util.UUID;

/**
 * Ein Haushalt wurde gelöscht, weil sein letztes Mitglied sein Konto gelöscht hat (#16). Fachmodule löschen darauf
 * alle Daten des Haushalts.
 * <p>
 * Wird synchron in der Transaktion des Löschens veröffentlicht (ADR 0028): Listener ({@code @EventListener}, ohne
 * eigene Transaktion) laufen darin mit, ein Fehler rollt alles zurück. Im Request gilt schon der Haushalt des
 * angemeldeten Nutzers, also dieser; {@code HaushaltKontext.fuer(...)} ist nicht nötig.
 *
 * @param haushaltId der gelöschte Haushalt
 */
public record HaushaltGeloescht(UUID haushaltId) {

}
