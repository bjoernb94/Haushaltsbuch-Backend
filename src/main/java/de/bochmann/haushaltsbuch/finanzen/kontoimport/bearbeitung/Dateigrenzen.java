package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportException;
import org.springframework.util.unit.DataSize;

import java.util.UUID;

/**
 * Wie groß Dateien eines Imports sein dürfen (IM-10). Die Anzahl ist nicht begrenzt (IM-3); die Summe je Import schon,
 * damit niemand die Datenbank füllt. Monatliche Auszüge sind etwa 100 KB groß, die Grenze erreicht also nur, wer
 * absichtlich große Dateien hochlädt. Die gleiche Grenze je Datei setzt {@code spring.servlet.multipart} in
 * {@code application.yml}, schon bevor der Controller läuft.
 */
public final class Dateigrenzen {

	public static final DataSize JE_DATEI = DataSize.ofMegabytes(10);

	public static final DataSize JE_IMPORT = DataSize.ofMegabytes(100);

	private Dateigrenzen() {
	}

	/**
	 * @param bisher Summe der Dateien, die der Import schon hat
	 * @throws KontoimportException {@code DATEI_LEER}, {@code DATEI_ZU_GROSS} oder {@code IMPORT_ZU_GROSS}
	 */
	static void pruefen(UUID kontoimportId, long groesse, long bisher) {
		if (groesse <= 0) {
			throw KontoimportException.dateiLeer(kontoimportId);
		}
		if (groesse > JE_DATEI.toBytes()) {
			throw KontoimportException.dateiZuGross(kontoimportId, JE_DATEI);
		}
		if (bisher + groesse > JE_IMPORT.toBytes()) {
			throw KontoimportException.importZuGross(kontoimportId, JE_IMPORT);
		}
	}

}
