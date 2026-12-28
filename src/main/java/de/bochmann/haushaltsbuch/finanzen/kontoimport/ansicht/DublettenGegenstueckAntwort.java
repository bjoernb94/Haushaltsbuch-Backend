package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Wozu eine gelesene Buchung eine Dublette ist: eine Buchung des Kontos oder eine Buchung einer anderen Datei des
 * Imports. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Dubletten einer Datei“.
 */
public record DublettenGegenstueckAntwort(
		@Nullable UUID buchungId,
		@Nullable Buchungsherkunft herkunft,
		@Nullable UUID dateiId,
		@Nullable String dateiname,
		@Nullable Integer position,
		LocalDate datum,
		@Nullable String name,
		@Nullable String nameLautBank,
		@Nullable String verwendungszweck) {

	static DublettenGegenstueckAntwort aus(Vorschau.Gegenstueck gegenstueck, List<KontoimportDatei> dateien) {
		Integer stelle = gegenstueck.datei();
		KontoimportDatei datei = stelle == null ? null : dateien.get(stelle);
		return new DublettenGegenstueckAntwort(gegenstueck.buchung(), gegenstueck.herkunft(),
				datei == null ? null : datei.getId(), datei == null ? null : datei.getName(), gegenstueck.position(),
				gegenstueck.datum(), gegenstueck.name(), gegenstueck.nameLautBank(), gegenstueck.verwendungszweck());
	}

}
