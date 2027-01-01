package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KategorieregelnTests {

	@Test
	void gueltigeKategorien() {
		assertThat(Kategorieregeln.pruefe(KategorieSchluessel.WOHNEN, null, Kategorieart.AUSGABE, true, true))
				.isEmpty();
		assertThat(Kategorieregeln.pruefe(null, "Zinsen", Kategorieart.EINNAHME, true, false)).isEmpty();
		assertThat(Kategorieregeln.pruefe(null, "Versicherung", Kategorieart.AUSGABE, false, true)).isEmpty();
	}

	@Test
	void genauEinsVonSchluesselUndName() {
		assertThat(Kategorieregeln.pruefe(KategorieSchluessel.WOHNEN, "Wohnen", Kategorieart.AUSGABE, true, false))
				.containsExactly(new Verstoss("name", "SchluesselOderName"));
		assertThat(Kategorieregeln.pruefe(null, null, Kategorieart.AUSGABE, true, false))
				.containsExactly(new Verstoss("name", "SchluesselOderName"));
	}

	@Test
	void mindestensEineVerwendungUndVertraegeNurBeiAusgabe() {
		assertThat(Kategorieregeln.pruefe(null, "Nichts", Kategorieart.AUSGABE, false, false))
				.containsExactly(new Verstoss("fuerBuchungen", "MindestensEineVerwendung"));
		assertThat(Kategorieregeln.pruefe(null, "Sparen", Kategorieart.UMBUCHUNG, false, true))
				.containsExactly(new Verstoss("art", "VertraegeNurBeiAusgabe"));
	}

}
