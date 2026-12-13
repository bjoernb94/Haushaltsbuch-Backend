package de.bochmann.haushaltsbuch;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Die Doku passt zum Code: Links, Anker, genannte Klassen, Tests und Pfade gibt es, und der Index der ADRs stimmt mit
 * den ADRs überein. Ohne Spring und Container. Jede Prüfung hat einen Selbsttest mit Beispieltexten, damit sie auch
 * dann richtig bleibt, wenn die Doku gerade keinen Fehler hat.
 */
class DokuTests {

	private static final String JAVA_MAIN = "src/main/java/de/bochmann/haushaltsbuch";

	private static final String JAVA_TEST = "src/test/java/de/bochmann/haushaltsbuch";

	private static final String DATENMODELL = "docs/datenmodell.md";

	private static final String ENTSCHEIDUNGEN = "docs/entscheidungen";

	private static final String ENTSCHEIDUNGEN_INDEX = ENTSCHEIDUNGEN + "/README.md";

	private static final Pattern LINK = Pattern.compile("]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)");

	/** Links mit Schema ({@code https:}, {@code mailto:} …) zeigen nicht ins Repo. */
	private static final Pattern EXTERN = Pattern.compile("[a-zA-Z][a-zA-Z0-9+.-]*:");

	private static final Pattern INLINE_CODE = Pattern.compile("`([^`]+)`");

	private static final Pattern UEBERSCHRIFT = Pattern.compile("#{1,6}\\s+(.*?)\\s*#*\\s*");

	private static final Pattern HTML_ANKER = Pattern.compile("<a\\s+id=\"([^\"]+)\"");

	/** {@code modul.paket.Klasse.member}, auch mit {@code #member} oder {@code (…)} am Ende. */
	private static final Pattern QUALIFIZIERT = Pattern.compile("([a-z]\\w*(?:\\.\\w+)+)(?:#(\\w+)|\\([^)]*\\))?");

	/** Dateinamen wie {@code vertraege.md} sind keine qualifizierten Namen. */
	private static final Pattern DATEIENDUNG = Pattern.compile(".*\\.(md|java|json|ya?ml|sql|sh|py|properties|txt|html|xml)");

	private static final Pattern TESTKLASSE = Pattern.compile("([A-Z]\\w*Tests)(?:#(\\w+))?");

	private static final Pattern PFAD = Pattern.compile("(?:src|scripts|docs|\\.github|docker|betrieb|\\.run)/\\S*");

	private static final Pattern PLATZHALTER = Pattern.compile("[<*…{]");

	private static final Pattern ENTSCHEIDUNG = Pattern.compile("(\\d{4})-[^/]+\\.md");

	private static final Pattern INDEXZEILE = Pattern.compile("\\|\\s*\\[(\\d{4})]\\((\\d{4}-[^)]+\\.md)\\)\\s*\\|.*");

	private static final Pattern LINK_AUF_ENTSCHEIDUNG = Pattern.compile("]\\((\\d{4}-[^)#\\s]+\\.md)\\)");

	private static final Ablage REPO = Ablage.repo();

	@Test
	void linksZeigenAufVorhandeneDateien() {
		assertThat(toteLinks(REPO)).isEmpty();
	}

	@Test
	void ankerGibtEs() {
		assertThat(fehlendeAnker(REPO)).isEmpty();
	}

	@Test
	void genannteKlassenGibtEs() {
		assertThat(fehlendeNamen(REPO)).isEmpty();
	}

	@Test
	void entscheidungenSindVollstaendigVerlinkt() {
		assertThat(unvollstaendigeEntscheidungen(REPO)).isEmpty();
	}

	@Test
	void linkpruefungFindetToteLinks() {
		Ablage ablage = Ablage.aus(Map.of(
				"README.md", """
						[Betrieb](docs/betrieb.md), [Ordner](docs/), [Web](https://example.org), [Mail](mailto:a@b.de)
						`[im Code](fehlt.md)`
						```
						[im Codeblock](fehlt.md)
						```
						[tot](docs/fehlt.md) und [außerhalb](../anderes-repo/README.md)
						""",
				"docs/betrieb.md", "[zurück](../README.md#start)"));

		assertThat(toteLinks(ablage)).containsExactly(
				"README.md:6: Link `docs/fehlt.md` zeigt auf keine Datei",
				"README.md:6: Link `../anderes-repo/README.md` zeigt auf keine Datei");
	}

	@Test
	void ankerpruefungFindetFehlendeAnker() {
		Ablage ablage = Ablage.aus(Map.of(
				"docs/api.md", """
						# API für die SPA
						## Skripte für den Ablauf
						## Scope `kc-admin-api` nachtragen
						## **Fett** und _kursiv_ mit DOCKER_HOST
						## Doppelt
						## Doppelt
						<a id="eigener-anker"></a>Text
						```
						## Im Codeblock
						```
						[a](#skripte-für-den-ablauf) [b](#scope-kc-admin-api-nachtragen) [c](#doppelt-1)
						[d](#fett-und-kursiv-mit-docker_host) [e](betrieb.md#sitzung) [f](#eigener-anker)
						[g](#skripte-f%C3%BCr-den-ablauf)
						[h](#im-codeblock) [i](betrieb.md#fehlt) [j](#doppelt-2)
						""",
				"docs/betrieb.md", "## Sitzung\n"));

		assertThat(fehlendeAnker(ablage)).containsExactly(
				"docs/api.md:14: Anker `#im-codeblock` fehlt in docs/api.md",
				"docs/api.md:14: Anker `#fehlt` fehlt in docs/betrieb.md",
				"docs/api.md:14: Anker `#doppelt-2` fehlt in docs/api.md");
	}

	@Test
	void namenspruefungFindetFehlendeKlassenTestsUndPfade() {
		Ablage ablage = Ablage.aus(Map.of(
				JAVA_MAIN + "/haushalt/Haushalt.java", "class Haushalt { Waehrung waehrung() {} }",
				JAVA_MAIN + "/shared/geld/Preisbetrag.java", "record Preisbetrag() {}",
				JAVA_TEST + "/haushalt/HaushaltTests.java", "class HaushaltTests { @Test void legtAn() {} }",
				"scripts/pruefen.sh", "",
				DATENMODELL, """
						```mermaid
						erDiagram
						    vertrag {
						        varchar(40) waehrung "NULL"
						    }
						```
						""",
				"docs/entwicklung.md", """
						`shared.geld` `shared.geld.Preisbetrag` `haushalt.Haushalt.waehrung()` `haushalt.Haushalt#waehrung`
						`vertrag.waehrung` `HaushaltTests` `HaushaltTests#legtAn` `scripts/pruefen.sh --help` `scripts/`
						`docs/api/<modul>.md` `vertraege.md` `nutzer.Nutzer` `Optional.empty` `spring.jpa.open-in-view`
						`shared.security.NutzerAbfrage` `vertrag.regeln` `haushalt.Haushalt.name` `haushalt.Haushalt.Stand`
						`FehltTests` `HaushaltTests#loescht` `scripts/fehlt.sh` `docs/fehlt/`
						```
						`shared.fehlt.Klasse`
						```
						"""));

		assertThat(fehlendeNamen(ablage)).containsExactly(
				"docs/entwicklung.md:4: `shared.security.NutzerAbfrage` ist weder Paket noch Klasse noch Spalte",
				"docs/entwicklung.md:4: `vertrag.regeln` ist weder Paket noch Klasse noch Spalte",
				"docs/entwicklung.md:4: `haushalt.Haushalt.name` ist weder Paket noch Klasse noch Spalte",
				"docs/entwicklung.md:4: `haushalt.Haushalt.Stand` ist weder Paket noch Klasse noch Spalte",
				"docs/entwicklung.md:5: Test `FehltTests` gibt es nicht",
				"docs/entwicklung.md:5: Test `HaushaltTests#loescht` gibt es nicht",
				"docs/entwicklung.md:5: Pfad `scripts/fehlt.sh` gibt es nicht",
				"docs/entwicklung.md:5: Pfad `docs/fehlt/` gibt es nicht");
	}

	@Test
	void entscheidungspruefungFindetLueckenImIndex() {
		Map<String, String> dateien = new HashMap<>();
		dateien.put(ENTSCHEIDUNGEN_INDEX, """
				| Nr. | Entscheidung | Status |
				|-----|--------------|--------|
				| [0001](0001-alt.md) | Alt | angenommen, Teil ersetzt durch [0003](0003-neu.md) |
				| [0002](0002-ohne-hinweis.md) | Ohne Hinweis | ersetzt durch [0003](0003-neu.md) |
				| [0003](0003-neu.md) | Neu | angenommen |
				| [0003](0003-neu.md) | Neu doppelt | angenommen |
				| [0005](0004-falsche-nummer.md) | Falsche Nummer | angenommen |
				""");
		dateien.put(ENTSCHEIDUNGEN + "/0001-alt.md", """
				# 0001 Alt

				**Status:** angenommen, 2026-10-29;
				Teil ersetzt durch [0003](0003-neu.md)

				## Kontext
				""");
		dateien.put(ENTSCHEIDUNGEN + "/0002-ohne-hinweis.md", """
				# 0002 Ohne Hinweis

				**Status:** angenommen, 2026-10-29

				Erst danach: [0003](0003-neu.md)
				""");
		dateien.put(ENTSCHEIDUNGEN + "/0003-neu.md", "# 0003 Neu\n\n**Status:** angenommen\n");
		dateien.put(ENTSCHEIDUNGEN + "/0004-falsche-nummer.md", "# 0004 Falsche Nummer\n\n**Status:** angenommen\n");
		dateien.put(ENTSCHEIDUNGEN + "/0006-ohne-index.md", "# 6 Ohne Index\n\n**Status:** angenommen\n");

		assertThat(unvollstaendigeEntscheidungen(Ablage.aus(dateien))).containsExactly(
				"docs/entscheidungen/README.md:4: Status nennt 0003-neu.md, die Statuszeile von 0002-ohne-hinweis.md nicht",
				"docs/entscheidungen/README.md:7: Nummer 0005 passt nicht zu 0004-falsche-nummer.md",
				"docs/entscheidungen/0003-neu.md: steht 2-mal im Index statt einmal",
				"docs/entscheidungen/0006-ohne-index.md: steht 0-mal im Index statt einmal",
				"docs/entscheidungen/0006-ohne-index.md:1: beginnt nicht mit `# 0006 `");
	}

	// ---- Links und Anker ----

	private record Zeile(String datei, int nummer, String text) {

		String ort() {
			return datei + ":" + nummer;
		}

	}

	private record Link(Zeile zeile, String roh, String ziel, @Nullable String anker) {}

	static List<String> toteLinks(Ablage ablage) {
		List<String> verstoesse = new ArrayList<>();
		for (Link link : links(ablage)) {
			if (link.ziel().startsWith("..") || !(ablage.istDatei(link.ziel()) || ablage.istVerzeichnis(link.ziel()))) {
				verstoesse.add("%s: Link `%s` zeigt auf keine Datei".formatted(link.zeile().ort(), link.roh()));
			}
		}
		return verstoesse;
	}

	static List<String> fehlendeAnker(Ablage ablage) {
		List<String> verstoesse = new ArrayList<>();
		Map<String, Set<String>> ankerJeDatei = new HashMap<>();
		for (Link link : links(ablage)) {
			if (link.anker() == null || !link.ziel().endsWith(".md") || !ablage.istDatei(link.ziel())) {
				continue;
			}
			if (!ankerJeDatei.computeIfAbsent(link.ziel(), datei -> anker(ablage, datei)).contains(link.anker())) {
				verstoesse.add("%s: Anker `#%s` fehlt in %s".formatted(link.zeile().ort(), link.anker(), link.ziel()));
			}
		}
		return verstoesse;
	}

	private static List<Link> links(Ablage ablage) {
		List<Link> links = new ArrayList<>();
		for (String datei : dokumente(ablage)) {
			for (Zeile zeile : zeilenOhneCodeblock(ablage, datei)) {
				Matcher link = LINK.matcher(INLINE_CODE.matcher(zeile.text()).replaceAll(""));
				while (link.find()) {
					String roh = link.group(1);
					if (EXTERN.matcher(roh).lookingAt()) {
						continue;
					}
					int raute = roh.indexOf('#');
					String pfad = dekodieren(raute < 0 ? roh : roh.substring(0, raute));
					String anker = raute < 0 ? null : dekodieren(roh.substring(raute + 1));
					links.add(new Link(zeile, roh, pfad.isEmpty() ? datei : relativZu(datei, pfad), anker));
				}
			}
		}
		return links;
	}

	private static String relativZu(String datei, String pfad) {
		Path ordner = Path.of(datei).getParent();
		return (ordner == null ? Path.of(pfad) : ordner.resolve(pfad)).normalize().toString();
	}

	private static String dekodieren(String text) {
		return URLDecoder.decode(text.replace("+", "%2B"), StandardCharsets.UTF_8);
	}

	/** Anker einer Datei: Überschriften nach GitHub-Art und {@code <a id="…">}. */
	private static Set<String> anker(Ablage ablage, String datei) {
		Set<String> anker = new HashSet<>();
		Map<String, Integer> gezaehlt = new HashMap<>();
		for (Zeile zeile : zeilenOhneCodeblock(ablage, datei)) {
			HTML_ANKER.matcher(zeile.text()).results().forEach(treffer -> anker.add(treffer.group(1)));
			Matcher ueberschrift = UEBERSCHRIFT.matcher(zeile.text());
			if (ueberschrift.matches()) {
				String slug = slug(ueberschrift.group(1));
				int anzahl = gezaehlt.merge(slug, 1, Integer::sum);
				anker.add(anzahl == 1 ? slug : slug + "-" + (anzahl - 1));
			}
		}
		return anker;
	}

	/**
	 * Wie GitHub: Text der Überschrift (ohne Links, HTML und Hervorhebung) klein, alles außer Buchstaben, Ziffern,
	 * {@code _}, {@code -} und Leerzeichen entfernt, Leerzeichen durch {@code -} ersetzt. {@code _} in Wörtern
	 * ({@code DOCKER_HOST}) bleibt, wie bei GitHub.
	 */
	static String slug(String ueberschrift) {
		return ueberschrift
				.replaceAll("\\[([^]]*)]\\([^)]*\\)", "$1")
				.replaceAll("<[^>]+>", "")
				.replaceAll("(?<![\\p{L}\\p{N}])_+|_+(?![\\p{L}\\p{N}])", "")
				.toLowerCase(Locale.ROOT)
				.replaceAll("[^\\p{L}\\p{N}\\p{M}_ -]", "")
				.replace(' ', '-');
	}

	// ---- Genannte Klassen, Tests und Pfade ----

	static List<String> fehlendeNamen(Ablage ablage) {
		Set<String> module = unterverzeichnisse(ablage, JAVA_MAIN);
		Set<String> spalten = spalten(ablage);
		Set<String> tabellen = new HashSet<>();
		spalten.forEach(spalte -> tabellen.add(spalte.substring(0, spalte.indexOf('.'))));
		List<String> testdateien = ablage.dateienUnter("src/test/java");

		List<String> verstoesse = new ArrayList<>();
		for (String datei : dokumente(ablage)) {
			for (Zeile zeile : zeilenOhneCodeblock(ablage, datei)) {
				Matcher code = INLINE_CODE.matcher(zeile.text());
				while (code.find()) {
					String inhalt = code.group(1).strip();
					String fehler = pruefeName(ablage, inhalt, module, tabellen, spalten, testdateien);
					if (fehler != null) {
						verstoesse.add(zeile.ort() + ": " + fehler);
					}
				}
			}
		}
		return verstoesse;
	}

	private static @Nullable String pruefeName(Ablage ablage, String inhalt, Set<String> module, Set<String> tabellen,
			Set<String> spalten, List<String> testdateien) {
		Matcher qualifiziert = QUALIFIZIERT.matcher(inhalt);
		if (qualifiziert.matches() && !DATEIENDUNG.matcher(qualifiziert.group(1)).matches()) {
			String name = qualifiziert.group(1);
			String erstesSegment = name.substring(0, name.indexOf('.'));
			if ((module.contains(erstesSegment) || tabellen.contains(erstesSegment))
					&& !gibtEs(ablage, name, qualifiziert.group(2), spalten)) {
				return "`%s` ist weder Paket noch Klasse noch Spalte".formatted(inhalt);
			}
			return null;
		}

		Matcher test = TESTKLASSE.matcher(inhalt);
		if (test.matches()) {
			String datei = testdateien.stream().filter(pfad -> pfad.endsWith("/" + test.group(1) + ".java")).findFirst()
					.orElse(null);
			boolean methodeFehlt = datei != null && test.group(2) != null && !Pattern
					.compile("void\\s+" + Pattern.quote(test.group(2)) + "\\s*\\(").matcher(ablage.lesen(datei)).find();
			return datei == null || methodeFehlt ? "Test `%s` gibt es nicht".formatted(inhalt) : null;
		}

		String pfad = inhalt.split("\\s+")[0];
		if (PFAD.matcher(pfad).matches() && !PLATZHALTER.matcher(pfad).find()) {
			String ohneSchraegstrich = pfad.endsWith("/") ? pfad.substring(0, pfad.length() - 1) : pfad;
			if (!ablage.istDatei(ohneSchraegstrich) && !ablage.istVerzeichnis(ohneSchraegstrich)) {
				return "Pfad `%s` gibt es nicht".formatted(pfad);
			}
		}
		return null;
	}

	/**
	 * Ein Name ab dem Modul ist ein Paket, eine Klasse (dahinter Member, die in der Datei vorkommen) oder
	 * {@code tabelle.spalte} aus dem Datenmodell.
	 */
	private static boolean gibtEs(Ablage ablage, String name, @Nullable String member, Set<String> spalten) {
		List<String> segmente = new ArrayList<>(List.of(name.split("\\.")));
		if (member != null) {
			segmente.add(member);
		}
		for (String wurzel : List.of(JAVA_MAIN, JAVA_TEST)) {
			String pfad = wurzel;
			int i = 0;
			while (i < segmente.size() && Character.isLowerCase(segmente.get(i).charAt(0))
					&& ablage.istVerzeichnis(pfad + "/" + segmente.get(i))) {
				pfad += "/" + segmente.get(i++);
			}
			if (i == segmente.size()) {
				return true;
			}
			String klasse = pfad + "/" + segmente.get(i) + ".java";
			if (i > 0 && ablage.istDatei(klasse)) {
				String text = ablage.lesen(klasse);
				return segmente.subList(i + 1, segmente.size()).stream()
						.allMatch(rest -> Pattern.compile("\\b" + Pattern.quote(rest) + "\\b").matcher(text).find());
			}
		}
		return member == null && spalten.contains(name);
	}

	/** {@code tabelle.spalte} aus dem Mermaid-Diagramm in {@code docs/datenmodell.md}. */
	private static Set<String> spalten(Ablage ablage) {
		Set<String> spalten = new HashSet<>();
		if (!ablage.istDatei(DATENMODELL)) {
			return spalten;
		}
		String tabelle = null;
		for (String zeile : ablage.lesen(DATENMODELL).lines().toList()) {
			Matcher kopf = Pattern.compile(" {4}(\\w+) \\{").matcher(zeile);
			Matcher spalte = Pattern.compile(" {8}\\S+ (\\w+).*").matcher(zeile);
			if (kopf.matches()) {
				tabelle = kopf.group(1);
			}
			else if (spalte.matches() && tabelle != null) {
				spalten.add(tabelle + "." + spalte.group(1));
			}
		}
		return spalten;
	}

	private static Set<String> unterverzeichnisse(Ablage ablage, String verzeichnis) {
		Set<String> namen = new HashSet<>();
		for (String datei : ablage.dateienUnter(verzeichnis)) {
			String rest = datei.substring(verzeichnis.length() + 1);
			if (rest.contains("/")) {
				namen.add(rest.substring(0, rest.indexOf('/')));
			}
		}
		return namen;
	}

	// ---- Entscheidungen ----

	static List<String> unvollstaendigeEntscheidungen(Ablage ablage) {
		List<String> verstoesse = new ArrayList<>();
		Map<String, Integer> imIndex = new TreeMap<>();
		Map<String, String> statusJeDatei = new LinkedHashMap<>();
		for (String datei : ablage.dateienUnter(ENTSCHEIDUNGEN)) {
			String name = datei.substring(ENTSCHEIDUNGEN.length() + 1);
			if (ENTSCHEIDUNG.matcher(name).matches()) {
				imIndex.put(name, 0);
				statusJeDatei.put(name, status(ablage.lesen(datei)));
			}
		}

		for (Zeile zeile : zeilenOhneCodeblock(ablage, ENTSCHEIDUNGEN_INDEX)) {
			Matcher eintrag = INDEXZEILE.matcher(zeile.text().strip());
			if (!eintrag.matches()) {
				continue;
			}
			String datei = eintrag.group(2);
			imIndex.merge(datei, 1, Integer::sum);
			if (!datei.startsWith(eintrag.group(1) + "-")) {
				verstoesse.add("%s: Nummer %s passt nicht zu %s".formatted(zeile.ort(), eintrag.group(1), datei));
			}
			String[] spalten = zeile.text().split("\\|");
			String eigenerStatus = statusJeDatei.getOrDefault(datei, "");
			LINK_AUF_ENTSCHEIDUNG.matcher(spalten[spalten.length - 1]).results()
					.map(treffer -> treffer.group(1))
					.filter(andere -> !eigenerStatus.contains("](" + andere + ")"))
					.forEach(andere -> verstoesse.add("%s: Status nennt %s, die Statuszeile von %s nicht"
							.formatted(zeile.ort(), andere, datei)));
		}

		imIndex.forEach((datei, anzahl) -> {
			String pfad = ENTSCHEIDUNGEN + "/" + datei;
			if (anzahl != 1) {
				verstoesse.add("%s: steht %d-mal im Index statt einmal".formatted(pfad, anzahl));
			}
			Matcher nummer = ENTSCHEIDUNG.matcher(datei);
			if (ablage.istDatei(pfad) && nummer.matches()
					&& !ablage.lesen(pfad).startsWith("# " + nummer.group(1) + " ")) {
				verstoesse.add("%s:1: beginnt nicht mit `# %s `".formatted(pfad, nummer.group(1)));
			}
		});
		return verstoesse;
	}

	/** Absatz ab {@code **Status:**} bis zur nächsten Leerzeile. */
	private static String status(String entscheidung) {
		StringBuilder status = new StringBuilder();
		boolean imStatus = false;
		for (String zeile : entscheidung.lines().toList()) {
			if (zeile.startsWith("**Status:**")) {
				imStatus = true;
			}
			else if (zeile.isBlank()) {
				imStatus = false;
			}
			if (imStatus) {
				status.append(zeile).append('\n');
			}
		}
		return status.toString();
	}

	// ---- Dateien ----

	private static List<String> dokumente(Ablage ablage) {
		List<String> dokumente = new ArrayList<>();
		Stream.of("README.md", "CLAUDE.md").filter(ablage::istDatei).forEach(dokumente::add);
		Stream.of("docs", ".github").flatMap(ordner -> ablage.dateienUnter(ordner).stream())
				.filter(datei -> datei.endsWith(".md"))
				.sorted()
				.forEach(dokumente::add);
		return dokumente;
	}

	/** Zeilen außerhalb von Codeblöcken ({@code ```}), mit ihrer Nummer in der Datei. */
	private static List<Zeile> zeilenOhneCodeblock(Ablage ablage, String datei) {
		List<Zeile> zeilen = new ArrayList<>();
		boolean imCodeblock = false;
		int nummer = 0;
		for (String text : ablage.lesen(datei).lines().toList()) {
			nummer++;
			if (text.strip().startsWith("```") || text.strip().startsWith("~~~")) {
				imCodeblock = !imCodeblock;
			}
			else if (!imCodeblock) {
				zeilen.add(new Zeile(datei, nummer, text));
			}
		}
		return zeilen;
	}

	/** Dateien des Repos, im Selbsttest aus Texten. Pfade relativ zum Repo, mit {@code /}. */
	interface Ablage {

		boolean istDatei(String pfad);

		boolean istVerzeichnis(String pfad);

		String lesen(String pfad);

		/** Alle Dateien unter dem Verzeichnis, rekursiv; leer, wenn es das Verzeichnis nicht gibt. */
		List<String> dateienUnter(String verzeichnis);

		static Ablage repo() {
			return new Ablage() {

				@Override
				public boolean istDatei(String pfad) {
					return Files.isRegularFile(Path.of(pfad));
				}

				@Override
				public boolean istVerzeichnis(String pfad) {
					return Files.isDirectory(Path.of(pfad));
				}

				@Override
				public String lesen(String pfad) {
					try {
						return Files.readString(Path.of(pfad));
					}
					catch (IOException e) {
						throw new UncheckedIOException(e);
					}
				}

				@Override
				public List<String> dateienUnter(String verzeichnis) {
					if (!istVerzeichnis(verzeichnis)) {
						return List.of();
					}
					try (Stream<Path> dateien = Files.walk(Path.of(verzeichnis))) {
						return dateien.filter(Files::isRegularFile).map(Path::toString).sorted().toList();
					}
					catch (IOException e) {
						throw new UncheckedIOException(e);
					}
				}

			};
		}

		static Ablage aus(Map<String, String> dateien) {
			return new Ablage() {

				@Override
				public boolean istDatei(String pfad) {
					return dateien.containsKey(pfad);
				}

				@Override
				public boolean istVerzeichnis(String pfad) {
					return pfad.isEmpty() || dateien.keySet().stream().anyMatch(datei -> datei.startsWith(pfad + "/"));
				}

				@Override
				public String lesen(String pfad) {
					return dateien.get(pfad);
				}

				@Override
				public List<String> dateienUnter(String verzeichnis) {
					return dateien.keySet().stream().filter(datei -> datei.startsWith(verzeichnis + "/")).sorted().toList();
				}

			};
		}

	}

}
