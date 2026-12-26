package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importstand;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/** Der offene Import eines Kontos; siehe {@code docs/api/finanzen.md}, Abschnitt „Antwort“. */
record OffenerImportAntwort(UUID id, Importzustand zustand) {

	static @Nullable OffenerImportAntwort aus(Importstand.@Nullable OffenerImport offenerImport) {
		return offenerImport == null ? null : new OffenerImportAntwort(offenerImport.id(), offenerImport.zustand());
	}

}
