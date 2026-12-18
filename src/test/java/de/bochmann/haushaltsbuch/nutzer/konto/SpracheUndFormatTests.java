package de.bochmann.haushaltsbuch.nutzer.konto;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SpracheUndFormatTests {

	/** Dieselben Tags in derselben Reihenfolge in Fehlerantwort und OpenAPI ({@code parameter}) wie im Schema. */
	@Test
	void erlaubteSprachenWieDasEnum() throws NoSuchMethodException {
		var sprachen = (String[]) ErlaubteSprache.class.getMethod("sprachen").getDefaultValue();

		assertThat(sprachen).containsExactly(Arrays.stream(Sprache.values()).map(Sprache::tag).toArray(String[]::new));
	}

	@Test
	void erlaubteFormateWieDasEnum() throws NoSuchMethodException {
		var formate = (String[]) ErlaubtesFormat.class.getMethod("formate").getDefaultValue();

		assertThat(formate).containsExactly(Arrays.stream(Format.values()).map(Format::tag).toArray(String[]::new));
	}

	@Test
	void ausDemTag() {
		assertThat(Sprache.aus("en")).isEqualTo(Sprache.EN);
		assertThat(Format.aus("en-GB")).isEqualTo(Format.EN_GB);
		assertThatThrownBy(() -> Format.aus("DE_DE")).isInstanceOf(IllegalArgumentException.class);
	}

}
