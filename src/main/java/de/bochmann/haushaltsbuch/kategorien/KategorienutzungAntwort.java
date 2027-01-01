package de.bochmann.haushaltsbuch.kategorien;

/**
 * Die Nutzung einer Kategorie in {@link KategorieAntwort}; Bedeutung der Felder: {@code docs/api/kategorien.md},
 * Abschnitt „Kategorien abrufen“.
 */
public record KategorienutzungAntwort(long buchungen, long vertraege, long regeln, boolean weitereNichtSichtbare) {

	static KategorienutzungAntwort aus(Kategorienutzung.Nutzung nutzung) {
		return new KategorienutzungAntwort(nutzung.buchungen(), nutzung.vertraege(), nutzung.regeln(),
				nutzung.weitereNichtSichtbare());
	}

}
