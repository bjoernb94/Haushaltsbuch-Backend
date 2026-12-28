package de.bochmann.haushaltsbuch.finanzen.berechnung;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Ein Kontoauszug, soweit die {@link Kontoberechnung} ihn braucht: Zeitraum und Salden. Seine Buchungen kommen
 * getrennt, als {@link Kontobuchung} mit {@link Buchungsherkunft#IMPORT}.
 *
 * @param datei Name der Datei, nur zur Anzeige an Ausgleich und Anfangsbestand ({@link Herleitung#datei()})
 * @param von erster Tag; bei einer CSV der Tag der ersten Buchung (KS-15)
 * @param anfangssaldo Kontostand am Ende des Tages vor {@code von}, wenn die Datei ihn nennt
 * @param endsaldo Kontostand am Ende von {@code bis}, wenn die Datei ihn nennt oder der Nutzer ihn eingegeben hat
 * @param endsaldoEingegeben ob {@code endsaldo} vom Nutzer stammt (KS-3, KS-13); ein Saldo eines Auszugs am selben
 *        Tag oder später ersetzt ihn (KS-12)
 * @param csv ob der Auszug aus einer CSV stammt: Dann ergibt sich sein Zeitraum aus den Buchungen (KS-15), und ein
 *        Monat am Rand gilt nur mit Daten im Monat davor und danach als abgedeckt ({@link Monatsabdeckung})
 */
public record Auszug(@Nullable String datei, LocalDate von, LocalDate bis, @Nullable BigDecimal anfangssaldo,
		@Nullable BigDecimal endsaldo, boolean endsaldoEingegeben, boolean csv) {

	public Auszug {
		Objects.requireNonNull(von, "von");
		Objects.requireNonNull(bis, "bis");
		if (bis.isBefore(von)) {
			throw new IllegalArgumentException("A statement period ends before it starts.");
		}
		if (endsaldoEingegeben && endsaldo == null) {
			throw new IllegalArgumentException("An entered closing balance needs an amount.");
		}
		anfangssaldo = anfangssaldo == null ? null : Geld.normiert(anfangssaldo);
		endsaldo = endsaldo == null ? null : Geld.normiert(endsaldo);
	}

	/** Ohne Salden, z.&nbsp;B. eine CSV ohne Saldo. */
	public static Auszug ohneSaldo(@Nullable String datei, LocalDate von, LocalDate bis, boolean csv) {
		return new Auszug(datei, von, bis, null, null, false, csv);
	}

	public Auszugszeitraum zeitraum() {
		return new Auszugszeitraum(von, bis);
	}

	/** Derselbe Auszug mit einem Endsaldo, den der Nutzer eingegeben hat. */
	public Auszug mitEingegebenemEndsaldo(BigDecimal betrag) {
		return new Auszug(datei, von, bis, anfangssaldo, betrag, true, csv);
	}

}
