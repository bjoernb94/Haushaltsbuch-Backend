package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bank.BankAntwort;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonto;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontotyp;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importstand;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoauswertung;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoinhalt;
import de.bochmann.haushaltsbuch.finanzen.berechnung.AbweichungVomAuszug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ein einzelnes Bankkonto für Kontoseite, „Buchung erfassen“ und „Konto bearbeiten“: alle Felder der
 * {@link BankkontoAntwort}, dazu was nur hier gebraucht wird. Ein eigenes Schema, damit die Liste diese Angaben nicht
 * je Konto braucht; die Feldliste muss am Anfang mit {@link BankkontoAntwort} übereinstimmen. Bedeutung der Felder:
 * {@code docs/api/finanzen.md}, Abschnitt „Bankkonto abrufen“.
 */
public record BankkontoDetailsAntwort(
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
		@Nullable OffenerImportAntwort offenerImport,
		boolean waehrungAenderbar,
		boolean ibanAenderbar,
		long anzahlBuchungen,
		long buchungsstand,
		@Nullable LocalDate ersterBuchungstag,
		List<AbgedeckterZeitraumAntwort> abgedeckteZeitraeume,
		@Nullable EingegebenerKontostandAntwort eingegebenerKontostand,
		@Nullable KontostandLautAuszugAntwort kontostandLautAuszug,
		@Nullable KontoAbweichungVomAuszugAntwort abweichungVomAuszug,
		@Nullable MonatsbilanzAntwort letzterAbgedeckterMonat) {

	/** Die übrigen Parameter wie bei {@link BankkontoAntwort#aus}. */
	static BankkontoDetailsAntwort aus(Bankkonto bankkonto, Kontoauswertung auswertung, Importstand importe,
			Kontoinhalt inhalt, UUID nutzerId, Map<UUID, String> vornamen, @Nullable Betrag kontostandUmgerechnet,
			@Nullable Integer tageOhneNeuenAuszug) {
		var konto = BankkontoAntwort.aus(bankkonto, auswertung, importe, nutzerId, vornamen, kontostandUmgerechnet,
				tageOhneNeuenAuszug);
		KontostandAm eingegeben = auswertung.eingegebenerKontostand();
		var eingegebenerKontostand = eingegeben == null ? null : new EingegebenerKontostandAntwort(eingegeben.datum(),
				Geld.fuerAusgabe(eingegeben.betrag(), bankkonto.getWaehrung().nachkommastellen()));
		KontostandAm lautAuszug = auswertung.kontostandLautAuszug();
		var kontostandLautAuszug = lautAuszug == null ? null : new KontostandLautAuszugAntwort(lautAuszug.datum(),
				Geld.fuerAusgabe(lautAuszug.betrag(), bankkonto.getWaehrung().nachkommastellen()));
		AbweichungVomAuszug abweichung = auswertung.abweichungVomAuszug();
		int stellen = bankkonto.getWaehrung().nachkommastellen();
		var abweichungVomAuszug = abweichung == null ? null : new KontoAbweichungVomAuszugAntwort(
				fuerAusgabe(abweichung.nichtImAuszug(), stellen), fuerAusgabe(abweichung.vonHandNachStand(), stellen));
		return new BankkontoDetailsAntwort(konto.id(), konto.version(), konto.bank(), konto.name(), konto.kontotyp(),
				konto.waehrung(), konto.iban(), konto.zinssatz(), konto.inhaberId(), konto.inhaberVorname(),
				konto.sichtbarFuerHaushalt(), konto.bearbeitbar(), konto.kontostand(), konto.kontostandUmgerechnet(),
				konto.stand(), konto.buchungenVonHand(), konto.tageOhneNeuenAuszug(), konto.offenerImport(),
				inhalt.waehrungAenderbar(), inhalt.ibanAenderbar(),
				inhalt.anzahlBuchungen(),
				bankkonto.getBuchungsstand(), auswertung.werte().ersterBuchungstag(),
				auswertung.werte().abgedeckteZeitraeume().stream().map(AbgedeckterZeitraumAntwort::aus).toList(),
				eingegebenerKontostand, kontostandLautAuszug, abweichungVomAuszug,
				MonatsbilanzAntwort.aus(auswertung.letzterAbgedeckterMonat(), stellen));
	}

	private static @Nullable BigDecimal fuerAusgabe(@Nullable BigDecimal betrag, int nachkommastellen) {
		return betrag == null ? null : Geld.fuerAusgabe(betrag, nachkommastellen);
	}

}
