package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.kategorien.Kategorieangaben;
import de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe;
import de.bochmann.haushaltsbuch.kategorien.Kategorien;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Kategorie einer Buchung in Antworten, aus dem Katalog des Haushalts (Modul {@code kategorien}); Bedeutung der
 * Felder: {@code docs/api/finanzen.md}, Abschnitt „Buchung“.
 */
public record BuchungKategorieAntwort(UUID id, @Nullable KategorieSchluessel schluessel, @Nullable String name,
		Kategoriefarbe farbe) {

	static BuchungKategorieAntwort aus(Kategorieangaben kategorie) {
		return new BuchungKategorieAntwort(kategorie.id(), kategorie.schluessel(), kategorie.name(), kategorie.farbe());
	}

	/** Die Kategorien der Buchungen mit einer Abfrage; offene Buchungen fehlen. */
	public static Map<UUID, BuchungKategorieAntwort> zu(Collection<Buchung> buchungen, Kategorien kategorien) {
		var ids = buchungen.stream().map(Buchung::getKategorieId).filter(Objects::nonNull).toList();
		if (ids.isEmpty()) {
			return Map.of();
		}
		return kategorien.angaben(ids).values().stream()
				.collect(Collectors.toMap(Kategorieangaben::id, BuchungKategorieAntwort::aus));
	}

	/** Die Kategorie der Buchung aus {@link #zu}; {@code null}, wenn sie offen ist. */
	public static @Nullable BuchungKategorieAntwort von(Buchung buchung, Map<UUID, BuchungKategorieAntwort> kategorien) {
		UUID id = buchung.getKategorieId();
		return id == null ? null : kategorien.get(id);
	}

}
