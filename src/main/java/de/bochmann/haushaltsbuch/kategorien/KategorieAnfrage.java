package de.bochmann.haushaltsbuch.kategorien;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Angaben zum Anlegen einer eigenen Kategorie; Bedeutung der Felder: {@code docs/api/kategorien.md}, Abschnitt
 * „Kategorie anlegen“. Ohne {@code schluessel}: Standardkategorien gibt es nur aus dem Katalog eines neuen Haushalts.
 */
record KategorieAnfrage(
		@NotNull @Size(max = Kategorie.NAME_LAENGE) String name,
		@NotNull Kategorieart art,
		@NotNull Boolean fuerBuchungen,
		@NotNull Boolean fuerVertraege,
		@NotNull Kategoriefarbe farbe) {
}
