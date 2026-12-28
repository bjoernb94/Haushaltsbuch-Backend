package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bank.BankAntwort;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonto;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontotyp;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.SichtbareBankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importstand;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoauswertung;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Ein Bankkonto mit den gespeicherten Angaben und den berechneten ({@code kontostand}, {@code stand},
 * {@code buchungenVonHand}, {@code tageOhneNeuenAuszug}, ADR 0014). Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Antwort“.
 */
public record BankkontoAntwort(
		UUID id,
		long version,
		BankAntwort bank,
		String name,
		Kontotyp kontotyp,
		Waehrung waehrung,
		String iban,
		@Nullable BigDecimal zinssatz,
		@Nullable UUID inhaberId,
		@Nullable String inhaberVorname,
		boolean sichtbarFuerHaushalt,
		boolean bearbeitbar,
		@Nullable Betrag kontostand,
		@Nullable Betrag kontostandUmgerechnet,
		@Nullable LocalDate stand,
		int buchungenVonHand,
		@Nullable Integer tageOhneNeuenAuszug,
		@Nullable OffenerImportAntwort offenerImport) {

	/**
	 * Zinssatz immer mit zwei Nachkommastellen wie in der Datenbank, {@code 2.5} also als {@code "2.50"}.
	 *
	 * @param vornamen Vornamen der Inhaber, die der Nutzer nicht ist ({@link Inhabervornamen}); nur für Konten, die er
	 *        nicht bearbeiten darf, gefragt
	 * @param kontostandUmgerechnet der Kontostand in der Haushaltswährung, nur bei einer anderen Währung des Kontos
	 * @param tageOhneNeuenAuszug aus {@link Kontotyp#tageOhneNeuenAuszug}
	 */
	public static BankkontoAntwort aus(Bankkonto bankkonto, Kontoauswertung auswertung, Importstand importe,
			UUID nutzerId, Map<UUID, String> vornamen, @Nullable Betrag kontostandUmgerechnet,
			@Nullable Integer tageOhneNeuenAuszug) {
		boolean bearbeitbar = SichtbareBankkonten.bearbeitbar(bankkonto, nutzerId);
		BigDecimal zinssatz = bankkonto.getZinssatz() == null ? null
				: bankkonto.getZinssatz().setScale(2, RoundingMode.UNNECESSARY);
		Kontowerte werte = auswertung.werte();
		Betrag kontostand = werte.kontostand() == null ? null
				: new Betrag(werte.kontostand(), bankkonto.getWaehrung());
		return new BankkontoAntwort(bankkonto.getId(), bankkonto.getVersion(), BankAntwort.aus(bankkonto.bank()),
				bankkonto.getName(), bankkonto.getKontotyp(), bankkonto.getWaehrung(), bankkonto.getIban(), zinssatz,
				bankkonto.getInhaber(), bearbeitbar ? null : vornamen.get(bankkonto.getInhaber()),
				bankkonto.isSichtbarFuerHaushalt(), bearbeitbar, kontostand, kontostandUmgerechnet, werte.stand(),
				werte.buchungenVonHand(), tageOhneNeuenAuszug, OffenerImportAntwort.aus(importe.offenerImport()));
	}

}
