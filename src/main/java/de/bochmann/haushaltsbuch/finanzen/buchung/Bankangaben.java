package de.bochmann.haushaltsbuch.finanzen.buchung;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.jspecify.annotations.Nullable;

/**
 * Was die Bank außer Name und Verwendungszweck zu einer Buchung im Auszug nennt, jede Angabe freiwillig. Steht an der
 * {@link Buchung} und an den gelesenen Zeilen eines offenen Imports, in Spalten mit denselben Namen. Nicht änderbar
 * (BU-4), und für Dubletten zählt sie nicht (ADR 0051).
 * <p>
 * Hibernate liest eine Zeile ohne jede Angabe als {@code null}; wer sie hält, macht daraus {@link #KEINE}.
 */
@Embeddable
public record Bankangaben(
		@Column(name = "buchungstext", length = BUCHUNGSTEXT)
		@Nullable String buchungstext,
		@Column(name = "mandat", length = MANDAT)
		@Nullable String mandat,
		@Column(name = "referenz", length = REFERENZ)
		@Nullable String referenz,
		@Column(name = "gegen_iban", length = GEGEN_IBAN)
		@Nullable String gegenIban) {

	public static final int BUCHUNGSTEXT = 100;

	public static final int MANDAT = 100;

	public static final int REFERENZ = 200;

	public static final int GEGEN_IBAN = 34;

	public static final Bankangaben KEINE = new Bankangaben(null, null, null, null);

	/** {@code null} wird {@link #KEINE}. */
	public static Bankangaben oderKeine(@Nullable Bankangaben angaben) {
		return angaben == null ? KEINE : angaben;
	}

	/**
	 * Diese Angaben, fehlende aus {@code weitere} ergänzt: Steht dieselbe Buchung in mehreren Dateien eines Imports,
	 * gilt je Angabe der erste Wert in der Rangfolge der Dateien.
	 */
	public Bankangaben ergaenzt(Bankangaben weitere) {
		return new Bankangaben(erster(buchungstext, weitere.buchungstext), erster(mandat, weitere.mandat),
				erster(referenz, weitere.referenz), erster(gegenIban, weitere.gegenIban));
	}

	private static @Nullable String erster(@Nullable String wert, @Nullable String weiterer) {
		return wert != null ? wert : weiterer;
	}

}
