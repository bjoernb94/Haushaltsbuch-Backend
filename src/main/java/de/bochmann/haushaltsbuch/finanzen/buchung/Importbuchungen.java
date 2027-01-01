package de.bochmann.haushaltsbuch.finanzen.buchung;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Was die Übernahme eines Imports an den Buchungen eines Kontos ändert, so wie die Vorschau es berechnet hat
 * ({@link Buchungsuebernahme#uebernehmen}). Auszüge stehen als ID ihres {@code kontoauszug}.
 *
 * @param neue neue Buchungen aus den Auszügen
 * @param zusammenfuehrungen Buchungen von Hand, die mit einer Buchung aus einem Auszug zusammengeführt werden (PR-4)
 * @param zuordnungen Buchungen, die auch in einem weiteren Auszug stehen: Dubletten, die zusammengeführt werden
 * @param vervollstaendigungen Buchungen aus einem Auszug, an denen leere Angaben der Bank gefüllt werden (#413)
 * @param loeschen Buchungen von Hand, die beim Import gelöscht werden (KS-11)
 */
public record Importbuchungen(List<Neu> neue, List<Zusammenfuehrung> zusammenfuehrungen,
		List<Zuordnung> zuordnungen, List<Vervollstaendigung> vervollstaendigungen, Set<UUID> loeschen) {

	public Importbuchungen {
		neue = List.copyOf(neue);
		zusammenfuehrungen = List.copyOf(zusammenfuehrungen);
		zuordnungen = List.copyOf(zuordnungen);
		vervollstaendigungen = List.copyOf(vervollstaendigungen);
		loeschen = Set.copyOf(loeschen);
	}

	/** @param kontoauszuege alle Auszüge, in denen sie steht, mindestens einer */
	public record Neu(Auszugsbuchung buchung, Set<UUID> kontoauszuege) {

		public Neu {
			Objects.requireNonNull(buchung, "buchung");
			kontoauszuege = Set.copyOf(kontoauszuege);
			if (kontoauszuege.isEmpty()) {
				throw new IllegalArgumentException("A booking from a statement needs a statement.");
			}
		}

	}

	/** @param buchung eine Buchung von Hand */
	public record Zusammenfuehrung(UUID buchung, Auszugsbuchung ausAuszug, UUID kontoauszug) {
	}

	/** @param buchung eine Buchung aus einem Auszug, auch eine, die diese Übernahme zusammenführt */
	public record Zuordnung(UUID buchung, UUID kontoauszug) {
	}

	/**
	 * @param buchung eine Buchung aus einem Auszug
	 * @param bankangaben die Angaben aus den Dateien; nur, was an der Buchung leer ist, wird übernommen
	 */
	public record Vervollstaendigung(UUID buchung, Bankangaben bankangaben) {
	}

}
