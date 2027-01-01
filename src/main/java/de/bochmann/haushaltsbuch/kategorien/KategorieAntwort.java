package de.bochmann.haushaltsbuch.kategorien;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Eine Kategorie des Katalogs mit allen Angaben; Bedeutung der Felder: {@code docs/api/kategorien.md}, Abschnitt
 * „Kategorien abrufen“. {@code version} braucht erst das Ändern (#34); die Antwort hat sie schon jetzt, damit sie sich
 * dann nicht ändert.
 */
public record KategorieAntwort(UUID id, long version, @Nullable KategorieSchluessel schluessel,
		@Nullable String name, Kategorieart art, boolean fuerBuchungen, boolean fuerVertraege, Kategoriefarbe farbe,
		boolean ausgeblendet) {

	static KategorieAntwort aus(Kategorie kategorie) {
		return new KategorieAntwort(kategorie.getId(), kategorie.getVersion(), kategorie.getSchluessel(),
				kategorie.getName(), kategorie.getArt(), kategorie.isFuerBuchungen(), kategorie.isFuerVertraege(),
				kategorie.getFarbe(), kategorie.isAusgeblendet());
	}

}
