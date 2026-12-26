package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsrichtung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Eine Ein- oder Ausgabe auf einem Bankkonto an einem Tag, von Hand erfasst oder aus einem Kontoauszug
 * ({@link Buchungsherkunft}). Der Betrag hat ein Vorzeichen, Ausgaben sind negativ; die Währung ist die des Kontos.
 * <p>
 * <b>Name:</b> Eine Buchung aus einem Auszug behält den Namen laut Bank ({@code nameLautBank}, BU-5) und hat nur dann
 * einen eigenen ({@code name}), wenn der Nutzer ihn geändert hat (BU-4). Bei Buchungen von Hand gibt es nur den
 * eigenen.
 * <p>
 * Das Konto steht als ID da, weil das Bankkonto in seinem Paket bleibt; gelöscht werden die Buchungen mit ihm, in der
 * Datenbank per Kaskade (KB-6).
 */
@Entity
@Table(name = "buchung")
public class Buchung extends FachEntity {

	public static final int NAME = 200;

	public static final int VERWENDUNGSZWECK = 500;

	@Column(name = "bankkonto_id", nullable = false, updatable = false)
	private UUID bankkontoId;

	@Column(name = "datum", nullable = false)
	private LocalDate datum;

	@Column(name = "betrag", nullable = false, precision = 19, scale = 2)
	private BigDecimal betrag;

	@Column(name = "name", length = NAME)
	private String name;

	@Column(name = "name_laut_bank", length = NAME, updatable = false)
	private String nameLautBank;

	@Column(name = "verwendungszweck", length = VERWENDUNGSZWECK)
	private String verwendungszweck;

	@Enumerated(EnumType.STRING)
	@Column(name = "herkunft", nullable = false, length = 40, updatable = false)
	private Buchungsherkunft herkunft;

	protected Buchung() {
	}

	/** Eine Buchung von Hand (BE). */
	public Buchung(UUID bankkontoId, Buchungsangaben angaben) {
		this.bankkontoId = bankkontoId;
		this.herkunft = Buchungsherkunft.VON_HAND;
		setzen(angaben);
	}

	/** Ersetzt alle Angaben einer Buchung von Hand (BU-2). */
	public void setzen(Buchungsangaben angaben) {
		if (herkunft != Buchungsherkunft.VON_HAND) {
			throw new IllegalStateException("Only the name of booking %s can change.".formatted(getId()));
		}
		this.datum = angaben.datum();
		this.betrag = angaben.betragMitVorzeichen();
		this.name = Objects.requireNonNull(angaben.name(), "name");
		this.verwendungszweck = angaben.verwendungszweck();
	}

	/** Der eigene Name einer Buchung aus einem Auszug (BU-4); {@code null} stellt den Namen der Bank wieder her. */
	public void eigenenNamenSetzen(String name) {
		if (herkunft != Buchungsherkunft.IMPORT) {
			throw new IllegalStateException("Booking %s is not from a statement.".formatted(getId()));
		}
		this.name = name;
	}

	public UUID getBankkontoId() {
		return bankkontoId;
	}

	public LocalDate getDatum() {
		return datum;
	}

	public BigDecimal getBetrag() {
		return betrag;
	}

	/** Der eigene Name; bei einer Buchung aus einem Auszug {@code null}, solange der Nutzer ihn nicht geändert hat. */
	String getName() {
		return name;
	}

	public String getNameLautBank() {
		return nameLautBank;
	}

	public String getVerwendungszweck() {
		return verwendungszweck;
	}

	public Buchungsherkunft getHerkunft() {
		return herkunft;
	}

	public String anzeigename() {
		return name != null ? name : nameLautBank;
	}

	public Buchungsrichtung richtung() {
		return Buchungsrichtung.aus(betrag);
	}

	Kontobuchung kontobuchung() {
		return new Kontobuchung(datum, betrag, herkunft);
	}

}
