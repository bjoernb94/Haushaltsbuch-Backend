package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bank.BankAntwort;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonto;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontotyp;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.kennzahlen.Auslassungsgrund;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.kennzahlen.Finanzuebersicht;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.kennzahlen.Umrechnung;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * Kennzahlen der Finanzübersicht und der Kachel auf der Startseite, gerechnet in {@link Finanzuebersicht}. Bedeutung
 * der Felder: {@code docs/api/finanzen.md}, Abschnitt „Kennzahlen“.
 */
record FinanzuebersichtAntwort(
		@Nullable Betrag gesamtsaldo,
		@Nullable Betrag girokonten,
		@Nullable Betrag erspartes,
		@Nullable Betrag veraenderung,
		@Nullable YearMonth veraenderungMonat,
		List<AusgelassenesKontoAntwort> ausgelasseneKonten,
		@Nullable AeltesterStandAntwort aeltesterStand,
		boolean kontenOhneBuchungen,
		boolean umgerechnet,
		boolean unvollstaendig,
		@Nullable LocalDate kursVom,
		List<StartseitenkontoAntwort> startseite) {

	/** Ein Konto, das nicht in der Veränderung zählt, mit seinem Grund; nur was der Info-Text braucht. */
	record AusgelassenesKontoAntwort(UUID id, String name, Auslassungsgrund grund) {
	}

	/** Das Konto mit dem ältesten Stand für den Info-Text am Gesamtsaldo. */
	record AeltesterStandAntwort(UUID id, String name, LocalDate stand) {
	}

	/** Ein Konto für die Kachel auf der Startseite, nur mit dem, was sie zeigt (Datensparsamkeit). */
	record StartseitenkontoAntwort(
			UUID id,
			String name,
			BankAntwort bank,
			Kontotyp kontotyp,
			@Nullable Betrag kontostand,
			@Nullable Betrag kontostandUmgerechnet,
			@Nullable LocalDate stand,
			@Nullable Integer tageOhneNeuenAuszug) {

		static StartseitenkontoAntwort aus(Finanzuebersicht.Eintrag<Bankkonto> eintrag, Umrechnung umrechnung) {
			Bankkonto konto = eintrag.konto();
			BigDecimal kontostand = eintrag.auswertung().werte().kontostand();
			BigDecimal umgerechnet = eintrag.kontostandUmgerechnet();
			return new StartseitenkontoAntwort(konto.getId(), konto.getName(), BankAntwort.aus(konto.bank()),
					konto.getKontotyp(), kontostand == null ? null : new Betrag(kontostand, konto.getWaehrung()),
					umgerechnet == null || konto.getWaehrung() == umrechnung.ziel() ? null
							: new Betrag(umgerechnet, umrechnung.ziel()).gerundet(),
					eintrag.auswertung().werte().stand(), eintrag.tageOhneNeuenAuszug());
		}

	}

	/** @param umrechnung die, mit der {@code uebersicht} gerechnet ist */
	static FinanzuebersichtAntwort aus(Finanzuebersicht<Bankkonto> uebersicht, Umrechnung umrechnung) {
		var aeltester = uebersicht.aeltesterStand();
		return new FinanzuebersichtAntwort(uebersicht.gesamtsaldo(), uebersicht.girokonten(), uebersicht.erspartes(),
				uebersicht.veraenderung(), uebersicht.veraenderungMonat(),
				uebersicht.ausgelassene().stream()
						.map(ausgelassen -> new AusgelassenesKontoAntwort(ausgelassen.konto().getId(),
								ausgelassen.konto().getName(), ausgelassen.grund()))
						.toList(),
				aeltester == null ? null : new AeltesterStandAntwort(aeltester.konto().getId(),
						aeltester.konto().getName(), aeltester.stand()),
				uebersicht.kontenOhneBuchungen(), uebersicht.umgerechnet(), uebersicht.unvollstaendig(),
				uebersicht.kursVom(),
				uebersicht.startseite().stream().map(konto -> StartseitenkontoAntwort.aus(konto, umrechnung)).toList());
	}

}
