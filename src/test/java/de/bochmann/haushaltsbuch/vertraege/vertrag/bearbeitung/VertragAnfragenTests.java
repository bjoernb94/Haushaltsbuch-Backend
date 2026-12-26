package de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung;

import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauAnfrage;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauEinmalkosten;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauPreis;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauPreissteigerung;
import de.bochmann.haushaltsbuch.vertraege.vertrag.vorschau.VertragVorschauUnterbrechung;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;

import java.lang.annotation.Annotation;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Die Anfragen der Verträge (Anlegen, Ändern, Vorschau, Wiederaufnahme) haben dieselben Felder und Prüfungen. Die
 * Grenzen stehen je einmal (zusammengesetzte Regeln wie {@code Anteil}, Konstanten in {@code Feldlaengen}); diese Tests
 * schlagen fehl, wenn eine Anfrage trotzdem anders prüft, z.&nbsp;B. eine Regel neben der zusammengesetzten.
 */
class VertragAnfragenTests {

	/**
	 * Die Felder von {@link VertragAenderung} stehen doppelt; sie dürfen nicht auseinanderlaufen. Dazu kommen
	 * {@code version} vorn und {@code unterbrechungIds} hinten (Unterbrechungen gibt es erst nach dem Anlegen).
	 */
	@Test
	void felderWieBeimAnlegenPlusVersion() {
		List<String> aenderung = beschreibung(VertragAenderung.class);

		assertThat(aenderung.getFirst()).startsWith("version java.lang.Long [@jakarta.validation.constraints.NotNull");
		assertThat(aenderung.getLast()).startsWith("unterbrechungIds java.util.List<java.util.UUID> [@jakarta.validation.constraints.NotNull");
		assertThat(aenderung.subList(1, aenderung.size() - 1)).containsExactlyElementsOf(beschreibung(VertragAnfrage.class));
	}

	/**
	 * Die Anfragen haben nur Regeln für einzelne Felder; Regeln über mehrere Felder sind {@code Vertragsregeln}
	 * (ADR 0024), daher keine Constraints an der Klasse.
	 */
	@Test
	void keineRegelnUeberMehrereFelder() {
		for (var anfrage : List.of(VertragAnfrage.class, VertragAenderung.class, VertragPreisAnfrage.class,
				VertragEinmalkostenAnfrage.class, VertragPreissteigerungAnfrage.class, VertragWiederaufnahme.class,
				VertragVorschauAnfrage.class, VertragVorschauPreis.class, VertragVorschauEinmalkosten.class,
				VertragVorschauPreissteigerung.class, VertragVorschauUnterbrechung.class)) {
			assertThat(anfrage.getAnnotations()).as(anfrage.getSimpleName()).isEmpty();
		}
	}

	/**
	 * Die Vorschau prüft ihre Felder wie das Anlegen, nur ohne Pflicht ({@code NotNull}, {@code NotEmpty}) außer bei {@code kuendbar}; sonst zeigte sie Werte, die sich nicht speichern lassen. Für die
	 * Zeilen (Preise, Einmalkosten, Preissteigerung) gilt dasselbe mit eigenen Typen der Vorschau.
	 */
	@Test
	void vorschauPrueftWieBeimAnlegen() throws Exception {
		pruefeWieBeimAnlegen(VertragVorschauAnfrage.class, VertragAnfrage.class);
		pruefeWieBeimAnlegen(VertragVorschauPreis.class, VertragPreisAnfrage.class);
		pruefeWieBeimAnlegen(VertragVorschauEinmalkosten.class, VertragEinmalkostenAnfrage.class);
		pruefeWieBeimAnlegen(VertragVorschauPreissteigerung.class, VertragPreissteigerungAnfrage.class);
	}

	/**
	 * Die Felder der Wiederaufnahme, die es auch beim Anlegen gibt, prüft sie gleich, nur ohne Pflicht: {@code datum}
	 * wie ein Preis ab, {@code betrag} wie der Betrag eines Preises.
	 */
	@Test
	void wiederaufnahmePrueftWieBeimAnlegen() throws Exception {
		for (var feld : List.of("laufzeitende", "verlaengerung", "kuendigungsfristMonate")) {
			assertThat(ohnePflicht(VertragWiederaufnahme.class, feld)).as(feld)
					.containsExactlyElementsOf(ohnePflicht(VertragAnfrage.class, feld));
		}
		assertThat(ohnePflicht(VertragWiederaufnahme.class, "datum"))
				.containsExactlyElementsOf(ohnePflicht(VertragPreisAnfrage.class, "gueltigAb"));
		assertThat(ohnePflicht(VertragWiederaufnahme.class, "betrag"))
				.containsExactlyElementsOf(ohnePflicht(VertragPreisAnfrage.class, "betrag"));
	}

	private static List<Annotation> ohnePflicht(Class<? extends Record> anfrage, String feld) throws Exception {
		return Arrays.stream(anfrage.getMethod(feld).getAnnotations())
				.filter(a -> !PFLICHT.contains(a.annotationType()))
				.toList();
	}

	/** Die Zeilentypen der Vorschau statt der des Anlegens, für den Vergleich der Feldtypen. */
	private static final Map<String, String> ZEILEN = Map.of(
			VertragPreisAnfrage.class.getName(), VertragVorschauPreis.class.getName(),
			VertragEinmalkostenAnfrage.class.getName(), VertragVorschauEinmalkosten.class.getName(),
			VertragPreissteigerungAnfrage.class.getName(), VertragVorschauPreissteigerung.class.getName());

	private static void pruefeWieBeimAnlegen(Class<? extends Record> vorschau, Class<? extends Record> anlegen)
			throws Exception {
		for (var feld : vorschau.getRecordComponents()) {
			if (NUR_VORSCHAU.contains(feld.getName())) {
				continue;
			}
			var original = anlegen.getMethod(feld.getName());
			var erwartet = Arrays.stream(original.getAnnotations())
					.filter(a -> feld.getName().equals("kuendbar") || !PFLICHT.contains(a.annotationType()))
					.toList();
			String typ = original.getGenericReturnType().getTypeName();
			for (var zeile : ZEILEN.entrySet()) {
				typ = typ.replace(zeile.getKey(), zeile.getValue());
			}

			assertThat(feld.getGenericType().getTypeName()).as(feld.getName()).isEqualTo(typ);
			assertThat(feld.getAccessor().getAnnotations()).as(feld.getName()).containsExactlyElementsOf(erwartet);
		}
	}

	/**
	 * Gibt es beim Anlegen nicht: Beim Speichern zählt der gespeicherte Wert, die Vorschau bekommt ihn aus der Antwort
	 * (#162, bei den Unterbrechungen #166). Geprüft wird er wie jedes Datum.
	 */
	private static final Set<String> NUR_VORSCHAU = Set.of("preissteigerungBetrachtetBis", "unterbrechungen");

	@Test
	void nurInDerVorschau() throws Exception {
		assertThat(VertragVorschauAnfrage.class.getMethod("preissteigerungBetrachtetBis").getAnnotations())
				.anyMatch(a -> a.annotationType() == PlausiblesDatum.class);
		assertThat(VertragVorschauUnterbrechung.class.getMethod("von").getAnnotations())
				.anyMatch(a -> a.annotationType() == PlausiblesDatum.class);
		assertThat(VertragAnfrage.class.getRecordComponents()).extracting(RecordComponent::getName)
				.doesNotContainAnyElementsOf(NUR_VORSCHAU);
	}

	private static final Set<Class<?>> PFLICHT = Set.of(NotNull.class, NotEmpty.class);

	/** Je Feld Name, Typ und Annotationen (inkl. ihrer Attribute). */
	private static List<String> beschreibung(Class<? extends Record> record) {
		return Arrays.stream(record.getRecordComponents())
				.map(VertragAnfragenTests::beschreibung)
				.toList();
	}

	/** Die Constraints landen (Target {@code METHOD}) auch am Accessor des Felds. */
	private static String beschreibung(RecordComponent feld) {
		return feld.getName() + " " + feld.getGenericType().getTypeName() + " "
				+ Arrays.toString(feld.getAccessor().getAnnotations());
	}

}
