package de.bochmann.haushaltsbuch.kategorien;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Eine Kategorie des aktuellen Haushalts für andere Module. Genau eins von {@code schluessel} (Standardkategorie, die
 * SPA übersetzt ihn) und {@code name} ist gesetzt; Bedeutung der Felder: {@code docs/api/kategorien.md}.
 */
public record Kategorieangaben(UUID id, @Nullable KategorieSchluessel schluessel, @Nullable String name,
		Kategorieart art, boolean fuerBuchungen, boolean fuerVertraege, Kategoriefarbe farbe, boolean ausgeblendet) {

	static Kategorieangaben aus(Kategorie kategorie) {
		return new Kategorieangaben(kategorie.getId(), kategorie.getSchluessel(), kategorie.getName(),
				kategorie.getArt(), kategorie.isFuerBuchungen(), kategorie.isFuerVertraege(), kategorie.getFarbe(),
				kategorie.isAusgeblendet());
	}

}
