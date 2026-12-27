package de.bochmann.haushaltsbuch.finanzen.buchung;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Die übernommenen Kontoauszüge der Bankkonten, implementiert im Paket {@code finanzen.kontoimport.auszug}. Die
 * Schnittstelle liegt hier, weil der Kontoimport die Buchungen nutzt und nicht umgekehrt; so braucht die Berechnung
 * des Kontostands keinen Zugriff auf dessen Tabellen. Die Salden der Auszüge stehen in {@link Saldo}.
 */
public interface Auszugsabfrage {

	/**
	 * Auszüge mit Zeitraum aus übernommenen Importen, je Konto in der Reihenfolge, in der die Vorschau sie hatte: nach
	 * Import, dann Beginn und Ende, dann Datei.
	 *
	 * @param bankkontoIds nur sichtbare Konten des aktuellen Haushalts; geprüft hat der Aufrufer
	 */
	List<UebernommenerAuszug> uebernommene(Collection<UUID> bankkontoIds);

}
