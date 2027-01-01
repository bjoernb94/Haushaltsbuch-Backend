package de.bochmann.haushaltsbuch.kategorien;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/** Die Vorgaben der Standardkategorien halten die Regeln des Katalogs ein (wie die Datenbank sie prüft). */
class KategorieSchluesselTests {

	@Test
	void fuenfzehnStandardkategorien() {
		assertThat(KategorieSchluessel.values()).hasSize(15);
	}

	@Test
	void vorgabenHaltenDieRegelnEin() {
		assertThat(KategorieSchluessel.values()).allSatisfy(schluessel -> {
			assertThat(schluessel.fuerBuchungen() || schluessel.fuerVertraege()).as(schluessel.name()).isTrue();
			if (schluessel.fuerVertraege()) {
				assertThat(schluessel.art()).as(schluessel.name()).isEqualTo(Kategorieart.AUSGABE);
			}
		});
	}

	@Test
	void jedeArtHatEineStandardkategorie() {
		assertThat(Arrays.stream(KategorieSchluessel.values()).map(KategorieSchluessel::art).distinct())
				.containsExactlyInAnyOrder(Kategorieart.values());
	}

}
