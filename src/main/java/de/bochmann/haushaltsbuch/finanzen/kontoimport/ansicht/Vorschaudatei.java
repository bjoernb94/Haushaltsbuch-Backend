package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.GelesenerAuszug;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Eine Datei des Imports, soweit die {@link Vorschauberechnung} sie braucht.
 *
 * @param ergebnis nur {@link Dateiergebnis#GELESEN} hat Zeitraum, Salden und Zeilen
 * @param von wie gelesen; bei einer CSV der Tag der ersten Buchung (KS-15)
 * @param zeilen die gelesenen Buchungen
 */
record Vorschaudatei(String name, Dateiergebnis ergebnis, @Nullable LocalDate von, @Nullable LocalDate bis,
		@Nullable BigDecimal anfangssaldo, @Nullable BigDecimal endsaldo, List<Zeile> zeilen) {

	Vorschaudatei {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(ergebnis, "ergebnis");
		zeilen = List.copyOf(zeilen);
	}

	/** Eine gelesene Buchung. */
	record Zeile(LocalDate datum, BigDecimal betrag) {

		Zeile {
			Objects.requireNonNull(datum, "datum");
			betrag = Geld.normiert(betrag);
		}

	}

	static Vorschaudatei gelesen(String name, GelesenerAuszug auszug) {
		return new Vorschaudatei(name, Dateiergebnis.GELESEN, auszug.von(), auszug.bis(), auszug.anfangssaldo(),
				auszug.endsaldo(), auszug.zeilen().stream()
				.map(zeile -> new Zeile(zeile.datum(), zeile.betrag()))
				.toList());
	}

	static Vorschaudatei ausgelassen(String name, Dateiergebnis ergebnis) {
		return new Vorschaudatei(name, ergebnis, null, null, null, null, List.of());
	}

	/**
	 * Die Tage der Datei: wie gelesen, sonst von der ersten bis zur letzten Buchung; ohne beides keine.
	 */
	Optional<Auszugszeitraum> zeitraum() {
		if (!ergebnis.gelesen()) {
			return Optional.empty();
		}
		if (von != null && bis != null) {
			return Optional.of(new Auszugszeitraum(von, bis));
		}
		return zeilen.stream().map(Zeile::datum).min(Comparator.naturalOrder())
				.map(erster -> new Auszugszeitraum(erster, zeilen.stream().map(Zeile::datum)
						.max(Comparator.naturalOrder())
						.orElseThrow()));
	}

}
