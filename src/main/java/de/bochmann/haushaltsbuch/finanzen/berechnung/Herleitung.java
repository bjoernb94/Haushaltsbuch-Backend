package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Woraus die {@link Kontoberechnung} einen Anfangsbestand oder Ausgleich berechnet hat, für den Info-Knopf (BU-6) und
 * „Automatisch ergänzt“ in der Vorschau. Welche Felder je Grund gesetzt sind: {@code docs/api/finanzen.md}, Abschnitt
 * „Berechnete Buchungen“; für die SPA wird daraus {@link BerechneteBuchungAntwort}.
 */
public record Herleitung(
		Berechnungsgrund grund,
		@Nullable LocalDate fehltVon,
		@Nullable LocalDate fehltBis,
		@Nullable BigDecimal saldoDavor,
		@Nullable BigDecimal saldoDanach,
		@Nullable String datei) {

	public Herleitung {
		Objects.requireNonNull(grund, "grund");
		saldoDavor = saldoDavor == null ? null : Geld.normiert(saldoDavor);
		saldoDanach = saldoDanach == null ? null : Geld.normiert(saldoDanach);
	}

	/** Anfangsbestand aus einem eingegebenen Kontostand; {@code kontostand} ist {@code null}, solange er offen ist. */
	public static Herleitung ausEingegebenemKontostand(@Nullable BigDecimal kontostand) {
		return new Herleitung(Berechnungsgrund.EINGEGEBENER_KONTOSTAND, null, null, null, kontostand, null);
	}

}
