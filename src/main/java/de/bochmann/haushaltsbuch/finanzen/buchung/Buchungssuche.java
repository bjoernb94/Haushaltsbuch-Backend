package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

/**
 * Die Suche in den Buchungen eines Kontos (KO-5); eine Buchung ist ein Treffer, wenn eine der Angaben passt. Die SPA
 * übersetzt die Eingabe des Nutzers in diese Formen (ADR 0036); Regeln: {@code docs/api/finanzen.md}, Abschnitt
 * „Buchungen auflisten“.
 * <ul>
 *   <li><b>{@code text}:</b> irgendwo in Name, Name laut Bank oder Verwendungszweck, Groß- und Kleinschreibung egal.</li>
 *   <li><b>{@code betrag}:</b> Anfang des Betrags ohne Vorzeichen, mit Punkt und zwei Nachkommastellen geschrieben;
 *   {@code 42} findet also 42,50 und 420,00, {@code 42.5} nur 42,50 bis 42,59.</li>
 *   <li><b>{@code datum}:</b> Anfang des Datums in der Form {@code JJJJ-MM-TT}, mindestens das Jahr.</li>
 * </ul>
 * Leere Angaben zählen nicht.
 */
record Buchungssuche(@Nullable String text, @Nullable String betrag, @Nullable String datum) {

	/** Ziffern, danach höchstens ein Punkt mit bis zu zwei Nachkommastellen; leer zählt nicht. */
	static final String BETRAG = "^([0-9]+(\\.[0-9]{0,2})?)?$";

	/** Das Jahr, danach Teile von Monat und Tag, z.&nbsp;B. {@code 2026-1} oder {@code 2026-12-}; leer zählt nicht. */
	static final String DATUM = "^([0-9]{4}(-([0-9]{0,2}|[0-9]{2}-[0-9]{0,2}))?)?$";

	/** Damit {@code %} und {@code _} im Suchtext nichts Besonderes sind. */
	static final char ESCAPE = '!';

	Buchungssuche {
		text = leerAlsNull(text);
		betrag = leerAlsNull(betrag);
		datum = leerAlsNull(datum);
	}

	/** Ohne jede Angabe wird nicht gesucht, sondern geblättert. */
	boolean aktiv() {
		return text != null || betrag != null || datum != null;
	}

	/** Für {@code like}: klein geschrieben, irgendwo im Text. */
	String textmuster() {
		if (text == null) {
			return "";
		}
		String geschuetzt = text.toLowerCase(Locale.ROOT)
				.replace(String.valueOf(ESCAPE), "" + ESCAPE + ESCAPE)
				.replace("%", ESCAPE + "%")
				.replace("_", ESCAPE + "_");
		return "%" + geschuetzt + "%";
	}

	String betragsmuster() {
		return betrag == null ? "" : betrag + "%";
	}

	String datumsmuster() {
		return datum == null ? "" : datum + "%";
	}

	/**
	 * Ob ein Anfangsbestand oder Ausgleich passt: Sie haben keinen gespeicherten Text, also nur über Betrag und Datum.
	 * Der Betrag wird geschrieben wie in der Datenbank, mit zwei Nachkommastellen.
	 */
	boolean passt(KontostandAm berechnet) {
		return betrag != null && alsText(berechnet.betrag()).startsWith(betrag)
				|| datum != null && alsText(berechnet.datum()).startsWith(datum);
	}

	private static String alsText(BigDecimal betrag) {
		return Geld.normiert(betrag.abs()).toPlainString();
	}

	private static String alsText(LocalDate datum) {
		return datum.toString();
	}

	private static @Nullable String leerAlsNull(@Nullable String wert) {
		return wert == null || wert.isBlank() ? null : wert.strip();
	}

}
