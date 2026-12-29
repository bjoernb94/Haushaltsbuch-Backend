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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Bankkonten zum Ansehen: die Liste der Finanzübersicht, ihre Kennzahlen und ein Konto mit allem, was „Konto
 * bearbeiten“ braucht. Was das Konto enthält (Buchungen, Importe), fragt sie über {@code inhalt} ab; sichtbar ist,
 * was {@link SichtbareBankkonten} liefert. Beträge in der Haushaltswährung rechnet sie mit dem heutigen Kurs der EZB
 * um ({@link Umrechnung}), „heute“ aus der {@link Clock}.
 * <p>
 * Jede Ansicht hat zwei Schritte: Erst liest sie in einer Lesetransaktion alles aus der Datenbank, danach fragt sie
 * ohne Transaktion Keycloak ({@link Inhabervornamen}) und die EZB ({@link Wechselkurse}) und baut die Antwort. So hält
 * keine Anfrage eine Verbindung aus dem Pool, während sie auf einen der Dienste wartet. Die Konten sind im zweiten
 * Schritt nicht mehr an die Session gebunden; die Antwort braucht nur ihre Spalten.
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

	private final TransactionTemplate lesetransaktion;

	BankkontoAnsicht(SichtbareBankkonten sichtbare, Buchungsabfrage buchungen, Importabfrage importe,
			Inhabervornamen inhabervornamen, HaushaltKontext haushaltKontext, Wechselkurse wechselkurse, Clock clock,
			PlatformTransactionManager transaktionen) {
		this.sichtbare = sichtbare;
		this.buchungen = buchungen;
		this.importe = importe;
		this.inhabervornamen = inhabervornamen;
		this.haushaltKontext = haushaltKontext;
		this.wechselkurse = wechselkurse;
		this.clock = clock;
		this.lesetransaktion = new TransactionTemplate(transaktionen);
		this.lesetransaktion.setReadOnly(true);
	}

	/**
	 * Was die Ansicht eines Kontos aus der Datenbank braucht, gelesen in der Transaktion des Aufrufers. Mit
	 * {@link #details(Kontodaten, UUID)} wird daraus nach der Transaktion die Antwort.
	 *
	 * @param haushaltswaehrung die Währung des Haushalts, in die {@code umgerechnet} umrechnet
	 */
	public record Kontodaten(Bankkonto bankkonto, Kontoauswertung auswertung, Importstand importstand,
			Waehrung haushaltswaehrung) {
	}

	/** Wie {@link Kontodaten}, für alle sichtbaren Konten in der Reihenfolge von {@link #sortiert}. */
	private record Kontenliste(List<Bankkonto> bankkonten, Map<UUID, Kontoauswertung> auswertungen,
			Map<UUID, Importstand> importstaende, Waehrung haushaltswaehrung) {
	}

	/**
	 * Die sichtbaren Konten je Bank, Banken alphabetisch (FÜ-1), darin die Konten nach Name, je Bank die
	 * Zwischensumme (FÜ-4).
	 *
	 * @throws KeycloakNichtErreichbarException wie bei {@link Inhabervornamen#anderer}
	 */
	List<BankMitBankkontenAntwort> jeBank(UUID nutzerId) {
		Kontenliste gelesen = lesen(() -> {
			List<Bankkonto> bankkonten = sortiert(sichtbare.alle(nutzerId));
			List<UUID> ids = bankkonten.stream().map(Bankkonto::getId).toList();
			return new Kontenliste(bankkonten, buchungen.auswerten(ids), importe.stand(ids),
					haushaltKontext.waehrung());
		});
		List<Bankkonto> bankkonten = gelesen.bankkonten();
		Map<UUID, Kontoauswertung> auswertungen = gelesen.auswertungen();
		Map<UUID, Importstand> importstaende = gelesen.importstaende();
		Map<UUID, String> vornamen = inhabervornamen.anderer(bankkonten, nutzerId);
		Stichtag stichtag = stichtag(gelesen.haushaltswaehrung());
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
	FinanzuebersichtAntwort uebersicht(UUID nutzerId) {
		Kontenliste gelesen = lesen(() -> {
			List<Bankkonto> bankkonten = sortiert(sichtbare.alle(nutzerId));
			return new Kontenliste(bankkonten, buchungen.auswerten(bankkonten.stream().map(Bankkonto::getId).toList()),
					Map.of(), haushaltKontext.waehrung());
		});
		Map<UUID, Kontoauswertung> auswertungen = gelesen.auswertungen();
		Stichtag stichtag = stichtag(gelesen.haushaltswaehrung());
		List<Finanzuebersicht.Eintrag<Bankkonto>> eintraege = gelesen.bankkonten().stream()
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
	BankkontoDetailsAntwort abrufen(UUID id, UUID nutzerId) {
		return details(lesen(() -> kontodaten(sichtbare.eines(id, nutzerId))), nutzerId);
	}

	/** Für {@link #details(Kontodaten, UUID)}; liest Buchungen und Importe neu, in der Transaktion des Aufrufers. */
	public Kontodaten kontodaten(Bankkonto bankkonto) {
		return kontodaten(bankkonto, auswertung(bankkonto), importstand(bankkonto));
	}

	/** Wie {@link #kontodaten(Bankkonto)} mit schon gelesenen Buchungen und Importen. */
	public Kontodaten kontodaten(Bankkonto bankkonto, Kontoauswertung auswertung, Importstand importstand) {
		return new Kontodaten(bankkonto, auswertung, importstand, haushaltKontext.waehrung());
	}

	/**
	 * Das Konto mit allem, was „Konto bearbeiten“ braucht. Fragt Keycloak und die EZB, daher nach der Transaktion
	 * aufrufen, in der {@code daten} gelesen wurden.
	 *
	 * @throws KeycloakNichtErreichbarException wie bei {@link Inhabervornamen#anderer}
	 */
	public BankkontoDetailsAntwort details(Kontodaten daten, UUID nutzerId) {
		Bankkonto bankkonto = daten.bankkonto();
		Kontoauswertung auswertung = daten.auswertung();
		Importstand importstand = daten.importstand();
		Map<UUID, String> vornamen = inhabervornamen.anderer(List.of(bankkonto), nutzerId);
		Stichtag stichtag = stichtag(daten.haushaltswaehrung());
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

	/** Der erste Schritt einer Ansicht. */
	private <T> T lesen(Supplier<T> lesen) {
		return Objects.requireNonNull(lesetransaktion.execute(status -> lesen.get()));
	}

	/** Fragt die EZB erst beim Umrechnen, daher nur außerhalb einer Transaktion umrechnen. */
	private Stichtag stichtag(Waehrung haushaltswaehrung) {
		LocalDate heute = LocalDate.now(clock);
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
