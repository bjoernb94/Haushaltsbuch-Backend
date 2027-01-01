package de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.GelesenerAuszug;
import de.bochmann.haushaltsbuch.kontoauszug.Betrag;
import de.bochmann.haushaltsbuch.kontoauszug.Buchung;
import de.bochmann.haushaltsbuch.kontoauszug.Datum;
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszug;
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszugleser;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.zeit.PlausiblesDatum;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static de.bochmann.haushaltsbuch.finanzen.buchung.Buchung.NAME;
import static de.bochmann.haushaltsbuch.finanzen.buchung.Buchung.VERWENDUNGSZWECK;

/**
 * Liest eine Datei mit der Bibliothek Kontoauszug-Import und prüft das Ergebnis gegen das Konto, ohne Spring und
 * Datenbank. Nur diese Klasse ruft den Leser der Bibliothek auf (ADR 0043).
 * <p>
 * Die Bibliothek wirft für kaputte Dateien keine Exception. Was sie liefert, ist trotzdem eine fremde Eingabe und wird
 * geprüft, bevor es gespeichert wird: Beträge passen in die Spalten und haben höchstens die Nachkommastellen der
 * Währung, Daten liegen zwischen {@value PlausiblesDatum#VON} und {@value PlausiblesDatum#BIS}, Texte sind nicht
 * länger als in einer Buchung ({@link Bankangaben} eingeschlossen). Sonst gilt die Datei als nicht lesbar. Echte
 * Auszüge bleiben weit darunter: SEPA erlaubt 70 Zeichen für den Namen, 140 für den Verwendungszweck und 35 für
 * Mandat und Referenz.
 * <p>
 * Jede ausgelassene Datei hat eine Meldung für das Log, ohne Inhalte der Datei: meist die der Bibliothek, sonst eine
 * von hier.
 */
final class Auszugleser {

	private static final LocalDate FRUEHESTENS = LocalDate.parse(PlausiblesDatum.VON);

	private static final LocalDate SPAETESTENS = LocalDate.parse(PlausiblesDatum.BIS);

	private Auszugleser() {
	}

	/**
	 * Die Prüfungen in dieser Reihenfolge: Gehört die Datei laut IBAN einem anderen Konto (LE-4), zählt nur das. Ohne
	 * IBAN muss der Leser zur Bank des Kontos gehören, sonst ist das Format unbekannt. Danach die Währung, dann die
	 * Werte.
	 *
	 * @param name wie hochgeladen; er bestimmt nicht das Format
	 */
	static Leseergebnis lesen(String name, byte[] inhalt, Kontobezug konto) {
		de.bochmann.haushaltsbuch.kontoauszug.Leseergebnis ergebnis;
		try {
			ergebnis = Kontoauszugleser.lesen(name, inhalt);
		}
		// Eine präparierte Datei darf den Job nicht beenden; die Bibliothek fängt nur Exceptions. Speicher und
		// Seitenzahl begrenzt sie selbst (Grund ZU_UMFANGREICH).
		catch (StackOverflowError e) {
			return new Leseergebnis.Ausgelassen(Dateiergebnis.ZU_UMFANGREICH, null, "StackOverflowError beim Lesen.");
		}
		return switch (ergebnis) {
			case de.bochmann.haushaltsbuch.kontoauszug.Leseergebnis.NichtGelesen nichtGelesen ->
					new Leseergebnis.Ausgelassen(grund(nichtGelesen.getGrund()), null, nichtGelesen.getMeldung());
			case de.bochmann.haushaltsbuch.kontoauszug.Leseergebnis.Gelesen gelesen ->
					pruefen(gelesen.getKontoauszug(), konto);
		};
	}

	private static Dateiergebnis grund(de.bochmann.haushaltsbuch.kontoauszug.Grund grund) {
		return switch (grund) {
			case NICHT_LESBAR -> Dateiergebnis.NICHT_LESBAR;
			case PASSWORT -> Dateiergebnis.PASSWORT;
			case UNBEKANNTES_FORMAT -> Dateiergebnis.UNBEKANNTES_FORMAT;
			case ZU_UMFANGREICH -> Dateiergebnis.ZU_UMFANGREICH;
		};
	}

	private static Leseergebnis pruefen(Kontoauszug kontoauszug, Kontobezug konto) {
		Dateiformat format = Dateiformat.valueOf(kontoauszug.getFormat().name());
		String iban = kontoauszug.getIban();
		if (iban != null && !iban.equals(konto.iban())) {
			return new Leseergebnis.Ausgelassen(Dateiergebnis.ANDERES_KONTO, format,
					"Die IBAN der Datei ist nicht die des Kontos.");
		}
		if (iban == null && !kontoauszug.getBank().name().equals(konto.bank().schluessel())) {
			return new Leseergebnis.Ausgelassen(Dateiergebnis.UNBEKANNTES_FORMAT, format,
					"Die Datei ohne IBAN ist von der Bank %s, das Konto bei %s.".formatted(kontoauszug.getBank().name(),
							konto.bank().schluessel()));
		}
		Waehrung waehrung = null;
		if (kontoauszug.getWaehrung() != null) {
			waehrung = Arrays.stream(Waehrung.values())
					.filter(bekannt -> bekannt.name().equals(kontoauszug.getWaehrung()))
					.findFirst()
					.orElse(null);
			if (waehrung != konto.waehrung()) {
				return new Leseergebnis.Ausgelassen(Dateiergebnis.ANDERE_WAEHRUNG, format,
						"Die Datei ist in %s, das Konto in %s.".formatted(kontoauszug.getWaehrung(), konto.waehrung()));
			}
		}
		try {
			return new Leseergebnis.Gelesen(auszug(kontoauszug, waehrung, konto.waehrung()), format);
		}
		catch (UnplausibelException e) {
			return new Leseergebnis.Ausgelassen(Dateiergebnis.NICHT_LESBAR, format, e.getMessage());
		}
	}

	private static GelesenerAuszug auszug(Kontoauszug kontoauszug, @Nullable Waehrung waehrung,
			Waehrung kontowaehrung) {
		int stellen = kontowaehrung.nachkommastellen();
		List<GelesenerAuszug.Zeile> zeilen = new ArrayList<>();
		for (Buchung buchung : kontoauszug.getBuchungen()) {
			zeilen.add(new GelesenerAuszug.Zeile(datum(buchung.getBuchungsdatum()),
					betrag(buchung.getBetrag(), stellen), text(buchung.getName(), NAME),
					text(buchung.getVerwendungszweck(), VERWENDUNGSZWECK), bankangaben(buchung)));
		}
		var zeitraum = kontoauszug.getZeitraum();
		return new GelesenerAuszug(kontoauszug.getIban(), waehrung,
				zeitraum == null ? null : datum(zeitraum.getVon()), zeitraum == null ? null : datum(zeitraum.getBis()),
				betragOderNull(kontoauszug.getAnfangssaldo(), stellen),
				betragOderNull(kontoauszug.getEndsaldo(), stellen), zeilen);
	}

	private static LocalDate datum(Datum datum) {
		LocalDate tag = LocalDate.of(datum.getJahr(), datum.getMonat(), datum.getTag());
		if (tag.isBefore(FRUEHESTENS) || tag.isAfter(SPAETESTENS)) {
			throw new UnplausibelException("Ein Datum liegt nicht zwischen %s und %s.".formatted(PlausiblesDatum.VON,
					PlausiblesDatum.BIS));
		}
		return tag;
	}

	private static @Nullable BigDecimal betragOderNull(@Nullable Betrag betrag, int stellen) {
		return betrag == null ? null : betrag(betrag, stellen);
	}

	/** Höchstens die Stellen der Währung (überzählige Nullen zählen nicht) und {@link Geld#VORKOMMASTELLEN}. */
	private static BigDecimal betrag(Betrag betrag, int stellen) {
		BigDecimal wert = BigDecimal.valueOf(betrag.getKleinsteEinheit(), betrag.getNachkommastellen());
		BigDecimal ohneNullen = wert.stripTrailingZeros();
		if (ohneNullen.scale() > stellen) {
			throw new UnplausibelException("Ein Betrag hat mehr als %d Nachkommastellen.".formatted(stellen));
		}
		if (ohneNullen.precision() - ohneNullen.scale() > Geld.VORKOMMASTELLEN) {
			throw new UnplausibelException(
					"Ein Betrag hat mehr als %d Vorkommastellen.".formatted(Geld.VORKOMMASTELLEN));
		}
		return ohneNullen.setScale(Geld.NACHKOMMASTELLEN);
	}

	private static Bankangaben bankangaben(Buchung buchung) {
		return new Bankangaben(text(buchung.getBuchungstext(), Bankangaben.BUCHUNGSTEXT),
				text(buchung.getMandat(), Bankangaben.MANDAT), text(buchung.getReferenz(), Bankangaben.REFERENZ),
				text(buchung.getGegenIban(), Bankangaben.GEGEN_IBAN));
	}

	private static @Nullable String text(@Nullable String text, int laenge) {
		if (text != null && text.length() > laenge) {
			throw new UnplausibelException("Ein Text einer Buchung ist länger als %d Zeichen.".formatted(laenge));
		}
		return text;
	}

	/** Ein Wert passt nicht in eine Buchung; nur innerhalb dieser Klasse. Die Meldung nennt keine Werte der Datei. */
	private static final class UnplausibelException extends RuntimeException {

		UnplausibelException(String meldung) {
			super(meldung, null, false, false);
		}

	}

}
