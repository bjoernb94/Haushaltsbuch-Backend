package de.bochmann.haushaltsbuch.finanzen.buchung.bearbeitung;

import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.Test;

import java.lang.annotation.Annotation;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * „Buchung erfassen“ und „Buchung bearbeiten“ prüfen dieselben Felder gleich. Abweichungen mit Grund: {@code version}
 * nur beim Ändern, {@code kontostandDavor} nur beim Erfassen (BE-6), {@code name} beim Ändern ohne {@code NotNull}
 * (BU-4).
 */
class BuchungAnfragenTests {

	@Test
	void felderWieBeimErfassen() {
		List<String> erfassen = beschreibung(BuchungAnfrage.class, "kontostandDavor");
		List<String> aendern = beschreibung(BuchungAenderung.class, "version");

		assertThat(aendern).containsExactlyElementsOf(erfassen);
	}

	@Test
	void nurAbweichungenMitGrund() throws Exception {
		assertThat(BuchungAenderung.class.getRecordComponents()[0].getName()).isEqualTo("version");
		assertThat(BuchungAnfrage.class.getRecordComponents()).extracting(RecordComponent::getName).last()
				.isEqualTo("kontostandDavor");
		assertThat(BuchungAnfrage.class.getMethod("name").getAnnotation(NotNull.class)).isNotNull();
		assertThat(BuchungAenderung.class.getMethod("name").getAnnotation(NotNull.class)).isNull();
	}

	@Test
	void keineRegelnUeberMehrereFelder() {
		assertThat(BuchungAnfrage.class.getAnnotations()).isEmpty();
		assertThat(BuchungAenderung.class.getAnnotations()).isEmpty();
	}

	/** Je gemeinsames Feld Name, Typ und Annotationen ohne {@code NotNull} an {@code name}. */
	private static List<String> beschreibung(Class<? extends Record> anfrage, String ohne) {
		return Arrays.stream(anfrage.getRecordComponents())
				.filter(feld -> !feld.getName().equals(ohne))
				.map(feld -> feld.getName() + " " + feld.getGenericType().getTypeName() + " "
						+ Arrays.stream(feld.getAccessor().getAnnotations())
								.filter(a -> !(feld.getName().equals("name") && a.annotationType() == NotNull.class))
								.map(Annotation::toString)
								.toList())
				.toList();
	}

}
