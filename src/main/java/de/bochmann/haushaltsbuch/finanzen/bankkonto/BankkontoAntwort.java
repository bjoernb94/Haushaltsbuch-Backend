package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Ein Bankkonto mit den gespeicherten Angaben und den berechneten ({@code kontostand}, {@code stand},
 * {@code buchungenVonHand}, ADR 0014). Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Antwort“.
 */
record BankkontoAntwort(
		UUID id,
		long version,
		BankAntwort bank,
		String name,
		Kontotyp kontotyp,
		Waehrung waehrung,
		String iban,
		@Nullable BigDecimal zinssatz,
		@Nullable UUID inhaberId,
		boolean sichtbarFuerHaushalt,
		@Nullable Betrag kontostand,
		@Nullable LocalDate stand,
		int buchungenVonHand) {

	/** Zinssatz immer mit zwei Nachkommastellen wie in der Datenbank, {@code 2.5} also als {@code "2.50"}. */
	static BankkontoAntwort aus(Bankkonto bankkonto, Kontoauswertung auswertung) {
		BigDecimal zinssatz = bankkonto.getZinssatz() == null ? null
				: bankkonto.getZinssatz().setScale(2, RoundingMode.UNNECESSARY);
		Kontowerte werte = auswertung.werte();
		Betrag kontostand = werte.kontostand() == null ? null
				: new Betrag(werte.kontostand(), bankkonto.getWaehrung());
		return new BankkontoAntwort(bankkonto.getId(), bankkonto.getVersion(), BankAntwort.aus(bankkonto.bank()),
				bankkonto.getName(), bankkonto.getKontotyp(), bankkonto.getWaehrung(), bankkonto.getIban(), zinssatz,
				bankkonto.getInhaber(), bankkonto.isSichtbarFuerHaushalt(), kontostand, werte.stand(),
				werte.buchungenVonHand());
	}

}
