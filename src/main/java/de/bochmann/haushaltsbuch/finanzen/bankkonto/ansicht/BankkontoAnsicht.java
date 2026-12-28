package de.bochmann.haushaltsbuch.finanzen.bankkonto.ansicht;

import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.finanzen.bank.Bank;
import de.bochmann.haushaltsbuch.finanzen.bank.BankAntwort;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonto;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.SichtbareBankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Buchungsabfrage;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importabfrage;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importstand;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoauswertung;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Kontoinhalt;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.kennzahlen.Finanzuebersicht;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.kennzahlen.Umrechnung;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Kurs;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Wechselkurse;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Bankkonten zum Ansehen: die Liste der Finanzübersicht, ihre Kennzahlen und ein Konto mit allem, was „Konto
 * bearbeiten“ braucht. Was das Konto enthält (Buchungen, Importe), fragt sie über {@code inhalt} ab; sichtbar ist,
 * was {@link SichtbareBankkonten} liefert. Beträge in der Haushaltswährung rechnet sie mit dem heutigen Kurs der EZB
 * um ({@link Umrechnung}), „heute“ aus der {@link Clock}.
 */
@Service
public class BankkontoAnsicht {

	private static final Comparator<Bankkonto> BANKKONTEN = Comparator
			.comparing(Bankkonto::getName, Bank.NAMEN)
			.thenComparing(Bankkonto::getId);

	private final SichtbareBankkonten sichtbare;

	private final Buchungsabfrage buchungen;

	private final Importabfrage importe;

	private final Inhabervornamen inhabervornamen;

	private final HaushaltKontext haushaltKontext;

	private final Wechselkurse wechselkurse;

	private final Clock clock;

	BankkontoAnsicht(SichtbareBankkonten sichtbare, Buchungsabfrage buchungen, Importabfrage importe,
			Inhabervornamen inhabervornamen, HaushaltKontext haushaltKontext, Wechselkurse wechselkurse, Clock clock) {
		this.sichtbare = sichtbare;
		this.buchungen = buchungen;
		this.importe = importe;
		this.inhabervornamen = inhabervornamen;
		this.haushaltKontext = haushaltKontext;
		this.wechselkurse = wechselkurse;
		this.clock = clock;
	}

	/**
	 * Die sichtbaren Konten je Bank, Banken alphabetisch (FÜ-1), darin die Konten nach Name, je Bank die
	 * Zwischensumme (FÜ-4).
	 *
	 * @throws KeycloakNichtErreichbarException wie bei {@link Inhabervornamen#anderer}
	 */
	@Transactional(readOnly = true)
	List<BankMitBankkontenAntwort> jeBank(UUID nutzerId) {
		Stichtag stichtag = stichtag();
		List<Bankkonto> bankkonten = sortiert(sichtbare.alle(nutzerId));
		List<UUID> ids = bankkonten.stream().map(Bankkonto::getId).toList();
		Map<UUID, Kontoauswertung> auswertungen = buchungen.auswerten(ids);
		Map<UUID, Importstand> importstaende = importe.stand(ids);
		Map<UUID, String> vornamen = inhabervornamen.anderer(bankkonten, nutzerId);
		Map<String, Bank> banken = new LinkedHashMap<>();
		Map<String, List<Finanzuebersicht.Eintrag<BankkontoAntwort>>> jeBank = new LinkedHashMap<>();
		for (Bankkonto bankkonto : bankkonten) {
			Kontoauswertung auswertung = auswertungen.getOrDefault(bankkonto.getId(), Kontoauswertung.LEER);
			Bank bank = bankkonto.bank();
			banken.putIfAbsent(bank.gruppe(), bank);
			jeBank.computeIfAbsent(bank.gruppe(), gruppe -> new ArrayList<>()).add(eintrag(bankkonto, auswertung,
					stichtag, BankkontoAntwort.aus(bankkonto, auswertung,
							importstaende.getOrDefault(bankkonto.getId(), Importstand.LEER), nutzerId, vornamen,
							umgerechnet(bankkonto, auswertung, stichtag), tageOhneNeuenAuszug(bankkonto, auswertung,
									stichtag))));
		}
		return banken.entrySet().stream()
				.sorted(Map.Entry.comparingByValue(Bank.ALPHABETISCH))
				.map(eintrag -> {
					var konten = jeBank.get(eintrag.getKey());
					return new BankMitBankkontenAntwort(BankAntwort.aus(eintrag.getValue()),
							Finanzuebersicht.zwischensumme(konten, stichtag.umrechnung()),
							konten.stream().map(Finanzuebersicht.Eintrag::konto).toList());
				})
				.toList();
	}

	/**
	 * Die Kennzahlen über alle sichtbaren Konten für den Kopf der Finanzübersicht und die Kachel der Startseite (FÜ-3,
	 * ST-1, ST-2). Braucht keine Vornamen und damit kein Keycloak.
	 */
	@Transactional(readOnly = true)
	FinanzuebersichtAntwort uebersicht(UUID nutzerId) {
		Stichtag stichtag = stichtag();
		List<Bankkonto> bankkonten = sortiert(sichtbare.alle(nutzerId));
		Map<UUID, Kontoauswertung> auswertungen = buchungen.auswerten(bankkonten.stream().map(Bankkonto::getId)
				.toList());
		List<Finanzuebersicht.Eintrag<Bankkonto>> eintraege = bankkonten.stream()
				.map(bankkonto -> eintrag(bankkonto, auswertungen.getOrDefault(bankkonto.getId(),
						Kontoauswertung.LEER), stichtag, bankkonto))
				.toList();
		return FinanzuebersichtAntwort.aus(Finanzuebersicht.aus(eintraege, stichtag.umrechnung()),
				stichtag.umrechnung());
	}

	/**
	 * @throws NichtGefundenException wie bei {@link SichtbareBankkonten#eines}
	 * @throws KeycloakNichtErreichbarException wie bei {@link Inhabervornamen#anderer}
	 */
	@Transactional(readOnly = true)
	BankkontoDetailsAntwort abrufen(UUID id, UUID nutzerId) {
		return details(sichtbare.eines(id, nutzerId), nutzerId);
	}

	/** Das Konto mit allem, was „Konto bearbeiten“ braucht; liest Buchungen und Importe neu. */
	public BankkontoDetailsAntwort details(Bankkonto bankkonto, UUID nutzerId) {
		return details(bankkonto, auswertung(bankkonto), importstand(bankkonto), nutzerId,
				inhabervornamen.anderer(List.of(bankkonto), nutzerId));
	}

	/**
	 * Wie {@link #details(Bankkonto, UUID)} mit schon gelesenen Buchungen und Importen.
	 *
	 * @param vornamen wie bei {@link BankkontoAntwort#aus}
	 */
	public BankkontoDetailsAntwort details(Bankkonto bankkonto, Kontoauswertung auswertung, Importstand importstand,
			UUID nutzerId, Map<UUID, String> vornamen) {
		Stichtag stichtag = stichtag();
		return BankkontoDetailsAntwort.aus(bankkonto, auswertung, importstand, Kontoinhalt.aus(auswertung, importstand),
				nutzerId, vornamen, umgerechnet(bankkonto, auswertung, stichtag),
				tageOhneNeuenAuszug(bankkonto, auswertung, stichtag));
	}

	/** Was die Buchungen des Kontos ergeben. */
	public Kontoauswertung auswertung(Bankkonto bankkonto) {
		return buchungen.auswerten(List.of(bankkonto.getId())).getOrDefault(bankkonto.getId(), Kontoauswertung.LEER);
	}

	/** Offener Import und Anzahl der Importe des Kontos. */
	public Importstand importstand(Bankkonto bankkonto) {
		return importe.stand(List.of(bankkonto.getId())).getOrDefault(bankkonto.getId(), Importstand.LEER);
	}

	/** Heute und die Umrechnung in die Haushaltswährung; eine je Anfrage. */
	private record Stichtag(LocalDate heute, Umrechnung umrechnung) {
	}

	private Stichtag stichtag() {
		LocalDate heute = LocalDate.now(clock);
		Waehrung haushaltswaehrung = haushaltKontext.waehrung();
		// Je Währung eine Abfrage, erst wenn ein Konto in ihr umgerechnet wird.
		Map<Waehrung, Optional<Kurs>> kurse = new EnumMap<>(Waehrung.class);
		return new Stichtag(heute, new Umrechnung(haushaltswaehrung, waehrung -> kurse.computeIfAbsent(waehrung,
				quelle -> wechselkurse.kurs(quelle, haushaltswaehrung, heute))));
	}

	/** Nach Name, damit Liste, Kennzahlen und Startseite dieselbe Reihenfolge als Grundlage haben. */
	private static List<Bankkonto> sortiert(List<Bankkonto> bankkonten) {
		return bankkonten.stream().sorted(BANKKONTEN).toList();
	}

	private static <T> Finanzuebersicht.Eintrag<T> eintrag(Bankkonto bankkonto, Kontoauswertung auswertung,
			Stichtag stichtag, T konto) {
		return Finanzuebersicht.Eintrag.aus(konto, bankkonto.getName(), bankkonto.getKontotyp(),
				bankkonto.getWaehrung(), auswertung, tageOhneNeuenAuszug(bankkonto, auswertung, stichtag),
				stichtag.umrechnung());
	}

	private static @Nullable Betrag umgerechnet(Bankkonto bankkonto, Kontoauswertung auswertung, Stichtag stichtag) {
		var kontostand = auswertung.werte().kontostand();
		return kontostand == null ? null : stichtag.umrechnung().einzeln(bankkonto.getWaehrung(), kontostand);
	}

	private static @Nullable Integer tageOhneNeuenAuszug(Bankkonto bankkonto, Kontoauswertung auswertung,
			Stichtag stichtag) {
		return bankkonto.getKontotyp().tageOhneNeuenAuszug(auswertung.werte().stand(), stichtag.heute());
	}

}
