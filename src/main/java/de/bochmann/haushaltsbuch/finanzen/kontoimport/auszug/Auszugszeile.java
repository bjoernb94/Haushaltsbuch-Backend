package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine gelesene Buchung eines {@link Kontoauszug}s, als Zeile in {@code kontoauszug_zeile}; nur bis zur Übernahme oder
 * zum Verwerfen. Die Längen sind die der Buchung, damit jede Zeile eine werden kann.
 */
@Embeddable
record Auszugszeile(
		@Column(name = "datum", nullable = false)
		LocalDate datum,
		@Column(name = "betrag", nullable = false, precision = 19, scale = Geld.NACHKOMMASTELLEN)
		BigDecimal betrag,
		@Column(name = "name", length = Buchung.NAME)
		String name,
		@Column(name = "verwendungszweck", length = Buchung.VERWENDUNGSZWECK)
		String verwendungszweck) {

	/** Mit den Nachkommastellen ({@link Geld#normiert}), damit dieselbe Zeile aus Datei und Datenbank gleich ist. */
	Auszugszeile {
		betrag = Geld.normiert(betrag);
	}

	static Auszugszeile aus(GelesenerAuszug.Zeile zeile) {
		return new Auszugszeile(zeile.datum(), zeile.betrag(), zeile.name(), zeile.verwendungszweck());
	}

}
