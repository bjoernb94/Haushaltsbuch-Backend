package de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht;

import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.kategorien.Kategorieangaben;
import de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Kategorie eines Vertrags in Antworten, aus dem Katalog des Haushalts (Modul {@code kategorien}); Bedeutung der
 * Felder: {@code docs/api/vertraege.md}, Abschnitt „Kategorien“.
 */
public record VertragKategorieAntwort(UUID id, @Nullable KategorieSchluessel schluessel, @Nullable String name,
		Kategoriefarbe farbe) {

	static VertragKategorieAntwort aus(Kategorieangaben kategorie) {
		return new VertragKategorieAntwort(kategorie.id(), kategorie.schluessel(), kategorie.name(), kategorie.farbe());
	}

}
