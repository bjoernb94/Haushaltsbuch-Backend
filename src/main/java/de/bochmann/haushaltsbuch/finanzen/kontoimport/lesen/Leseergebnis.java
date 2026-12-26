package de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.GelesenerAuszug;
import org.jspecify.annotations.Nullable;

/** Was {@link Auszugleser} aus einer Datei macht: einen Auszug oder den Grund, warum nicht. */
sealed interface Leseergebnis {

	Dateiergebnis ergebnis();

	/** {@code null}, wenn kein Leser die Datei kennt. */
	@Nullable Dateiformat format();

	record Gelesen(GelesenerAuszug auszug, Dateiformat format) implements Leseergebnis {

		@Override
		public Dateiergebnis ergebnis() {
			return Dateiergebnis.GELESEN;
		}

	}

	record Ausgelassen(Dateiergebnis ergebnis, @Nullable Dateiformat format) implements Leseergebnis {
	}

}
