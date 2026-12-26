package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.finanzen.bank.Bank;
import de.bochmann.haushaltsbuch.finanzen.bank.Banken;
import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Bankkonto eines Haushalts. Die Bank ist eine bekannte aus dem Bankkatalog ({@code bankSchluessel}) oder eine andere
 * ({@code bankName}), genau eins von beiden ({@link Bankkontoregeln}).
 * <p>
 * <b>Inhaber und Sichtbarkeit</b> (HR-9): Ein neues Konto gehört dem Nutzer, der es anlegt, und ist privat (KA-7).
 * Gemeinsame Konten ({@code inhaber} leer) und freigegebene kommen mit mehreren Mitgliedern
 * (<a href="https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/15">#15</a>). Wer welches Konto sieht, regelt
 * {@link SichtbareBankkonten}.
 * <p>
 * Kontostand, Stand und Buchungen von Hand werden berechnet, nicht gespeichert (ADR 0014). Gespeichert ist nur der
 * {@code buchungsstand}, der mit jeder Änderung an den Buchungen steigt ({@link Bankkonten#buchungsstandErhoehen}).
 */
@Entity
@Table(name = "bankkonto")
public class Bankkonto extends FachEntity {

	public static final int NAME = 100;

	public static final int BANK_NAME = 100;

	@Column(name = "bank_schluessel", length = 40)
	private String bankSchluessel;

	@Column(name = "bank_name", length = BANK_NAME)
	private String bankName;

	@Column(name = "name", nullable = false, length = NAME)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(name = "kontotyp", nullable = false, length = 40)
	private Kontotyp kontotyp;

	@Enumerated(EnumType.STRING)
	@Column(name = "waehrung", nullable = false, length = 40)
	private Waehrung waehrung;

	@Column(name = "iban", nullable = false, length = 34)
	private String iban;

	@Column(name = "zinssatz", precision = 5, scale = 2)
	private BigDecimal zinssatz;

	/** Keycloak-ID des Mitglieds, dem das Konto gehört; {@code null} = gemeinsames Konto des Haushalts. */
	@Column(name = "inhaber_nutzer_id")
	private UUID inhaber;

	@Column(name = "sichtbar_fuer_haushalt", nullable = false)
	private boolean sichtbarFuerHaushalt;

	/**
	 * Erhöht nur {@link BankkontoRepository#buchungsstandErhoehen}, ohne die {@code version}; Hibernate schreibt die
	 * Spalte deshalb nie, sonst überschriebe es den neuen Wert mit dem geladenen.
	 */
	@Column(name = "buchungsstand", nullable = false, updatable = false)
	private long buchungsstand;

	protected Bankkonto() {
	}

	/** Ein neues eigenes Konto des Inhabers, privat (KA-7). */
	public Bankkonto(Bankkontoangaben angaben, UUID inhaber) {
		this.inhaber = inhaber;
		this.sichtbarFuerHaushalt = false;
		setzen(angaben);
	}

	/**
	 * Übernimmt alle Angaben und prüft die {@link Bankkontoregeln} sofort, damit der Service danach mit einer
	 * eindeutigen Bank weiterprüft.
	 *
	 * @throws UngueltigeEingabeException bei Verstößen
	 */
	public void setzen(Bankkontoangaben angaben) {
		this.bankSchluessel = angaben.bankSchluessel();
		this.bankName = angaben.bankName();
		this.name = angaben.name();
		this.kontotyp = angaben.kontotyp();
		this.waehrung = angaben.waehrung();
		this.iban = angaben.iban();
		this.zinssatz = angaben.zinssatz();
		regelnPruefen();
	}

	@Override
	protected List<Verstoss> regelverstoesse() {
		return Bankkontoregeln.pruefe(bankSchluessel, bankName, kontotyp, zinssatz);
	}

	public String getBankSchluessel() {
		return bankSchluessel;
	}

	public String getBankName() {
		return bankName;
	}

	public String getName() {
		return name;
	}

	public Kontotyp getKontotyp() {
		return kontotyp;
	}

	public Waehrung getWaehrung() {
		return waehrung;
	}

	public String getIban() {
		return iban;
	}

	public BigDecimal getZinssatz() {
		return zinssatz;
	}

	public UUID getInhaber() {
		return inhaber;
	}

	public boolean isSichtbarFuerHaushalt() {
		return sichtbarFuerHaushalt;
	}

	public long getBuchungsstand() {
		return buchungsstand;
	}

	/**
	 * Die Bank mit Anzeigenamen. Ein Schlüssel ändert sich in der Bibliothek nie; fehlte er trotzdem im Katalog, steht
	 * er selbst als Name da.
	 */
	public Bank bank() {
		if (bankSchluessel == null) {
			return Bank.andere(bankName);
		}
		return Banken.mitSchluessel(bankSchluessel).orElseGet(() -> new Bank(bankSchluessel, bankSchluessel));
	}

}
