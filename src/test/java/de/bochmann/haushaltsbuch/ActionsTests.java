package de.bochmann.haushaltsbuch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Jede GitHub Action unter {@code .github} ist per Commit-SHA eingebunden. Einen Tag wie {@code @v7} kann der
 * Betreiber der Action jederzeit auf anderen Code umbiegen, einen Commit-SHA nicht. Der Kommentar mit der Version
 * dahinter zeigt, welcher Stand das ist; Dependabot hebt SHA und Kommentar zusammen an. Dieselben Regeln prüft
 * im Frontend {@code scripts/actions-pruefen.mjs}.
 *
 * <p>Erlaubt: {@code uses: <owner>/<repo>[/<pfad>]@<40 Hex-Zeichen> # v<Version>}, {@code uses: ./<pfad>}
 * (Workflow oder Action aus diesem Repo) und {@code uses: docker://<image>@sha256:<64 Hex-Zeichen>}.
 */
class ActionsTests {

	private static final Path GITHUB = Path.of(".github");

	private static final Pattern USES = Pattern.compile("^\\s*(?:-\\s+)?uses:\\s*(['\"]?)([^\\s'\"#]+)\\1\\s*(#.*)?$");

	private static final Pattern PER_SHA = Pattern.compile("^[\\w.-]+/[\\w./-]+@[0-9a-f]{40}$");

	private static final Pattern VERSION = Pattern.compile("^#\\s*v?\\d+(\\.\\d+)*\\S*\\s*$");

	private static final Pattern DOCKER = Pattern.compile("^docker://\\S+@sha256:[0-9a-f]{64}$");

	@Test
	void actionsSindPerCommitShaEingebunden() throws IOException {
		List<String> fehler = new ArrayList<>();
		int gefunden = 0;
		for (Path datei : yamlDateien()) {
			List<String> zeilen = Files.readAllLines(datei);
			for (int i = 0; i < zeilen.size(); i++) {
				Matcher treffer = USES.matcher(zeilen.get(i));
				if (!treffer.matches()) {
					continue;
				}
				gefunden++;
				String ziel = treffer.group(2);
				String kommentar = treffer.group(3);
				String ort = datei + ":" + (i + 1);
				if (ziel.startsWith("./") || DOCKER.matcher(ziel).matches()) {
					continue;
				}
				if (!PER_SHA.matcher(ziel).matches()) {
					fehler.add(ort + ": " + ziel + " ist nicht per Commit-SHA eingebunden (@<sha> # v1.2.3).");
				}
				else if (kommentar == null || !VERSION.matcher(kommentar).matches()) {
					fehler.add(ort + ": " + ziel + " fehlt der Versionskommentar (# v1.2.3).");
				}
			}
		}
		assertThat(gefunden).as("uses: unter .github").isPositive();
		assertThat(fehler)
				.as("Actions ohne festen Commit-SHA. Den SHA zu einem Tag liefert: "
						+ "gh api repos/<owner>/<repo>/commits/<tag> --jq .sha")
				.isEmpty();
	}

	private static List<Path> yamlDateien() throws IOException {
		try (Stream<Path> pfade = Files.walk(GITHUB)) {
			return pfade.filter(Files::isRegularFile)
					.filter(pfad -> pfad.getFileName().toString().matches(".*\\.ya?ml"))
					.sorted()
					.toList();
		}
	}

}
