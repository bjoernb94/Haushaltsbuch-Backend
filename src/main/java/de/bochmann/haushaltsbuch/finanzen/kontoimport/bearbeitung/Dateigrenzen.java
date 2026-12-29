package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportException;
import org.springframework.util.unit.DataSize;

import java.util.UUID;

/**
 * Wie groß Dateien eines Imports sein dürfen (IM-10). Die Anzahl ist nicht begrenzt (IM-3); die Summe je Import und
 * die aller offenen Importe eines Haushalts schon, damit niemand die Datenbank füllt: Konten und damit offene Importe
 * kann ein Haushalt beliebig viele haben. Übernommene Importe zählen nicht, ihr Inhalt ist gelöscht. Monatliche Auszüge
 * sind etwa 100 KB groß, die Grenzen erreicht also nur, wer absichtlich große Dateien hochlädt. Die gleiche Grenze je Datei setzt {@code spring.servlet.multipart} in
 * {@code application.yml}, schon bevor der Controller läuft.
 */
public final class Dateigrenzen {

	public static final DataSize JE_DATEI = DataSize.ofMegabytes(10);

	public static final DataSize JE_IMPORT = DataSize.ofMegabytes(100);

	public static final DataSize JE_HAUSHALT = DataSize.ofMegabytes(500);

	private Dateigrenzen() {
	}

	/**
	 * @param bisher Summe der Dateien, die der Import schon hat
	 * @param imHaushalt Summe der Dateien aller offenen Importe des Haushalts, dieser eingeschlossen
	 * @throws KontoimportException {@code DATEI_LEER}, {@code DATEI_ZU_GROSS}, {@code IMPORT_ZU_GROSS} oder
	 *         {@code DATEIEN_IM_HAUSHALT_ZU_GROSS}, in dieser Reihenfolge geprüft
	 */
	static void pruefen(UUID kontoimportId, long groesse, long bisher, long imHaushalt) {
		if (groesse <= 0) {
			throw KontoimportException.dateiLeer(kontoimportId);
		}
		if (groesse > JE_DATEI.toBytes()) {
			throw KontoimportException.dateiZuGross(kontoimportId, JE_DATEI);
		}
		if (bisher + groesse > JE_IMPORT.toBytes()) {
			throw KontoimportException.importZuGross(kontoimportId, JE_IMPORT);
		}
		if (imHaushalt + groesse > JE_HAUSHALT.toBytes()) {
			throw KontoimportException.dateienImHaushaltZuGross(kontoimportId, JE_HAUSHALT);
		}
	}

}
