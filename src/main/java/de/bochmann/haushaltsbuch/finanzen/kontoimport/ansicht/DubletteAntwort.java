package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dublettenauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Treffer;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Eine gelesene Buchung, die wohl schon im Konto steht. Bedeutung der Felder: {@code docs/api/finanzen.md},
 * Abschnitt „Dubletten einer Datei“.
 */
public record DubletteAntwort(
		int position,
		LocalDate datum,
		BigDecimal betrag,
		@Nullable String nameLautBank,
		@Nullable String verwendungszweck,
		Treffer treffer,
		Dublettenauswahl auswahl,
		DublettenGegenstueckAntwort gegenstueck) {

	static DubletteAntwort aus(Vorschau.Dublette dublette, List<KontoimportDatei> dateien, Waehrung waehrung) {
		return new DubletteAntwort(dublette.position(), dublette.datum(),
				Objects.requireNonNull(KontoimportVorschauAntwort.betrag(dublette.betrag(), waehrung)), dublette.name(),
				dublette.verwendungszweck(), dublette.treffer(), dublette.auswahl(),
				DublettenGegenstueckAntwort.aus(dublette.gegenstueck(), dateien));
	}

}
