package de.bochmann.haushaltsbuch.kategorien;

import org.jspecify.annotations.Nullable;

/**
 * Die Angaben, die {@link Kategorie#setzen} übernimmt, aus {@link KategorieAnfrage} oder {@link KategorieAenderung}.
 * Beim Anlegen ohne Schlüssel und nicht ausgeblendet.
 */
record Kategoriefelder(
		@Nullable KategorieSchluessel schluessel,
		@Nullable String name,
		Kategorieart art,
		boolean fuerBuchungen,
		boolean fuerVertraege,
		Kategoriefarbe farbe,
		boolean ausgeblendet) {

	static Kategoriefelder aus(KategorieAnfrage anfrage) {
		return new Kategoriefelder(null, anfrage.name(), anfrage.art(), anfrage.fuerBuchungen(),
				anfrage.fuerVertraege(), anfrage.farbe(), false);
	}

	static Kategoriefelder aus(KategorieAenderung aenderung) {
		return new Kategoriefelder(aenderung.schluessel(), aenderung.name(), aenderung.art(),
				aenderung.fuerBuchungen(), aenderung.fuerVertraege(), aenderung.farbe(), aenderung.ausgeblendet());
	}

}
