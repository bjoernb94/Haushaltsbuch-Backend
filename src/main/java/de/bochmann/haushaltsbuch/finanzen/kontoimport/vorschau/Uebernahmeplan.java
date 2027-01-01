package de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Auszugszeitraum;
import de.bochmann.haushaltsbuch.finanzen.buchung.Auszugsbuchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bankangaben;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Was die Übernahme speichert, aus derselben Rechnung wie die Vorschau ({@link Vorschauberechnung}), damit das Konto
 * danach so dasteht, wie die Vorschau es gezeigt hat (ADR 0051, ADR 0052). Dateien stehen als Stelle in der Liste der
 * Dateien des Imports, gespeicherte Buchungen mit ihrer ID.
 *
 * @param neue neue Buchungen, in der Rangfolge der Dateien
 * @param zusammenfuehrungen Buchungen von Hand, die mit einer gelesenen zusammengeführt werden
 * @param zuordnungen gespeicherte Buchungen aus Auszügen, die auch in einer Datei stehen, deren Auszug zählt
 * @param vervollstaendigungen gespeicherte Buchungen aus Auszügen, an denen eine Datei leere Angaben der Bank füllt
 *        (#413)
 * @param loeschen nicht gefundene Buchungen von Hand, die gelöscht werden
 * @param auszuege die Dateien, deren Auszug zählt, mit dem Zeitraum, mit dem gerechnet wurde; die übrigen gelesenen
 *        zählen nicht, z.&nbsp;B. eine ausgelassene aus lauter Dubletten
 * @param eingegebenerEndsaldo der Kontostand, den der Nutzer für die neueste Datei angegeben hat (KS-3, KS-13)
 * @param ausgelassen Dateien aus lauter Dubletten, die ausgelassen werden (PR-11)
 */
public record Uebernahmeplan(List<NeueBuchung> neue, List<Zusammenfuehrung> zusammenfuehrungen,
		List<Zuordnung> zuordnungen, List<Vervollstaendigung> vervollstaendigungen, Set<UUID> loeschen,
		List<Auszugsdatei> auszuege, @Nullable EingegebenerEndsaldo eingegebenerEndsaldo, List<Integer> ausgelassen) {

	public Uebernahmeplan {
		neue = List.copyOf(neue);
		zusammenfuehrungen = List.copyOf(zusammenfuehrungen);
		zuordnungen = List.copyOf(zuordnungen);
		vervollstaendigungen = List.copyOf(vervollstaendigungen);
		loeschen = Set.copyOf(loeschen);
		auszuege = List.copyOf(auszuege);
		ausgelassen = List.copyOf(ausgelassen);
	}

	/** @param dateien alle Dateien, in denen sie steht, zuerst ihre eigene; Dubletten aus späteren dazu */
	public record NeueBuchung(Auszugsbuchung buchung, List<Integer> dateien) {

		public NeueBuchung {
			dateien = List.copyOf(dateien);
		}

	}

	public record Zusammenfuehrung(UUID buchung, Auszugsbuchung ausAuszug, int datei) {
	}

	public record Zuordnung(UUID buchung, int datei) {
	}

	/** @param bankangaben die Angaben danach: die bisherigen, leere aus den Dateien gefüllt */
	public record Vervollstaendigung(UUID buchung, Bankangaben bankangaben) {
	}

	/**
	 * Ob der Import Buchungen ins Konto bringt, neue oder zusammengeführte von Hand (PR-14). Sonst zählt keiner
	 * seiner Auszüge, und er vervollständigt höchstens Buchungen (#413).
	 */
	public boolean bringtBuchungen() {
		return !neue.isEmpty() || !zusammenfuehrungen.isEmpty();
	}

	/** Eine Datei mit Zeitraum und den Salden, die sie selbst nennt. */
	public record Auszugsdatei(int datei, Auszugszeitraum zeitraum, @Nullable BigDecimal anfangssaldo,
			@Nullable BigDecimal endsaldo) {
	}

	public record EingegebenerEndsaldo(int datei, BigDecimal betrag) {
	}

}
