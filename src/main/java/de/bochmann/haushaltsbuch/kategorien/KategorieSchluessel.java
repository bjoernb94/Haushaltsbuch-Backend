package de.bochmann.haushaltsbuch.kategorien;

import static de.bochmann.haushaltsbuch.kategorien.Kategorieart.AUSGABE;
import static de.bochmann.haushaltsbuch.kategorien.Kategorieart.EINNAHME;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.BLAU;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.BRAUN;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.GELB;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.GRAU;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.GRUEN;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.INDIGO;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.OLIV;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.ORANGE;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.PFLAUME;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.PINK;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.TUERKIS;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.VIOLETT;

/**
 * Schlüssel der Standardkategorien, die die SPA übersetzt, mit den Angaben, mit denen jeder neue Haushalt sie als
 * Kopie bekommt. Die Reihenfolge ist die der Auswahllisten. Bestehende Haushalte hat Migration V32 mit denselben
 * Angaben versorgt, die Farben hat V33 an den Canvas angeglichen (#427); ein neuer Schlüssel kommt also nur in neue
 * Haushalte. Die Farben legt der Canvas fest: 13 Ausgaben auf 12 Farben, nur Gesundheit teilt sich Pink mit Mobilfunk
 * &amp; Internet.
 */
public enum KategorieSchluessel {

	STREAMING_ABOS(AUSGABE, true, VIOLETT),
	SOFTWARE_APPS(AUSGABE, true, BLAU),
	VERSICHERUNG(AUSGABE, true, TUERKIS),
	MOBILFUNK_INTERNET(AUSGABE, true, PINK),
	MITGLIEDSCHAFTEN(AUSGABE, true, ORANGE),
	GEBUEHREN_BEITRAEGE(AUSGABE, true, GELB),
	SONSTIGES(AUSGABE, true, GRAU),
	LEBENSMITTEL(AUSGABE, false, GRUEN),
	WOHNEN(AUSGABE, true, BRAUN),
	MOBILITAET(AUSGABE, true, INDIGO),
	GESUNDHEIT(AUSGABE, true, PINK),
	FREIZEIT(AUSGABE, true, PFLAUME),
	KLEIDUNG(AUSGABE, false, OLIV),
	GEHALT(EINNAHME, false, GRUEN),
	UMBUCHUNG(Kategorieart.UMBUCHUNG, false, GRAU);

	private final Kategorieart art;

	private final boolean fuerVertraege;

	private final Kategoriefarbe farbe;

	KategorieSchluessel(Kategorieart art, boolean fuerVertraege, Kategoriefarbe farbe) {
		this.art = art;
		this.fuerVertraege = fuerVertraege;
		this.farbe = farbe;
	}

	public Kategorieart art() {
		return art;
	}

	/** Alle Standardkategorien gelten für Buchungen. */
	public boolean fuerBuchungen() {
		return true;
	}

	public boolean fuerVertraege() {
		return fuerVertraege;
	}

	public Kategoriefarbe farbe() {
		return farbe;
	}

}
