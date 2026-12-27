package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Ein Kontostand am Ende eines Tags, aus dem {@code finanzen.berechnung.Kontoberechnung} beim Lesen Anfangsbestand,
 * Ausgleiche und Kontostand berechnet (ADR 0045, ADR 0052). Alle Salden eines Kontos stehen hier:
 * <ul>
 *   <li>Anfangs- und Endsaldo eines übernommenen Kontoauszugs ({@link Saldoquelle#AUSZUG}),</li>
 *   <li>ein Endsaldo, den der Nutzer beim Import eingegeben hat (KS-3, KS-13; {@link Saldoquelle#EINGABE} mit
 *   Auszug),</li>
 *   <li>der Kontostand vor der ersten Buchung (BE-6; {@link Saldoquelle#EINGABE} ohne Auszug), höchstens einer je
 *   Konto.</li>
 * </ul>
 * Ein eigenes Objekt und nicht Teil des Bankkontos, damit er dessen {@code version} nicht erhöht. Den Auszug nennt er
 * als ID, weil der im Kontoimport bleibt; mit ihm wird er gelöscht, in der Datenbank per Kaskade.
 */
@Entity
@Table(name = "bankkonto_saldo")
public class Saldo extends FachEntity {

	@Column(name = "bankkonto_id", nullable = false, updatable = false)
	private UUID bankkontoId;

	@Column(name = "kontoauszug_id", updatable = false)
	private UUID kontoauszugId;

	@Enumerated(EnumType.STRING)
	@Column(name = "art", length = 40, updatable = false)
	private Saldoart art;

	@Column(name = "datum", nullable = false, updatable = false)
	private LocalDate datum;

	@Column(name = "betrag", nullable = false, precision = 19, scale = 2)
	private BigDecimal betrag;

	@Enumerated(EnumType.STRING)
	@Column(name = "quelle", nullable = false, length = 40, updatable = false)
	private Saldoquelle quelle;

	protected Saldo() {
	}

	private Saldo(UUID bankkontoId, @Nullable UUID kontoauszugId, @Nullable Saldoart art, LocalDate datum,
			BigDecimal betrag, Saldoquelle quelle) {
		this.bankkontoId = bankkontoId;
		this.kontoauszugId = kontoauszugId;
		this.art = art;
		this.datum = datum;
		this.betrag = betrag;
		this.quelle = quelle;
	}

	/** Vom Nutzer eingegeben vor der ersten Buchung (BE-6), am Ende von {@code datum}. */
	public static Saldo eingegeben(UUID bankkontoId, LocalDate datum, BigDecimal betrag) {
		return new Saldo(bankkontoId, null, null, datum, betrag, Saldoquelle.EINGABE);
	}

	/**
	 * Ein Saldo eines Auszugs, wie die Datei ihn nennt, oder ein Endsaldo, den der Nutzer beim Import eingegeben hat.
	 *
	 * @param datum beim Anfangssaldo der Tag vor dem Auszug, beim Endsaldo sein letzter Tag
	 */
	static Saldo ausAuszug(UUID bankkontoId, UUID kontoauszugId, Saldoart art, LocalDate datum, BigDecimal betrag,
			Saldoquelle quelle) {
		if (quelle == Saldoquelle.EINGABE && art != Saldoart.ENDSALDO) {
			throw new IllegalArgumentException("Only a closing balance can be entered.");
		}
		return new Saldo(bankkontoId, kontoauszugId, art, datum, betrag, quelle);
	}

	/** Korrektur in „Konto bearbeiten“ (KB-7): Der Tag bleibt. */
	void betragKorrigieren(BigDecimal betrag) {
		if (quelle != Saldoquelle.EINGABE) {
			throw new IllegalStateException("A balance of bank account %s comes from a statement."
					.formatted(bankkontoId));
		}
		this.betrag = betrag;
	}

	UUID getBankkontoId() {
		return bankkontoId;
	}

	/** {@code null} beim Kontostand vor der ersten Buchung. */
	@Nullable UUID getKontoauszugId() {
		return kontoauszugId;
	}

	/** {@code null} ohne Auszug. */
	@Nullable Saldoart getArt() {
		return art;
	}

	LocalDate getDatum() {
		return datum;
	}

	BigDecimal getBetrag() {
		return betrag;
	}

	Saldoquelle getQuelle() {
		return quelle;
	}

	public boolean isEingegeben() {
		return quelle == Saldoquelle.EINGABE;
	}

	KontostandAm stand() {
		return new KontostandAm(datum, betrag);
	}

}
