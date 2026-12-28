package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Ein Jahr unter „Gelesene Dateien“. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Import-Vorschau“.
 */
public record DateijahrAntwort(
		@Nullable Integer jahr,
		int dateien,
		int buchungen,
		List<JahresdateiAntwort> eintraege) {

	public DateijahrAntwort {
		eintraege = List.copyOf(eintraege);
	}

	static DateijahrAntwort aus(Vorschau.Jahr jahr, List<KontoimportDatei> dateien) {
		return new DateijahrAntwort(jahr.jahr(), jahr.dateien(), jahr.buchungen(), jahr.eintraege().stream()
				.map(eintrag -> JahresdateiAntwort.aus(eintrag, dateien.get(eintrag.datei())))
				.toList());
	}

}
