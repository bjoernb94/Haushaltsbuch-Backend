package de.bochmann.haushaltsbuch;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Erzwingt die Richtungen im Aufbau eines Themas mit Lesen und Ändern ({@code docs/entwicklung.md} „Aufbau eines
 * Fachmoduls“, ADR 0049): {@code bearbeitung} → {@code ansicht} → Thema. Auf {@code ansicht} und {@code bearbeitung}
 * eines Themas greift nur das Thema selbst zu und dort nur von oben: Das Paket des Themas und seine übrigen
 * Unterpakete kennen beide nicht, {@code ansicht} kennt {@code bearbeitung} nicht. Andere Themen nutzen das Thema über
 * sein Paket (Fassade, Schnittstellen). Liest nur die Klassen aus {@code src/main}; Javadoc zählt nicht, dort gilt
 * {@code {@code …}} statt {@code {@link …}} gegen die Richtung.
 */
class PaketaufbauArchitekturTests {

	/** Von unten nach oben; eine Stufe darf die darunter nutzen. */
	private static final List<String> STUFEN = List.of("ansicht", "bearbeitung");

	@Test
	void ansichtUndBearbeitungNurVonOben() {
		JavaClasses klassen = new ClassFileImporter()
				.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
				.importPackages("de.bochmann.haushaltsbuch");

		var verstoesse = new TreeSet<String>();
		klassen.forEach(klasse -> klasse.getDirectDependenciesFromSelf().stream()
				.filter(abhaengigkeit -> abhaengigkeit.getTargetClass().getPackageName()
						.startsWith("de.bochmann.haushaltsbuch"))
				.forEach(abhaengigkeit -> verstoss(abhaengigkeit.getOriginClass().getPackageName(),
						abhaengigkeit.getTargetClass().getPackageName())
						.ifPresent(grund -> verstoesse.add(beschreibung(abhaengigkeit, grund)))));

		assertThat(verstoesse).isEmpty();
	}

	/** Die Regel selbst, an Beispielen; sonst fiele ein Fehler in ihr erst auf, wenn jemand gegen sie verstößt. */
	@Test
	void regel() {
		String thema = "de.x.modul.konto";
		assertThat(verstoss(thema + ".bearbeitung", thema + ".ansicht")).isEmpty();
		assertThat(verstoss(thema + ".bearbeitung", thema)).isEmpty();
		assertThat(verstoss(thema + ".ansicht", thema + ".inhalt")).isEmpty();
		assertThat(verstoss(thema + ".ansicht.teil", thema + ".ansicht")).isEmpty();
		assertThat(verstoss("de.x.modul.buchung", thema)).isEmpty();

		assertThat(verstoss(thema, thema + ".ansicht"))
				.hasValueSatisfying(grund -> assertThat(grund).startsWith("Thema greift nach oben"));
		assertThat(verstoss(thema + ".inhalt", thema + ".bearbeitung"))
				.hasValueSatisfying(grund -> assertThat(grund).startsWith("Thema greift nach oben"));
		assertThat(verstoss(thema + ".ansicht", thema + ".bearbeitung"))
				.hasValueSatisfying(grund -> assertThat(grund).startsWith("ansicht greift nach oben"));
		assertThat(verstoss("de.x.modul.buchung", thema + ".ansicht"))
				.hasValueSatisfying(grund -> assertThat(grund).startsWith("anderes Thema"));
		assertThat(verstoss("de.x.modul.buchung.bearbeitung", thema + ".bearbeitung"))
				.hasValueSatisfying(grund -> assertThat(grund).startsWith("anderes Thema"));
	}

	/**
	 * @return der Grund, wenn das Paket {@code von} das Paket {@code nach} nicht nutzen darf
	 */
	static Optional<String> verstoss(String von, String nach) {
		List<String> ziel = Arrays.asList(nach.split("\\."));
		int stelle = -1;
		for (int i = 0; i < ziel.size() && stelle < 0; i++) {
			if (STUFEN.contains(ziel.get(i))) {
				stelle = i;
			}
		}
		if (stelle < 0) {
			return Optional.empty();
		}
		String thema = String.join(".", ziel.subList(0, stelle));
		String stufe = ziel.get(stelle);
		if (!von.equals(thema) && !von.startsWith(thema + ".")) {
			return Optional.of("anderes Thema nutzt %s.%s".formatted(thema, stufe));
		}
		List<String> herkunft = Arrays.asList(von.split("\\."));
		String vonStufe = herkunft.size() > stelle ? herkunft.get(stelle) : "";
		if (!STUFEN.contains(vonStufe)) {
			return Optional.of("Thema greift nach oben auf " + stufe);
		}
		if (STUFEN.indexOf(vonStufe) < STUFEN.indexOf(stufe)) {
			return Optional.of(vonStufe + " greift nach oben auf " + stufe);
		}
		return Optional.empty();
	}

	private static String beschreibung(Dependency abhaengigkeit, String grund) {
		return "%s → %s: %s".formatted(abhaengigkeit.getOriginClass().getName(),
				abhaengigkeit.getTargetClass().getName(), grund);
	}

}
