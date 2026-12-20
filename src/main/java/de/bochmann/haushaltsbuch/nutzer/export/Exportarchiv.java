package de.bochmann.haushaltsbuch.nutzer.export;

import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Das ZIP des Datenexports, vollständig im Speicher: {@code LIESMICH.txt} in der Sprache des Kontos (Vorlagen
 * {@code src/main/resources/export/liesmich_<sprache>.txt}) und die CSV-Dateien. Alle beginnen mit einem BOM, sonst
 * liest Excel Umlaute falsch. Ändert sich das Format so, dass ein Programm es nicht mehr lesen könnte, steigt die
 * Formatversion in den Vorlagen.
 */
final class Exportarchiv {

	private static final String BOM = "\uFEFF";

	private Exportarchiv() {
	}

	static byte[] zip(List<Exportdatei> dateien, Locale sprache) {
		var bytes = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
			eintragen(zip, "LIESMICH.txt", liesmich(dateien, sprache));
			for (Exportdatei datei : dateien) {
				eintragen(zip, datei.name() + ".csv", datei.csv());
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot create the export archive.", e);
		}
		return bytes.toByteArray();
	}

	private static void eintragen(ZipOutputStream zip, String name, String inhalt) throws IOException {
		zip.putNextEntry(new ZipEntry(name));
		zip.write((BOM + inhalt).getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}

	private static String liesmich(List<Exportdatei> dateien, Locale sprache) throws IOException {
		String liste = dateien.stream()
				.map(datei -> "- " + datei.name() + ".csv: " + datei.beschreibung().in(sprache))
				.collect(Collectors.joining("\n"));
		return new ClassPathResource("export/liesmich_" + sprache.getLanguage() + ".txt")
				.getContentAsString(StandardCharsets.UTF_8)
				.replace("{dateien}", liste)
				.replace("\r\n", "\n")
				.replace("\n", "\r\n");
	}

}
