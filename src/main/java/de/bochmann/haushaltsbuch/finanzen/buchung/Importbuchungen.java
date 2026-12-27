package de.bochmann.haushaltsbuch.finanzen.buchung;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Was die Übernahme eines Imports an Buchungen und Salden eines Kontos ändert, so wie die Vorschau es berechnet hat
 * ({@link Buchungsuebernahme#uebernehmen}). Auszüge stehen als ID ihres {@code kontoauszug}.
 *
 * @param neue neue Buchungen aus den Auszügen
 * @param zusammenfuehrungen Buchungen von Hand, die mit einer Buchung aus einem Auszug zusammengeführt werden (PR-4)
 * @param zuordnungen Buchungen, die auch in einem weiteren Auszug stehen: Dubletten, die zusammengeführt werden
 * @param loeschen Buchungen von Hand, die beim Import gelöscht werden (KS-11)
 * @param auszuege die Auszüge, die zählen, mit ihren Salden
 */
public record Importbuchungen(List<Neu> neue, List<Zusammenfuehrung> zusammenfuehrungen,
		List<Zuordnung> zuordnungen, Set<UUID> loeschen, List<Auszugssalden> auszuege) {

	public Importbuchungen {
		neue = List.copyOf(neue);
		zusammenfuehrungen = List.copyOf(zusammenfuehrungen);
		zuordnungen = List.copyOf(zuordnungen);
		loeschen = Set.copyOf(loeschen);
		auszuege = List.copyOf(auszuege);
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
	 * Die Salden eines Auszugs.
	 *
	 * @param von erster Tag; der Anfangssaldo gilt am Tag davor
	 * @param bis letzter Tag, an dem der Endsaldo gilt
	 * @param endsaldoEingegeben ob der Nutzer den Endsaldo eingegeben hat (KS-3, KS-13)
	 */
	public record Auszugssalden(UUID kontoauszug, LocalDate von, LocalDate bis, @Nullable BigDecimal anfangssaldo,
			@Nullable BigDecimal endsaldo, boolean endsaldoEingegeben) {

		public Auszugssalden {
			Objects.requireNonNull(kontoauszug, "kontoauszug");
			Objects.requireNonNull(von, "von");
			Objects.requireNonNull(bis, "bis");
			if (endsaldoEingegeben && endsaldo == null) {
				throw new IllegalArgumentException("An entered closing balance needs an amount.");
			}
		}

	}

}
