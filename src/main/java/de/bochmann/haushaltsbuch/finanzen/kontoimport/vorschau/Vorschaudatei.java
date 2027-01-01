package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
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
 * @param format wie erkannt; {@code null} bei einer Datei, die kein Leser erkannt hat
 * @param ergebnis nur {@link Dateiergebnis#GELESEN} hat Zeitraum, Salden und Zeilen
 * @param von wie gelesen; bei einer CSV der Tag der ersten Buchung (KS-15)
 * @param zeilen die gelesenen Buchungen in der Reihenfolge des Auszugs; ihre Stelle ist die {@code position}
 */
public record Vorschaudatei(String name, @Nullable Dateiformat format, Dateiergebnis ergebnis, @Nullable LocalDate von,
		@Nullable LocalDate bis, @Nullable BigDecimal anfangssaldo, @Nullable BigDecimal endsaldo, List<Zeile> zeilen) {

	public Vorschaudatei {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(ergebnis, "ergebnis");
		zeilen = List.copyOf(zeilen);
	}

	/**
	 * Eine gelesene Buchung.
	 *
	 * @param name der Name laut Bank
	 */
	record Zeile(LocalDate datum, BigDecimal betrag, @Nullable String name, @Nullable String verwendungszweck,
			Bankangaben bankangaben) {

		Zeile {
			Objects.requireNonNull(datum, "datum");
			Objects.requireNonNull(bankangaben, "bankangaben");
			betrag = Geld.normiert(betrag);
		}

	}

	public static Vorschaudatei gelesen(String name, @Nullable Dateiformat format, GelesenerAuszug auszug) {
		return new Vorschaudatei(name, format, Dateiergebnis.GELESEN, auszug.von(), auszug.bis(),
				auszug.anfangssaldo(), auszug.endsaldo(), auszug.zeilen().stream()
				.map(zeile -> new Zeile(zeile.datum(), zeile.betrag(), zeile.name(), zeile.verwendungszweck(),
						zeile.bankangaben()))
				.toList());
	}

	public static Vorschaudatei ausgelassen(String name, @Nullable Dateiformat format, Dateiergebnis ergebnis) {
		return new Vorschaudatei(name, format, ergebnis, null, null, null, null, List.of());
	}

	/** Ob die Datei selbst einen Saldo nennt; ein eingegebener zählt nicht. */
	boolean mitSaldo() {
		return anfangssaldo != null || endsaldo != null;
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
