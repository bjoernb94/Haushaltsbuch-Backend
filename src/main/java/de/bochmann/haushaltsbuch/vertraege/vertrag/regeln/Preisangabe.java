package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.shared.zeit.Datumswerte;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preis;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preisherkunft;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Eine Zeile der Preisliste, beim Speichern ({@code VertragPreisAnfrage}) wie in der Vorschau
 * ({@code VertragVorschauPreis}); die {@link Vertragsregeln} prüfen beide gleich.
 */
public interface Preisangabe {

	/**
	 * So viele Preise darf ein Vertrag höchstens haben. Reicht auch für automatisch angelegte Stufen über die ganze
	 * erlaubte Zeit ({@code PlausiblesDatum}: 1900–2199, vierteljährlich knapp 1200 Stufen), damit ein gespeicherter
	 * Vertrag beim Zurückschicken nie an {@code Size} scheitert (#159).
	 */
	int HOECHSTENS = 1200;

	/** Datum als String, geprüft mit {@code PlausiblesDatum}. */
	String gueltigAb();

	default LocalDate gueltigAbAlsDatum() {
		return Datumswerte.wert(gueltigAb());
	}

	/** Dezimal-String, geprüft mit {@code Preisbetrag}. */
	String betrag();

	default BigDecimal betragAlsZahl() {
		return Dezimalzahlen.wert(betrag());
	}

	/**
	 * Wie in der Antwort: eine automatisch angelegte Stufe der Preissteigerung. Ob das stimmt, prüft das Backend
	 * beim Speichern (siehe {@code VertragPreisAnfrage#vertragPreis}); die Vorschau übernimmt es ungeprüft.
	 */
	@Nullable Boolean automatisch();

	/** Ohne Datum oder Betrag ist die Zeile unvollständig: Die Vorschau ignoriert sie, beim Speichern ist sie ungültig. */
	default boolean vollstaendig() {
		return gueltigAb() != null && betrag() != null;
	}

	default Preis preis() {
		return new Preis(gueltigAbAlsDatum(), betragAlsZahl(),
				Boolean.TRUE.equals(automatisch()) ? Preisherkunft.AUTOMATISCH : Preisherkunft.EINGETRAGEN);
	}

}
