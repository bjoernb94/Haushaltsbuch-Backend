package de.bochmann.haushaltsbuch.finanzen.berechnung;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Die Fälle der {@link Kontoberechnung} als Dateien unter {@code src/test/resources/finanzen/berechnung}: je Datei
 * Buchungen, Auszüge mit Salden und bekannter Kontostand rein, die {@link Kontowerte} raus. Ein neuer Fall ist eine
 * neue Datei.
 */
class KontoberechnungTests {

	private static final String ORDNER = "finanzen/berechnung";

	private static final JsonMapper JSON = JsonMapper.builder()
			.enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
			.build();

	/** Inhalt einer Datei; jedes Feld muss dastehen, auch leer, damit kein Fall still etwas weglässt. */
	record Fall(String beschreibung, @Nullable KontostandAm bekannterKontostand, List<Auszug> auszuege,
			List<Kontobuchung> buchungen, Erwartet erwartet) {
	}

	record Erwartet(@Nullable BigDecimal kontostand, @Nullable LocalDate stand, int buchungenVonHand,
			@Nullable KontostandAm anfangsbestand, @Nullable Herleitung anfangsbestandHerleitung,
			@Nullable LocalDate ersterBuchungstag, List<Auszugszeitraum> abgedeckteZeitraeume,
			List<Ausgleich> ausgleiche, List<Auszugszeitraum> fehlendeZeitraeume) {

		Kontowerte werte() {
			return new Kontowerte(kontostand, stand, buchungenVonHand, anfangsbestand, anfangsbestandHerleitung,
					ersterBuchungstag, abgedeckteZeitraeume, ausgleiche, fehlendeZeitraeume);
		}

	}

	static Stream<Path> faelle() throws IOException, URISyntaxException {
		Path ordner = Path.of(Objects.requireNonNull(KontoberechnungTests.class.getClassLoader().getResource(ORDNER))
				.toURI());
		try (Stream<Path> dateien = Files.list(ordner)) {
			return dateien.filter(datei -> datei.toString().endsWith(".json")).sorted().toList().stream();
		}
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("faelle")
	void berechnetWieInDerDatei(Path datei) {
		Fall fall = JSON.readValue(datei.toFile(), Fall.class);

		Kontowerte werte = Kontoberechnung.werte(fall.buchungen(), fall.auszuege(), fall.bekannterKontostand());

		assertThat(werte).as(fall.beschreibung()).isEqualTo(fall.erwartet().werte());
	}

	@Test
	void gibtEsDieFaelleAusDerSpec() throws Exception {
		assertThat(faelle().map(datei -> datei.getFileName().toString()))
				.contains("spec-anfangsbestand-dezember-importiert.json",
						"spec-anfangsbestand-november-kommt-dazu.json", "spec-ausgleich-februar-fehlt.json");
	}

	@Test
	void berechnetKeineBerechnetenBuchungen() {
		assertThatThrownBy(() -> new Kontobuchung(LocalDate.of(2026, 12, 1), BigDecimal.ONE,
				Buchungsherkunft.ANFANGSBESTAND))
				.isInstanceOf(IllegalArgumentException.class);
	}

}
