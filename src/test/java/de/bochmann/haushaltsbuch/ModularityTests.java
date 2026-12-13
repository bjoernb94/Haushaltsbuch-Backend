package de.bochmann.haushaltsbuch;

import com.tngtech.archunit.core.domain.JavaClass;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModule;
import org.springframework.modulith.core.ApplicationModuleDependency;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.DependencyType;
import org.springframework.modulith.docs.Documenter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ModularityTests {

	private static final Path DOKU = Path.of("docs/module");

	private static final Path ARCHITEKTUR = Path.of("docs/architektur.md");

	private static final String ANFANG = "<!-- module:anfang -->";

	private static final String ENDE = "<!-- module:ende -->";

	private final ApplicationModules modules = ApplicationModules.of(HaushaltsbuchBackendApplication.class);

	@Test
	void modulstrukturIstGueltig() {
		modules.verify();
	}

	/**
	 * Schreibt Diagramme (PlantUML) und Beschreibungen (AsciiDoc) der Module nach {@code docs/module} und das
	 * Moduldiagramm (Mermaid) zwischen die Marker in {@code docs/architektur.md}. Die Dateien sind eingecheckt;
	 * ändert sich die Modulstruktur, zeigt der Diff das mit an.
	 */
	@Test
	void schreibtDokumentation() throws IOException {
		new Documenter(modules, Documenter.Options.defaults().withOutputFolder(DOKU.toString()))
				.writeDocumentation();
		try (Stream<Path> dateien = Files.list(DOKU)) {
			for (Path datei : dateien.filter(d -> d.toString().endsWith(".puml")).toList()) {
				Files.write(datei, sortiert(Files.readAllLines(datei)));
			}
		}
		schreibeModuldiagramm();
	}

	/**
	 * Ersetzt in {@code docs/architektur.md} nur den Text zwischen {@link #ANFANG} und {@link #ENDE}; der Rest der
	 * Datei bleibt, wie er ist.
	 */
	private void schreibeModuldiagramm() throws IOException {
		String inhalt = Files.readString(ARCHITEKTUR);
		int anfang = inhalt.indexOf(ANFANG);
		int ende = inhalt.indexOf(ENDE);
		assertThat(anfang).as("Marker %s in %s", ANFANG, ARCHITEKTUR).isNotNegative();
		assertThat(ende).as("Marker %s nach %s in %s", ENDE, ANFANG, ARCHITEKTUR).isGreaterThan(anfang);
		Files.writeString(ARCHITEKTUR, inhalt.substring(0, anfang + ANFANG.length()) + "\n" + moduldiagramm()
				+ inhalt.substring(ende));
	}

	/**
	 * Mermaid-Flowchart der Module: je Paar aus Quelle und Ziel eine Kante, gestrichelt, wenn die Abhängigkeit nur
	 * aus Listenern auf Ereignisse des Ziels besteht. Module ohne Code stehen gestrichelt in einer eigenen Gruppe.
	 * Knoten und Kanten sind nach Namen sortiert, damit der Diff stabil bleibt.
	 */
	private String moduldiagramm() {
		List<ApplicationModule> sortiert = modules.stream()
				.sorted(Comparator.comparing(ModularityTests::name))
				.toList();
		List<ApplicationModule> ohneCode = sortiert.stream().filter(ModularityTests::ohneCode).toList();
		StringBuilder diagramm = new StringBuilder("```mermaid\nflowchart LR\n");
		sortiert.stream()
				.filter(modul -> !ohneCode(modul))
				.forEach(modul -> diagramm.append("    ").append(knoten(modul)).append('\n'));
		if (!ohneCode.isEmpty()) {
			diagramm.append("    subgraph ohneCode[\"Ohne Code\"]\n");
			ohneCode.forEach(modul -> diagramm.append("        ").append(knoten(modul)).append(":::leer\n"));
			diagramm.append("    end\n");
		}
		for (ApplicationModule modul : sortiert) {
			kanten(modul).forEach((ziel, abhaengigkeiten) -> diagramm.append("    ")
					.append(kante(name(modul), ziel, abhaengigkeiten))
					.append('\n'));
		}
		diagramm.append("    classDef leer stroke-dasharray: 5 5\n");
		return diagramm.append("```\n").toString();
	}

	private Map<String, List<ApplicationModuleDependency>> kanten(ApplicationModule modul) {
		return modul.getDirectDependencies(modules).stream()
				.filter(abhaengigkeit -> !abhaengigkeit.getTargetModule().equals(modul))
				.collect(Collectors.groupingBy(abhaengigkeit -> name(abhaengigkeit.getTargetModule()), TreeMap::new,
						Collectors.toList()));
	}

	/**
	 * Ein Listener hängt nicht nur als {@link DependencyType#EVENT_LISTENER} vom Ereignis ab, sondern auch als
	 * {@link DependencyType#DEFAULT} (Parameter, Aufrufe wie {@code ereignis.haushaltId()}). Abhängigkeiten auf einen
	 * Ereignistyp, auf den das Modul hört, zählen deshalb mit zum Listener.
	 */
	private static String kante(String quelle, String ziel, List<ApplicationModuleDependency> abhaengigkeiten) {
		TreeSet<String> ereignisse = abhaengigkeiten.stream()
				.filter(abhaengigkeit -> abhaengigkeit.getDependencyType() == DependencyType.EVENT_LISTENER)
				.map(abhaengigkeit -> abhaengigkeit.getTargetType().getName())
				.collect(Collectors.toCollection(TreeSet::new));
		boolean nurEreignisse = !ereignisse.isEmpty() && abhaengigkeiten.stream()
				.allMatch(abhaengigkeit -> ereignisse.contains(abhaengigkeit.getTargetType().getName()));
		if (!nurEreignisse) {
			return quelle + " --> " + ziel;
		}
		String namen = abhaengigkeiten.stream()
				.filter(abhaengigkeit -> abhaengigkeit.getDependencyType() == DependencyType.EVENT_LISTENER)
				.map(abhaengigkeit -> abhaengigkeit.getTargetType().getSimpleName())
				.collect(Collectors.toCollection(TreeSet::new))
				.stream()
				.collect(Collectors.joining(", "));
		return quelle + " -. \"hört auf " + namen + "\" .-> " + ziel;
	}

	private static String knoten(ApplicationModule modul) {
		return name(modul) + "[\"" + modul.getDisplayName() + "\"]";
	}

	private static String name(ApplicationModule modul) {
		return modul.getIdentifier().toString();
	}

	/**
	 * Ein Modul ohne Code hat außer {@code package-info.java} noch keine Klassen.
	 */
	private static boolean ohneCode(ApplicationModule modul) {
		return modul.getBasePackage().stream()
				.map(JavaClass::getSimpleName)
				.allMatch("package-info"::equals);
	}

	/**
	 * Der Documenter gibt Module und Beziehungen in wechselnder Reihenfolge aus. Damit die eingecheckten
	 * Diagramme nur bei echten Änderungen einen Diff zeigen, werden zusammenhängende {@code Component(...)}-
	 * und {@code Rel(...)}-Zeilen sortiert; an der Darstellung ändert das nichts.
	 */
	private static List<String> sortiert(List<String> zeilen) {
		List<String> ergebnis = new ArrayList<>();
		List<String> block = new ArrayList<>();
		String blockArt = null;
		for (String zeile : zeilen) {
			String art = art(zeile);
			if (blockArt != null && !blockArt.equals(art)) {
				block.sort(null);
				ergebnis.addAll(block);
				block.clear();
			}
			blockArt = art;
			if (art == null) {
				ergebnis.add(zeile);
			}
			else {
				block.add(zeile);
			}
		}
		block.sort(null);
		ergebnis.addAll(block);
		return ergebnis;
	}

	private static String art(String zeile) {
		String ohneEinzug = zeile.strip();
		if (ohneEinzug.startsWith("Rel(")) {
			return "Rel";
		}
		if (ohneEinzug.startsWith("Component(")) {
			return "Component";
		}
		return null;
	}

}
