package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Der Kontostand eines Bankkontos an einem Tag, aus einem Saldo oder vom Nutzer eingegeben (höchstens einer je Konto).
 * Gespeichert ist er statt des Anfangsbestands, den {@code finanzen.berechnung.Kontoberechnung} daraus beim Lesen
 * berechnet (ADR 0045). Eine eigene Tabelle und nicht Teil des Bankkontos, damit er dessen {@code version} nicht
 * erhöht.
 */
@Entity
@Table(name = "bankkonto_kontostand")
public class BekannterKontostand extends FachEntity {

	@Column(name = "bankkonto_id", nullable = false, updatable = false)
	private UUID bankkontoId;

	@Column(name = "datum", nullable = false)
	private LocalDate datum;

	@Column(name = "betrag", nullable = false, precision = 19, scale = 2)
	private BigDecimal betrag;

	@Enumerated(EnumType.STRING)
	@Column(name = "quelle", nullable = false, length = 40)
	private Kontostandquelle quelle;

	protected BekannterKontostand() {
	}

	private BekannterKontostand(UUID bankkontoId, LocalDate datum, BigDecimal betrag, Kontostandquelle quelle) {
		this.bankkontoId = bankkontoId;
		this.datum = datum;
		this.betrag = betrag;
		this.quelle = quelle;
	}

	/** Vom Nutzer eingegeben, z.&nbsp;B. vor der ersten Buchung (BE-6). */
	public static BekannterKontostand eingegeben(UUID bankkontoId, LocalDate datum, BigDecimal betrag) {
		return new BekannterKontostand(bankkontoId, datum, betrag, Kontostandquelle.EINGABE);
	}

	/** Korrektur in „Konto bearbeiten“ (KB-7): Der Tag bleibt. */
	void betragKorrigieren(BigDecimal betrag) {
		if (quelle != Kontostandquelle.EINGABE) {
			throw new IllegalStateException("The balance of bank account %s comes from a statement."
					.formatted(bankkontoId));
		}
		this.betrag = betrag;
	}

	UUID getBankkontoId() {
		return bankkontoId;
	}

	LocalDate getDatum() {
		return datum;
	}

	BigDecimal getBetrag() {
		return betrag;
	}

	Kontostandquelle getQuelle() {
		return quelle;
	}

	public boolean isEingegeben() {
		return quelle == Kontostandquelle.EINGABE;
	}

	KontostandAm stand() {
		return new KontostandAm(datum, betrag);
	}

}
