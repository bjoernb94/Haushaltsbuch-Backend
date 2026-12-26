package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DateinamenTests {

	@Test
	void ohnePfad() {
		assertThat(Dateinamen.bereinigt("C:\\Users\\erika\\Umsaetze.csv")).isEqualTo("Umsaetze.csv");
		assertThat(Dateinamen.bereinigt("/home/erika/Umsaetze.csv")).isEqualTo("Umsaetze.csv");
	}

	/** Ein umgekehrter Text ließe „gpj.exe“ wie „exe.jpg“ aussehen. */
	@Test
	void ohneSteuerzeichenUndSchreibrichtung() {
		assertThat(Dateinamen.bereinigt(" Auszug\u202Egpj.exe\n\t")).isEqualTo("Auszuggpj.exe");
		assertThat(Dateinamen.bereinigt("Kontoauszug Oktober.pdf")).isEqualTo("Kontoauszug Oktober.pdf");
	}

	@Test
	void leerIstNull() {
		assertThat(Dateinamen.bereinigt(null)).isNull();
		assertThat(Dateinamen.bereinigt(" \u200B ")).isNull();
		assertThat(Dateinamen.bereinigt("ordner/")).isNull();
	}

	/** Am Ende gekürzt, aber nicht mitten in einem Emoji. */
	@Test
	void hoechstensLaenge() {
		assertThat(Dateinamen.bereinigt("a".repeat(300))).hasSize(Dateinamen.LAENGE);
		String emoji = "a".repeat(Dateinamen.LAENGE - 1) + "😀.csv";
		assertThat(Dateinamen.bereinigt(emoji)).isEqualTo("a".repeat(Dateinamen.LAENGE - 1));
	}

}
