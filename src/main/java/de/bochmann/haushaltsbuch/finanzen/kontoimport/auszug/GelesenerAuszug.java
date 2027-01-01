package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Was eine Datei über Konto, Zeitraum, Salden und Buchungen sagt, schon geprüft ({@code finanzen.kontoimport.lesen}).
 * Was in der Datei nicht steht, ist {@code null}. Beträge mit Vorzeichen in {@code waehrung}, sonst in der des Kontos.
 *
 * @param zeilen nach Buchungsdatum aufsteigend, an einem Tag in der Reihenfolge der Bank
 */
public record GelesenerAuszug(@Nullable String iban, @Nullable Waehrung waehrung, @Nullable LocalDate von,
		@Nullable LocalDate bis, @Nullable BigDecimal anfangssaldo, @Nullable BigDecimal endsaldo,
		List<Zeile> zeilen) {

	public GelesenerAuszug {
		zeilen = List.copyOf(zeilen);
		anfangssaldo = anfangssaldo == null ? null : Geld.normiert(anfangssaldo);
		endsaldo = endsaldo == null ? null : Geld.normiert(endsaldo);
	}

	/** Eine gelesene Buchung. */
	public record Zeile(LocalDate datum, BigDecimal betrag, @Nullable String name, @Nullable String verwendungszweck,
			Bankangaben bankangaben) {

		public Zeile {
			Objects.requireNonNull(datum, "datum");
			Objects.requireNonNull(bankangaben, "bankangaben");
			betrag = Geld.normiert(betrag);
		}

	}

}
