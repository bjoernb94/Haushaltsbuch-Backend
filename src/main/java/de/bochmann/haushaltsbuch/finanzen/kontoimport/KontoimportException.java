package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import de.bochmann.haushaltsbuch.shared.fehler.Probleme;
import org.springframework.http.HttpStatus;
import org.springframework.util.unit.DataSize;

import java.util.UUID;

/**
 * Was am Kontoimport gerade nicht geht, mit Status und Code für die Controller; Bedeutung der Codes:
 * {@code docs/api/finanzen.md}, Abschnitt „Fehlercodes“. Die Meldung nennt nur IDs, sie kann im Log landen.
 */
public class KontoimportException extends RuntimeException {

	public static final String IMPORT_OFFEN = "IMPORT_OFFEN";

	public static final String BANK_NICHT_LESBAR = "BANK_NICHT_LESBAR";

	public static final String IMPORT_NICHT_AENDERBAR = "IMPORT_NICHT_AENDERBAR";

	public static final String IMPORT_OHNE_DATEIEN = "IMPORT_OHNE_DATEIEN";

	public static final String DATEI_LEER = "DATEI_LEER";

	public static final String IMPORT_ZU_GROSS = "IMPORT_ZU_GROSS";

	public static final String DATEIEN_IM_HAUSHALT_ZU_GROSS = "DATEIEN_IM_HAUSHALT_ZU_GROSS";

	public static final String VORSCHAU_VERALTET = "VORSCHAU_VERALTET";

	public static final String KEINE_NEUEN_BUCHUNGEN = "KEINE_NEUEN_BUCHUNGEN";

	private final HttpStatus status;

	private final String code;

	private KontoimportException(HttpStatus status, String code, String detail) {
		super(detail);
		this.status = status;
		this.code = code;
	}

	public static KontoimportException importOffen(UUID bankkontoId) {
		return new KontoimportException(HttpStatus.CONFLICT, IMPORT_OFFEN,
				"Bank account %s already has an open import.".formatted(bankkontoId));
	}

	public static KontoimportException bankNichtLesbar(UUID bankkontoId) {
		return new KontoimportException(HttpStatus.CONFLICT, BANK_NICHT_LESBAR,
				"Statements of the bank of account %s cannot be read.".formatted(bankkontoId));
	}

	public static KontoimportException nichtAenderbar(UUID kontoimportId, Importzustand zustand) {
		return new KontoimportException(HttpStatus.CONFLICT, IMPORT_NICHT_AENDERBAR,
				"Import %s cannot be changed in state %s.".formatted(kontoimportId, zustand));
	}

	public static KontoimportException ohneDateien(UUID kontoimportId) {
		return new KontoimportException(HttpStatus.CONFLICT, IMPORT_OHNE_DATEIEN,
				"Import %s has no files to read.".formatted(kontoimportId));
	}

	public static KontoimportException dateiLeer(UUID kontoimportId) {
		return new KontoimportException(HttpStatus.BAD_REQUEST, DATEI_LEER,
				"Empty file for import %s.".formatted(kontoimportId));
	}

	public static KontoimportException ohneDateinamen(UUID kontoimportId) {
		return new KontoimportException(HttpStatus.BAD_REQUEST, Probleme.ANFRAGE_UNGUELTIG,
				"File for import %s has no name.".formatted(kontoimportId));
	}

	public static KontoimportException dateiZuGross(UUID kontoimportId, DataSize grenze) {
		return new KontoimportException(HttpStatus.CONTENT_TOO_LARGE, Probleme.DATEI_ZU_GROSS,
				"File for import %s exceeds %s.".formatted(kontoimportId, grenze));
	}

	public static KontoimportException importZuGross(UUID kontoimportId, DataSize grenze) {
		return new KontoimportException(HttpStatus.CONTENT_TOO_LARGE, IMPORT_ZU_GROSS,
				"Files of import %s would exceed %s.".formatted(kontoimportId, grenze));
	}

	public static KontoimportException dateienImHaushaltZuGross(UUID kontoimportId, DataSize grenze) {
		return new KontoimportException(HttpStatus.CONTENT_TOO_LARGE, DATEIEN_IM_HAUSHALT_ZU_GROSS,
				"Files of open imports in the household of import %s would exceed %s.".formatted(kontoimportId,
						grenze));
	}

	public static KontoimportException vorschauVeraltet(UUID kontoimportId) {
		return new KontoimportException(HttpStatus.CONFLICT, VORSCHAU_VERALTET,
				"The bank account of import %s changed since the preview.".formatted(kontoimportId));
	}

	public static KontoimportException keineNeuenBuchungen(UUID kontoimportId) {
		return new KontoimportException(HttpStatus.CONFLICT, KEINE_NEUEN_BUCHUNGEN,
				"Import %s has no new bookings.".formatted(kontoimportId));
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getCode() {
		return code;
	}

}
