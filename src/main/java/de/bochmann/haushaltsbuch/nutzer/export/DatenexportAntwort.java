package de.bochmann.haushaltsbuch.nutzer.export;

import org.jspecify.annotations.Nullable;

import java.time.Instant;

/** Stand des Datenexports. Felder siehe {@code docs/api.md}, Abschnitt „Daten exportieren“. */
record DatenexportAntwort(Exportstatus status, @Nullable Instant angefordertAm,
		@Nullable Instant erneutMoeglichAb) {

	static final DatenexportAntwort KEINER = new DatenexportAntwort(Exportstatus.KEINER, null, null);

	static DatenexportAntwort aus(Datenexport export) {
		return new DatenexportAntwort(export.getStatus(), export.getAngefordertAm(), export.erneutMoeglichAb());
	}

}
