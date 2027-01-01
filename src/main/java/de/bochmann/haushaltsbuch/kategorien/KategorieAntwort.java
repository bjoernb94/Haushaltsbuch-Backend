package de.bochmann.haushaltsbuch.kategorien;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Eine Kategorie des Katalogs mit allen Angaben und ihrer Nutzung; Bedeutung der Felder:
 * {@code docs/api/kategorien.md}, Abschnitt „Kategorien abrufen“.
 */
public record KategorieAntwort(UUID id, long version, @Nullable KategorieSchluessel schluessel,
		@Nullable String name, Kategorieart art, boolean fuerBuchungen, boolean fuerVertraege, Kategoriefarbe farbe,
		boolean ausgeblendet, KategorienutzungAntwort nutzung) {

	static KategorieAntwort aus(Kategorie kategorie, Kategorienutzung.Nutzung nutzung) {
		return new KategorieAntwort(kategorie.getId(), kategorie.getVersion(), kategorie.getSchluessel(),
				kategorie.getName(), kategorie.getArt(), kategorie.isFuerBuchungen(), kategorie.isFuerVertraege(),
				kategorie.getFarbe(), kategorie.isAusgeblendet(), KategorienutzungAntwort.aus(nutzung));
	}

}
