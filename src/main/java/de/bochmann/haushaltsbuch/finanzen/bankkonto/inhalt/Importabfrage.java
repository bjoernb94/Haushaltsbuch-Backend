package de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Die Kontoimporte der Bankkonten, implementiert im Paket {@code finanzen.kontoimport}; liegt hier aus demselben Grund
 * wie {@link Buchungsabfrage}. Das Konto braucht sie für seine Antworten ({@code offenerImport}) und die Sperren von
 * Währung und IBAN (KB-4, KB-8).
 */
public interface Importabfrage {

	/**
	 * Je Konto mit mindestens einem Import; Konten ohne fehlen ({@link Importstand#LEER}).
	 *
	 * @param bankkontoIds nur sichtbare Konten des aktuellen Haushalts; geprüft hat der Aufrufer
	 */
	Map<UUID, Importstand> stand(Collection<UUID> bankkontoIds);

}
