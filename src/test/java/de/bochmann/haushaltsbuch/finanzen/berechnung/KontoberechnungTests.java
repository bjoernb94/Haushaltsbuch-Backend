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

	/**
	 * KS-9: Die Abweichung vom Kontostand laut Auszug sind die Buchungen von Hand, getrennt nach bis zum Stand (auch an
	 * einem Tag ohne Auszug) und danach; importierte zählen nicht.
	 */
	@Test
	void abweichungVomAuszugTrenntBuchungenVonHandAmStand() {
		LocalDate stand = LocalDate.of(2026, 12, 20);
		List<Kontobuchung> buchungen = List.of(
				new Kontobuchung(LocalDate.of(2026, 12, 18), new BigDecimal("-92.00"), Buchungsherkunft.IMPORT),
				new Kontobuchung(LocalDate.of(2026, 12, 19), new BigDecimal("-39.90"), Buchungsherkunft.VON_HAND),
				new Kontobuchung(LocalDate.of(2026, 11, 15), new BigDecimal("10.00"), Buchungsherkunft.VON_HAND),
				new Kontobuchung(stand, new BigDecimal("-1.00"), Buchungsherkunft.VON_HAND),
				new Kontobuchung(LocalDate.of(2026, 12, 21), new BigDecimal("-42.00"), Buchungsherkunft.VON_HAND));

		assertThat(Kontoberechnung.abweichungVomAuszug(buchungen, stand))
				.isEqualTo(new AbweichungVomAuszug(new BigDecimal("-30.90"), new BigDecimal("-42.00")));
	}

	@Test
	void abweichungVomAuszugOhneBuchungenAufEinerSeiteLeer() {
		LocalDate stand = LocalDate.of(2026, 12, 20);
		var davor = new Kontobuchung(LocalDate.of(2026, 12, 19), new BigDecimal("-39.90"), Buchungsherkunft.VON_HAND);
		var danach = new Kontobuchung(LocalDate.of(2026, 12, 21), new BigDecimal("-42.00"),
				Buchungsherkunft.VON_HAND);
		var importiert = new Kontobuchung(LocalDate.of(2026, 12, 18), new BigDecimal("-92.00"),
				Buchungsherkunft.IMPORT);

		assertThat(Kontoberechnung.abweichungVomAuszug(List.of(davor), stand))
				.isEqualTo(new AbweichungVomAuszug(new BigDecimal("-39.90"), null));
		assertThat(Kontoberechnung.abweichungVomAuszug(List.of(danach), stand))
				.isEqualTo(new AbweichungVomAuszug(null, new BigDecimal("-42.00")));
		assertThat(Kontoberechnung.abweichungVomAuszug(List.of(importiert), stand)).isNull();
	}

	@Test
	void berechnetKeineBerechnetenBuchungen() {
		assertThatThrownBy(() -> new Kontobuchung(LocalDate.of(2026, 12, 1), BigDecimal.ONE,
				Buchungsherkunft.ANFANGSBESTAND))
				.isInstanceOf(IllegalArgumentException.class);
	}

}
