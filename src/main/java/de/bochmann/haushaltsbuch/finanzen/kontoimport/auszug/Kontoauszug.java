package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Eine gelesene Datei eines Kontoimports: IBAN, Währung, Zeitraum und Salden, wie sie in der Datei stehen, und ihre
 * Buchungen ({@link Auszugszeile}). Was die Datei nicht nennt, ist {@code null}. Gelöscht wird er mit seiner Datei,
 * in der Datenbank per Kaskade.
 * <p>
 * Bei der Übernahme ({@link #uebernehmen}) bleibt nur, was das Konto braucht: der Zeitraum. Die Buchungen stehen dann
 * in {@code buchung}, die Salden in {@code bankkonto_saldo} (ADR 0052).
 */
@Entity
@Table(name = "kontoauszug")
class Kontoauszug extends FachEntity {

	/** Wie {@code buchung.name}. */
	static final int NAME = 200;

	/** Wie {@code buchung.verwendungszweck}. */
	static final int VERWENDUNGSZWECK = 500;

	@Column(name = "kontoimport_datei_id", nullable = false, updatable = false)
	private UUID dateiId;

	@Column(name = "iban", length = 34, updatable = false)
	private String iban;

	@Enumerated(EnumType.STRING)
	@Column(name = "waehrung", length = 40, updatable = false)
	private Waehrung waehrung;

	@Column(name = "von")
	private LocalDate von;

	@Column(name = "bis")
	private LocalDate bis;

	@Column(name = "anfangssaldo", precision = 19, scale = Geld.NACHKOMMASTELLEN)
	private BigDecimal anfangssaldo;

	@Column(name = "endsaldo", precision = 19, scale = Geld.NACHKOMMASTELLEN)
	private BigDecimal endsaldo;

	@ElementCollection
	@CollectionTable(name = "kontoauszug_zeile", joinColumns = @JoinColumn(name = "kontoauszug_id"))
	@OrderColumn(name = "position")
	private List<Auszugszeile> zeilen = new ArrayList<>();

	protected Kontoauszug() {
	}

	Kontoauszug(UUID dateiId, GelesenerAuszug auszug) {
		this.dateiId = dateiId;
		this.iban = auszug.iban();
		this.waehrung = auszug.waehrung();
		this.von = auszug.von();
		this.bis = auszug.bis();
		this.anfangssaldo = auszug.anfangssaldo();
		this.endsaldo = auszug.endsaldo();
		auszug.zeilen().forEach(zeile -> zeilen.add(Auszugszeile.aus(zeile)));
	}

	/** Wie gelesen, mit den Buchungen in der Reihenfolge der Bank. */
	GelesenerAuszug gelesen() {
		return new GelesenerAuszug(iban, waehrung, von, bis, anfangssaldo, endsaldo, zeilen.stream()
				.map(zeile -> new GelesenerAuszug.Zeile(zeile.datum(), zeile.betrag(), zeile.name(),
						zeile.verwendungszweck()))
				.toList());
	}

	/**
	 * Nach der Übernahme: der Zeitraum, den die Vorschau gerechnet hat, bei einer CSV aus ihren Buchungen (KS-15);
	 * Buchungen und Salden fallen weg.
	 */
	void uebernehmen(LocalDate von, LocalDate bis) {
		this.von = von;
		this.bis = bis;
		this.anfangssaldo = null;
		this.endsaldo = null;
		zeilen.clear();
	}

	UUID getDateiId() {
		return dateiId;
	}

	@Nullable String getIban() {
		return iban;
	}

	@Nullable Waehrung getWaehrung() {
		return waehrung;
	}

	@Nullable LocalDate getVon() {
		return von;
	}

	@Nullable LocalDate getBis() {
		return bis;
	}

	@Nullable BigDecimal getAnfangssaldo() {
		return anfangssaldo;
	}

	@Nullable BigDecimal getEndsaldo() {
		return endsaldo;
	}

	List<Auszugszeile> getZeilen() {
		return List.copyOf(zeilen);
	}

}
