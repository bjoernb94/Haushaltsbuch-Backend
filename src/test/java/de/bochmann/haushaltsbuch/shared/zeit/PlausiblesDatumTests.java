package de.bochmann.haushaltsbuch.shared.zeit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlausiblesDatumTests {

	private final PlausiblesDatum.Pruefung pruefung = new PlausiblesDatum.Pruefung();

	@BeforeEach
	void standardgrenzen() throws NoSuchFieldException {
		pruefung.initialize(Angabe.class.getDeclaredField("wert").getAnnotation(PlausiblesDatum.class));
	}

	@Test
	void grenzenGehoerenDazu() {
		assertThat(pruefung.isValid("1900-01-01", null)).isTrue();
		assertThat(pruefung.isValid("2199-12-31", null)).isTrue();
		assertThat(pruefung.isValid(null, null)).isTrue();
	}

	@Test
	void ausserhalbUngueltig() {
		assertThat(pruefung.isValid("1899-12-31", null)).isFalse();
		assertThat(pruefung.isValid("2200-01-01", null)).isFalse();
		assertThat(pruefung.isValid("9999-12-31", null)).isFalse();
	}

	/** Prüft {@link Datum}; hier zählte er sonst doppelt. */
	@Test
	void keinDatumPruefenNicht() {
		assertThat(pruefung.isValid("31.12.1899", null)).isTrue();
		assertThat(pruefung.isValid("1899-02-30", null)).isTrue();
	}

	private record Angabe(@PlausiblesDatum String wert) {
	}

}
