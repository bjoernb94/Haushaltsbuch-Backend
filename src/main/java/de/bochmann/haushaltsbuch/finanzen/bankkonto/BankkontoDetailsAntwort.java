package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Ein einzelnes Bankkonto für Kontoseite und „Konto bearbeiten“: alle Felder der {@link BankkontoAntwort}, dazu was
 * nur hier gebraucht wird ({@code waehrungAenderbar}, {@code ibanAenderbar}, {@code anzahlBuchungen}). Ein eigenes
 * Schema, damit die Liste diese Zählungen nicht je Konto braucht; die Feldliste muss am Anfang mit
 * {@link BankkontoAntwort} übereinstimmen. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Bankkonto
 * abrufen“.
 */
record BankkontoDetailsAntwort(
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
		int buchungenVonHand,
		boolean waehrungAenderbar,
		boolean ibanAenderbar,
		long anzahlBuchungen) {

	static BankkontoDetailsAntwort aus(Bankkonto bankkonto, Kontoinhalt inhalt) {
		var konto = BankkontoAntwort.aus(bankkonto);
		return new BankkontoDetailsAntwort(konto.id(), konto.version(), konto.bank(), konto.name(), konto.kontotyp(),
				konto.waehrung(), konto.iban(), konto.zinssatz(), konto.inhaberId(), konto.sichtbarFuerHaushalt(),
				konto.kontostand(), konto.stand(), konto.buchungenVonHand(), inhalt.waehrungAenderbar(),
				inhalt.ibanAenderbar(), inhalt.anzahlBuchungen());
	}

}
