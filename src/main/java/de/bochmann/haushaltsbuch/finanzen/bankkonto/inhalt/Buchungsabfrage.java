package de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Buchungen und bekannter Kontostand der Bankkonten, implementiert im Paket {@code finanzen.buchung}. Die Schnittstelle
 * liegt bei den Bankkonten, weil Buchungen von Bankkonten abhängen und nicht umgekehrt; so braucht das Konto für
 * Antworten und Sperren (KB-4) keinen Zugriff auf deren Tabellen. Gegenstück für Kontoimporte: {@link Importabfrage}.
 */
public interface Buchungsabfrage {

	/**
	 * Je Konto, auch für eines ohne Buchungen ({@link Kontoauswertung#LEER} oder mit bekanntem Kontostand).
	 *
	 * @param bankkontoIds nur sichtbare Konten des aktuellen Haushalts; geprüft hat der Aufrufer
	 */
	Map<UUID, Kontoauswertung> auswerten(Collection<UUID> bankkontoIds);

	/**
	 * Setzt den Betrag des eingegebenen Kontostands (KB-7), der Tag bleibt. Der Aufrufer hat geprüft, dass es ihn gibt
	 * ({@link Kontoauswertung#eingegebenerKontostand()}), und erhöht den Buchungsstand.
	 */
	void eingegebenenKontostandKorrigieren(UUID bankkontoId, BigDecimal betrag);

}
