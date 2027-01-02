package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsrichtung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontobuchung;
import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Eine Ein- oder Ausgabe auf einem Bankkonto an einem Tag, von Hand erfasst oder aus einem Kontoauszug
 * ({@link Buchungsherkunft}). Der Betrag hat ein Vorzeichen, Ausgaben sind negativ; die Währung ist die des Kontos.
 * <p>
 * <b>Name:</b> Eine Buchung aus einem Auszug behält den Namen laut Bank ({@code nameLautBank}, BU-5) und hat nur dann
 * einen eigenen ({@code name}), wenn der Nutzer ihn geändert hat (BU-4). Bei Buchungen von Hand gibt es nur den
 * eigenen.
 * <p>
 * <b>Angaben der Bank</b> ({@link Bankangaben}) hat nur eine Buchung aus einem Auszug, auch eine zusammengeführte; das
 * Löschen des Imports nimmt sie mit den anderen Angaben aus dem Auszug wieder weg. Ein späterer Import desselben
 * Auszugs füllt leere nach ({@link #bankangabenVervollstaendigen}).
 * <p>
 * <b>Auszüge:</b> Eine Buchung aus einem Auszug kennt alle Kontoauszüge, in denen sie steht, auch mehrere (Spec
 * „Zuordnung zum Import“); damit lässt sich ein Import später rückgängig machen. Eine Buchung von Hand, die beim Import
 * zusammengeführt wird ({@link #zusammenfuehren}), steht danach in einem Auszug und behält ihre ursprünglichen Angaben
 * (IL-4), bis das Löschen des Imports sie wiederherstellt ({@link #auszuegeEntfernen}).
 * <p>
 * <b>Kategorie:</b> Jede Buchung kann eine haben, mit ihrer {@link Kategorieherkunft}; ohne ist sie offen. Zusammenführen
 * und das Löschen des Imports lassen sie, wie sie ist.
 * <p>
 * Konto und Auszüge stehen als ID da, weil Bankkonto und Kontoauszug in ihren Paketen bleiben; gelöscht werden die
 * Buchungen mit dem Konto, die Zuordnungen auch mit dem Auszug, in der Datenbank per Kaskade (KB-6).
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

	@Column(name = "name_laut_bank", length = NAME)
	private String nameLautBank;

	@Column(name = "verwendungszweck", length = VERWENDUNGSZWECK)
	private String verwendungszweck;

	/** {@code null} ohne jede Angabe ({@link #getBankangaben}). */
	@Embedded
	private Bankangaben bankangaben;

	@Enumerated(EnumType.STRING)
	@Column(name = "herkunft", nullable = false, length = 40)
	private Buchungsherkunft herkunft;

	@ElementCollection
	@CollectionTable(name = "buchung_kontoauszug", joinColumns = @JoinColumn(name = "buchung_id"))
	@Column(name = "kontoauszug_id", nullable = false)
	private Set<UUID> kontoauszuege = new HashSet<>();

	@Column(name = "urspruengliches_datum")
	private LocalDate urspruenglichesDatum;

	@Column(name = "urspruenglicher_verwendungszweck", length = VERWENDUNGSZWECK)
	private String urspruenglicherVerwendungszweck;

	@Column(name = "urspruenglicher_name", length = NAME)
	private String urspruenglicherName;

	/**
	 * Kategorie aus dem Katalog des Haushalts (Modul {@code kategorien}), nur die ID ohne Fremdschlüssel (ADR 0005);
	 * {@code null}, solange die Buchung offen ist. Gespeichert statt berechnet (ADR 0058).
	 */
	@Column(name = "kategorie_id")
	private UUID kategorieId;

	/** Genau dann gesetzt, wenn {@link #kategorieId} gesetzt ist. */
	@Enumerated(EnumType.STRING)
	@Column(name = "kategorie_herkunft", length = 40)
	private Kategorieherkunft kategorieHerkunft;

	protected Buchung() {
	}

	/** Eine Buchung von Hand (BE). */
	public Buchung(UUID bankkontoId, Buchungsangaben angaben) {
		this.bankkontoId = bankkontoId;
		this.herkunft = Buchungsherkunft.VON_HAND;
		setzen(angaben);
	}

	private Buchung(UUID bankkontoId, Auszugsbuchung buchung, UUID kontoauszugId) {
		this.bankkontoId = bankkontoId;
		this.herkunft = Buchungsherkunft.IMPORT;
		this.datum = buchung.datum();
		this.betrag = buchung.betrag();
		this.nameLautBank = buchung.nameLautBank();
		this.verwendungszweck = buchung.verwendungszweck();
		this.bankangaben = buchung.bankangaben();
		this.kontoauszuege.add(kontoauszugId);
	}

	/** Eine Buchung aus einem Kontoauszug, bei der Übernahme eines Imports; ohne eigenen Namen. */
	static Buchung ausAuszug(UUID bankkontoId, Auszugsbuchung buchung, UUID kontoauszugId) {
		return new Buchung(bankkontoId, buchung, kontoauszugId);
	}

	/** Die Buchung steht auch in diesem Auszug, z.&nbsp;B. als Dublette, die zusammengeführt wurde. */
	void kontoauszugHinzufuegen(UUID kontoauszugId) {
		if (herkunft != Buchungsherkunft.IMPORT) {
			throw new IllegalStateException("Booking %s is not from a statement.".formatted(getId()));
		}
		kontoauszuege.add(kontoauszugId);
	}

	/**
	 * Füllt leere Angaben der Bank aus einem weiteren Auszug derselben Buchung (#413); vorhandene bleiben, auch wenn
	 * der Import, der sie bringt, später gelöscht wird.
	 */
	void bankangabenVervollstaendigen(Bankangaben weitere) {
		if (herkunft != Buchungsherkunft.IMPORT) {
			throw new IllegalStateException("Booking %s is not from a statement.".formatted(getId()));
		}
		this.bankangaben = getBankangaben().ergaenzt(weitere);
	}

	/**
	 * Führt eine Buchung von Hand mit einer gleich hohen aus einem Auszug zusammen (PR-4): Sie behält ihren Namen und
	 * übernimmt Tag, Text und Angaben der Bank aus dem Auszug; Tag, Name und Verwendungszweck von Hand bleiben
	 * gespeichert (IL-4), der Name, weil der Nutzer ihn danach leeren kann (BU-4).
	 */
	void zusammenfuehren(Auszugsbuchung buchung, UUID kontoauszugId) {
		if (herkunft != Buchungsherkunft.VON_HAND) {
			throw new IllegalStateException("Booking %s is not entered by hand.".formatted(getId()));
		}
		if (buchung.betrag().compareTo(betrag) != 0) {
			throw new IllegalArgumentException("Booking %s has another amount.".formatted(getId()));
		}
		this.urspruenglichesDatum = datum;
		this.urspruenglicherVerwendungszweck = verwendungszweck;
		this.urspruenglicherName = name;
		this.herkunft = Buchungsherkunft.IMPORT;
		this.datum = buchung.datum();
		this.nameLautBank = buchung.nameLautBank();
		this.verwendungszweck = buchung.verwendungszweck();
		this.bankangaben = buchung.bankangaben();
		this.kontoauszuege.add(kontoauszugId);
	}

	/**
	 * Beim Löschen eines Imports (IL-4, IL-5): Die Buchung steht nicht mehr in diesen Auszügen. Steht sie danach in
	 * keinem mehr, ist eine zusammengeführte wieder eine Buchung von Hand mit Tag, Name und Verwendungszweck von Hand
	 * und ohne Angaben der Bank; jede andere löscht der Aufrufer stattdessen.
	 *
	 * @throws IllegalStateException wenn sie danach in keinem Auszug steht und nicht zusammengeführt war
	 */
	void auszuegeEntfernen(Set<UUID> kontoauszugIds) {
		kontoauszuege.removeAll(kontoauszugIds);
		if (!kontoauszuege.isEmpty()) {
			return;
		}
		if (urspruenglichesDatum == null) {
			throw new IllegalStateException("Booking %s is in no statement and was not merged.".formatted(getId()));
		}
		this.herkunft = Buchungsherkunft.VON_HAND;
		this.datum = urspruenglichesDatum;
		this.verwendungszweck = urspruenglicherVerwendungszweck;
		this.name = Objects.requireNonNull(urspruenglicherName, "A merged booking keeps its name by hand.");
		this.nameLautBank = null;
		this.bankangaben = null;
		this.urspruenglichesDatum = null;
		this.urspruenglicherVerwendungszweck = null;
		this.urspruenglicherName = null;
	}

	/** Ob die Buchung beim Import mit einer von Hand zusammengeführt wurde (IL-4). */
	public boolean isZusammengefuehrt() {
		return urspruenglichesDatum != null;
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

	/**
	 * Die Kategorie, die der Nutzer wählt (AN-11), bei jeder Herkunft der Buchung. Nur eine andere als die gespeicherte
	 * zählt als von Hand gesetzt; dieselbe lässt auch die Herkunft, wie sie ist. {@code null} macht die Buchung offen.
	 * Ob die Kategorie passt, prüft vorher der Aufrufer ({@code kategorien.Kategorien#fuerBuchungZuordnen}).
	 */
	public void kategorieVonHandSetzen(@Nullable UUID kategorieId) {
		if (Objects.equals(kategorieId, this.kategorieId)) {
			return;
		}
		this.kategorieId = kategorieId;
		this.kategorieHerkunft = kategorieId == null ? null : Kategorieherkunft.VON_HAND;
	}

	/**
	 * Die Kategorie beim gemeinsamen Zuordnen mehrerer Buchungen (AN-16): mit Kategorie immer von Hand gesetzt, auch
	 * wenn eine Regel dieselbe gesetzt hat; {@code null} macht die Buchung offen. Ob die Kategorie passt, prüft vorher
	 * der Aufrufer.
	 */
	public void kategorieGemeinsamZuordnen(@Nullable UUID kategorieId) {
		this.kategorieId = kategorieId;
		this.kategorieHerkunft = kategorieId == null ? null : Kategorieherkunft.VON_HAND;
	}

	/**
	 * Stellt Kategorie und Herkunft wieder her, wie sie vor einem gemeinsamen Zuordnen waren (ADR 0059), auch eine
	 * Zuordnung durch eine Regel. Ob die Kategorie noch passt, prüft vorher der Aufrufer.
	 *
	 * @throws IllegalArgumentException wenn nur eins von beiden gesetzt ist
	 */
	public void kategorieWiederherstellen(@Nullable UUID kategorieId, @Nullable Kategorieherkunft herkunft) {
		if ((kategorieId == null) != (herkunft == null)) {
			throw new IllegalArgumentException("Category and origin of booking %s go together.".formatted(getId()));
		}
		this.kategorieId = kategorieId;
		this.kategorieHerkunft = herkunft;
	}

	/**
	 * Stellt auf eine andere Kategorie um, weil die bisherige gelöscht wird ({@code KategorieErsetzt}); die Herkunft
	 * bleibt.
	 */
	void kategorieErsetzen(UUID ersatzId) {
		this.kategorieId = Objects.requireNonNull(ersatzId, "ersatzId");
	}

	/**
	 * Ob {@link #setzen} bzw. {@link #eigenenNamenSetzen} mit diesen Angaben nichts ändern würde; dann bleibt der
	 * Buchungsstand des Kontos, z.&nbsp;B. wenn sich nur die Kategorie ändert.
	 */
	public boolean hatAngaben(Buchungsangaben angaben) {
		if (!Objects.equals(angaben.name(), name)) {
			return false;
		}
		return herkunft != Buchungsherkunft.VON_HAND || (angaben.datum().equals(datum)
				&& angaben.betragMitVorzeichen().compareTo(betrag) == 0
				&& Objects.equals(angaben.verwendungszweck(), verwendungszweck));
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

	public @Nullable String getNameLautBank() {
		return nameLautBank;
	}

	public @Nullable String getVerwendungszweck() {
		return verwendungszweck;
	}

	/** {@link Bankangaben#KEINE} bei einer Buchung von Hand und wenn die Bank nichts davon nennt. */
	public Bankangaben getBankangaben() {
		return Bankangaben.oderKeine(bankangaben);
	}

	public Buchungsherkunft getHerkunft() {
		return herkunft;
	}

	/** Die Kontoauszüge, in denen die Buchung steht; leer bei einer von Hand. */
	public Set<UUID> getKontoauszuege() {
		return Set.copyOf(kontoauszuege);
	}

	/** Bei einer zusammengeführten Buchung von Hand ihr Tag davor, sonst {@code null}. */
	public @Nullable LocalDate getUrspruenglichesDatum() {
		return urspruenglichesDatum;
	}

	public @Nullable String getUrspruenglicherVerwendungszweck() {
		return urspruenglicherVerwendungszweck;
	}

	public @Nullable String getUrspruenglicherName() {
		return urspruenglicherName;
	}

	/** {@code null}, solange die Buchung offen ist. */
	public @Nullable UUID getKategorieId() {
		return kategorieId;
	}

	/** {@code null}, solange die Buchung offen ist. */
	public @Nullable Kategorieherkunft getKategorieHerkunft() {
		return kategorieHerkunft;
	}

	/** Der eigene Name, sonst der laut Bank; {@code null}, wenn die Bank keinen nennt. */
	public @Nullable String anzeigename() {
		return name != null ? name : nameLautBank;
	}

	public Buchungsrichtung richtung() {
		return Buchungsrichtung.aus(betrag);
	}

	Kontobuchung kontobuchung() {
		return new Kontobuchung(datum, betrag, herkunft);
	}

}
