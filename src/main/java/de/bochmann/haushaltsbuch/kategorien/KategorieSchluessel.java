package de.bochmann.haushaltsbuch.kategorien;

import static de.bochmann.haushaltsbuch.kategorien.Kategorieart.AUSGABE;
import static de.bochmann.haushaltsbuch.kategorien.Kategorieart.EINNAHME;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.BLAU;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.GELB;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.GRAU;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.GRUEN;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.ORANGE;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.PINK;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.TUERKIS;
import static de.bochmann.haushaltsbuch.kategorien.Kategoriefarbe.VIOLETT;

/**
 * Schlüssel der Standardkategorien, die die SPA übersetzt, mit den Angaben, mit denen jeder neue Haushalt sie als
 * Kopie bekommt. Die Reihenfolge ist die der Auswahllisten. Bestehende Haushalte hat Migration V32 mit denselben
 * Angaben versorgt; ein neuer Schlüssel kommt also nur in neue Haushalte.
 */
public enum KategorieSchluessel {

	STREAMING_ABOS(AUSGABE, true, VIOLETT),
	SOFTWARE_APPS(AUSGABE, true, BLAU),
	VERSICHERUNG(AUSGABE, true, TUERKIS),
	MOBILFUNK_INTERNET(AUSGABE, true, ORANGE),
	MITGLIEDSCHAFTEN(AUSGABE, true, PINK),
	GEBUEHREN_BEITRAEGE(AUSGABE, true, GELB),
	SONSTIGES(AUSGABE, true, GRAU),
	LEBENSMITTEL(AUSGABE, false, GRUEN),
	WOHNEN(AUSGABE, true, BLAU),
	MOBILITAET(AUSGABE, true, ORANGE),
	GESUNDHEIT(AUSGABE, true, PINK),
	FREIZEIT(AUSGABE, true, VIOLETT),
	KLEIDUNG(AUSGABE, false, GELB),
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
