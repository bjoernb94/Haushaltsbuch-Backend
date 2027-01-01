package de.bochmann.haushaltsbuch.kategorien;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * Angaben zum Ändern einer Kategorie: die Felder von {@link KategorieAnfrage} plus {@code version}, dazu
 * {@code schluessel} und {@code ausgeblendet}. Genau eins von {@code schluessel} und {@code name}, wie {@code GET} sie
 * liefert; das prüfen die {@link Kategorieregeln}, daher sind beide hier nicht Pflicht. Bedeutung der Felder:
 * {@code docs/api/kategorien.md}, Abschnitt „Kategorie ändern“.
 */
record KategorieAenderung(
		@NotNull Long version,
		@Nullable KategorieSchluessel schluessel,
		@Size(max = Kategorie.NAME_LAENGE) @Nullable String name,
		@NotNull Kategorieart art,
		@NotNull Boolean fuerBuchungen,
		@NotNull Boolean fuerVertraege,
		@NotNull Kategoriefarbe farbe,
		@NotNull Boolean ausgeblendet) {
}
