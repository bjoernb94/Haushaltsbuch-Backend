package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Die Aggregatregeln der Kategorie (ADR 0024): Regeln über mehrere Felder, Spring-frei, ohne „heute“ und ohne
 * Datenbank; dieselben sichert die Tabelle {@code kategorie} mit {@code CHECK}. Was die Datenbank braucht (Name frei,
 * Verwendung nicht gebraucht), prüft {@link KategorieService}. Codes: {@code docs/api/kategorien.md}.
 */
final class Kategorieregeln {

	static final String SCHLUESSEL_ODER_NAME = "SchluesselOderName";

	static final String MINDESTENS_EINE_VERWENDUNG = "MindestensEineVerwendung";

	static final String VERTRAEGE_NUR_BEI_AUSGABE = "VertraegeNurBeiAusgabe";

	private Kategorieregeln() {
	}

	static List<Verstoss> pruefe(@Nullable KategorieSchluessel schluessel, @Nullable String name,
			@Nullable Kategorieart art, boolean fuerBuchungen, boolean fuerVertraege) {
		List<Verstoss> verstoesse = new ArrayList<>();
		if ((schluessel == null) == (name == null)) {
			verstoesse.add(new Verstoss("name", SCHLUESSEL_ODER_NAME));
		}
		if (!fuerBuchungen && !fuerVertraege) {
			verstoesse.add(new Verstoss("fuerBuchungen", MINDESTENS_EINE_VERWENDUNG));
		}
		if (fuerVertraege && art != Kategorieart.AUSGABE) {
			verstoesse.add(new Verstoss("art", VERTRAEGE_NUR_BEI_AUSGABE));
		}
		return verstoesse;
	}

}
