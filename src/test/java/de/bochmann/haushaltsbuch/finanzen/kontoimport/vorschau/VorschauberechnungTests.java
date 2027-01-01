package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bestandsbuchung;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Die Fälle der {@link Vorschauberechnung} als Dateien unter {@code src/test/resources/finanzen/vorschau}: je Datei das
 * Konto, die Dateien des Imports und die Entscheidungen rein, die {@link Vorschau} raus. Dazu gehört jeder Fall der
 * Spec-Tabelle „Welche Bereiche in welchem Fall“ und jede Regel der Dubletten ({@link Dublettenabgleich}). Ein neuer
 * Fall ist eine neue Datei.
 */
class VorschauberechnungTests {

	private static final String ORDNER = "finanzen/vorschau";

	private static final JsonMapper JSON = JsonMapper.builder()
			.enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
			.build();

	/**
	 * Inhalt einer Datei; jedes Feld muss dastehen, auch leer, damit kein Fall still etwas weglässt. Nur die Angaben der
	 * Bank einer gelesenen Zeile und einer Buchung des Kontos dürfen fehlen ({@link #lesen}): Die Vorschau zeigt sie
	 * nicht, nur wie viele Buchungen sie vervollständigt.
	 */
	record Fall(String beschreibung, Konto konto, List<Vorschaudatei> dateien,
			Vorschauberechnung.Eingaben entscheidungen, Vorschau erwartet) {
	}

	/** @param buchungen in der Reihenfolge, in der sie angelegt wurden */
	record Konto(@Nullable KontostandAm bekannterKontostand, List<Auszug> auszuege, List<Bestandsbuchung> buchungen) {
	}

	/** Eine Zeile oder Buchung ohne {@code bankangaben} hat keine. */
	private static Fall lesen(Path datei) {
		JsonNode fall = JSON.readTree(datei.toFile());
		JsonNode keine = JSON.valueToTree(Bankangaben.KEINE);
		for (JsonNode buchung : fall.get("konto").get("buchungen")) {
			ohneAngabenKeine(buchung, keine);
		}
		for (JsonNode vorschaudatei : fall.get("dateien")) {
			for (JsonNode zeile : vorschaudatei.get("zeilen")) {
				ohneAngabenKeine(zeile, keine);
			}
		}
		return JSON.treeToValue(fall, Fall.class);
	}

	private static void ohneAngabenKeine(JsonNode knoten, JsonNode keine) {
		if (!knoten.has("bankangaben")) {
			((ObjectNode) knoten).set("bankangaben", keine);
		}
	}

	static Stream<Path> faelle() throws IOException, URISyntaxException {
		Path ordner = Path.of(Objects.requireNonNull(VorschauberechnungTests.class.getClassLoader()
				.getResource(ORDNER)).toURI());
		try (Stream<Path> dateien = Files.list(ordner)) {
			return dateien.filter(datei -> datei.toString().endsWith(".json")).sorted().toList().stream();
		}
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("faelle")
	void berechnetWieInDerDatei(Path datei) {
		Fall fall = lesen(datei);

		Vorschau vorschau = Vorschauberechnung.berechnen(fall.konto().buchungen(), fall.konto().auszuege(),
				fall.konto().bekannterKontostand(), fall.dateien(), fall.entscheidungen());

		assertThat(vorschau).as(fall.beschreibung()).isEqualTo(fall.erwartet());
	}

	/** Fertig, wenn: Alle Fälle der Spec-Tabelle sind Testfälle. */
	@Test
	void gibtEsDieFaelleDerSpecTabelle() throws Exception {
		assertThat(faelle().map(datei -> datei.getFileName().toString()))
				.contains("spec-monatsauszug-schliesst-an.json", "spec-erster-import-pdf.json",
						"spec-erster-import-csv-ohne-saldo.json", "spec-weiterer-csv-import-vergleich.json",
						"spec-weiterer-csv-import-anderer-betrag.json", "spec-aeltere-auszuege.json",
						"spec-auszug-dazwischen-fehlt.json", "spec-datei-ausgelassen.json",
						"spec-buchung-schon-von-hand-erfasst.json");
	}

	/**
	 * Fertig, wenn (#324): Jede Regel der Dubletten hat Testfälle als Dateien, auch mehrere passende Buchungen bei
	 * gleichem Betrag; dieselbe Buchung als CSV und als Umsatzanzeige-PDF ist ein eindeutiger Treffer mit dem Text der
	 * CSV.
	 */
	@Test
	void gibtEsDieFaelleDerDubletten() throws Exception {
		assertThat(faelle().map(datei -> datei.getFileName().toString()))
				.contains("csv-und-umsatzanzeige-pdf.json", "pdf-mit-saldo-vor-csv.json", "schon-importiert.json",
						"nur-dubletten-zusammenfuehren.json", "nur-dubletten-beide-behalten.json", "nach-anzahl.json",
						"unsicher-schon-importiert.json", "spec-buchung-schon-von-hand-erfasst.json",
						"offene-von-hand-frueherer-zeitraum.json", "nicht-gefunden.json");
	}

}
