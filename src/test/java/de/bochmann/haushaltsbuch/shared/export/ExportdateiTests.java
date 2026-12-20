package de.bochmann.haushaltsbuch.shared.export;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExportdateiTests {

	private static final Beschreibung BESCHREIBUNG = new Beschreibung("Beispiel", "example");

	@Test
	void maskiertTrennzeichenAnfuehrungszeichenUndZeilenumbrueche() {
		assertThat(csv("a,b", "sagt \"ja\"", "eins\nzwei", "drei\r\nvier", "einfach; äöü"))
				.isEqualTo("\"a,b\",\"sagt \"\"ja\"\"\",\"eins\nzwei\",\"drei\r\nvier\",einfach; äöü\r\n");
	}

	@Test
	void schreibtWerteUnabhaengigVonDerSprache() {
		UUID id = UUID.randomUUID();

		assertThat(csv(id, new BigDecimal("1234.50"), new BigDecimal("1E+3"), LocalDate.of(2026, 2, 3),
				Instant.parse("2026-02-03T04:05:06Z"), true, 7, null))
				.isEqualTo(id + ",1234.50,1000,2026-02-03,2026-02-03T04:05:06Z,true,7,\r\n");
	}

	@Test
	void ohneZeilenNurDieKopfzeile() {
		assertThat(new Exportdatei("leer", BESCHREIBUNG, List.of("id", "name"), List.of()).csv())
				.isEqualTo("id,name\r\n");
	}

	@Test
	void zeileMussZuDenSpaltenPassen() {
		assertThatThrownBy(() -> new Exportdatei("falsch", BESCHREIBUNG, List.of("id", "name"),
				List.of(List.of("geheim"))))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("falsch.csv")
				.hasMessageNotContaining("geheim");
	}

	@Test
	void unbekannterTypIstEinFehler() {
		assertThatThrownBy(() -> csv(new Object())).isInstanceOf(IllegalArgumentException.class);
	}

	/** Eine Zeile mit diesen Werten, ohne die Kopfzeile. */
	private static String csv(Object... werte) {
		List<String> spalten = Arrays.stream(werte).map(wert -> "s").toList();
		String csv = new Exportdatei("test", BESCHREIBUNG, spalten, List.of(Arrays.asList(werte))).csv();
		return csv.substring(csv.indexOf("\r\n") + 2);
	}

}
