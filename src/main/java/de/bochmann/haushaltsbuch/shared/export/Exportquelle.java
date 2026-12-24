package de.bochmann.haushaltsbuch.shared.export;

import java.util.List;
import java.util.UUID;

/**
 * Liefert die Daten eines Moduls für den Datenexport. Jedes Modul mit Haushaltsdaten hat mindestens eine
 * Implementierung als Bean, sonst scheitert {@code HaushaltstrennungArchitekturTests}.
 * <p>
 * Die Spalten sind fachlich gewählt und fest, kein Abbild der Tabellen: Eine Migration ändert das Format nicht. Nicht
 * in den Export gehören Audit-Spalten mit Keycloak-IDs und rein technische Werte.
 */
public interface Exportquelle {

	/**
	 * Läuft in einer lesenden Transaktion im {@code HaushaltKontext} des Haushalts, ohne Request. Daten
	 * ausgeschalteter Komponenten gehören dazu, Daten, die der Nutzer im Haushalt nicht sehen darf (private Bankkonten
	 * anderer Mitglieder), nicht.
	 *
	 * @param haushaltId der Haushalt des Nutzers
	 * @param nutzerId wer den Export angefordert hat (Keycloak-ID)
	 * @return die Dateien, auch wenn sie keine Zeilen haben; ihre Namen sind app-weit eindeutig
	 */
	List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId);

}
