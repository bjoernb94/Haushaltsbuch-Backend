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
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bankkonten zum Ansehen: die Liste der Finanzübersicht und ein Konto mit allem, was „Konto bearbeiten“ braucht. Was
 * das Konto enthält (Buchungen, Importe), fragt sie über {@code inhalt} ab; sichtbar ist, was
 * {@link SichtbareBankkonten} liefert.
 */
@Service
public class BankkontoAnsicht {

	private static final Comparator<BankkontoAntwort> BANKKONTEN = Comparator
			.comparing(BankkontoAntwort::name, Bank.NAMEN)
			.thenComparing(BankkontoAntwort::id);

	private final SichtbareBankkonten sichtbare;

	private final Buchungsabfrage buchungen;

	private final Importabfrage importe;

	private final Inhabervornamen inhabervornamen;

	BankkontoAnsicht(SichtbareBankkonten sichtbare, Buchungsabfrage buchungen, Importabfrage importe,
			Inhabervornamen inhabervornamen) {
		this.sichtbare = sichtbare;
		this.buchungen = buchungen;
		this.importe = importe;
		this.inhabervornamen = inhabervornamen;
	}

	/**
	 * Die sichtbaren Konten je Bank, Banken alphabetisch (FÜ-1), darin die Konten nach Name.
	 *
	 * @throws KeycloakNichtErreichbarException wie bei {@link Inhabervornamen#anderer}
	 */
	@Transactional(readOnly = true)
	List<BankMitBankkontenAntwort> jeBank(UUID nutzerId) {
		Map<String, List<BankkontoAntwort>> jeBank = new LinkedHashMap<>();
		Map<String, Bank> banken = new LinkedHashMap<>();
		List<Bankkonto> bankkonten = sichtbare.alle(nutzerId);
		List<UUID> ids = bankkonten.stream().map(Bankkonto::getId).toList();
		Map<UUID, Kontoauswertung> auswertungen = buchungen.auswerten(ids);
		Map<UUID, Importstand> importstaende = importe.stand(ids);
		Map<UUID, String> vornamen = inhabervornamen.anderer(bankkonten, nutzerId);
		for (Bankkonto bankkonto : bankkonten) {
			Bank bank = bankkonto.bank();
			banken.putIfAbsent(bank.gruppe(), bank);
			jeBank.computeIfAbsent(bank.gruppe(), gruppe -> new ArrayList<>()).add(BankkontoAntwort.aus(bankkonto,
					auswertungen.getOrDefault(bankkonto.getId(), Kontoauswertung.LEER),
					importstaende.getOrDefault(bankkonto.getId(), Importstand.LEER), nutzerId, vornamen));
		}
		return banken.entrySet().stream()
				.sorted(Map.Entry.comparingByValue(Bank.ALPHABETISCH))
				.map(eintrag -> new BankMitBankkontenAntwort(BankAntwort.aus(eintrag.getValue()),
						jeBank.get(eintrag.getKey()).stream().sorted(BANKKONTEN).toList()))
				.toList();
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
		Kontoauswertung auswertung = auswertung(bankkonto);
		Importstand importstand = importstand(bankkonto);
		return BankkontoDetailsAntwort.aus(bankkonto, auswertung, importstand, Kontoinhalt.aus(auswertung, importstand),
				nutzerId, inhabervornamen.anderer(List.of(bankkonto), nutzerId));
	}

	/** Was die Buchungen des Kontos ergeben. */
	public Kontoauswertung auswertung(Bankkonto bankkonto) {
		return buchungen.auswerten(List.of(bankkonto.getId())).getOrDefault(bankkonto.getId(), Kontoauswertung.LEER);
	}

	/** Offener Import und Anzahl der Importe des Kontos. */
	public Importstand importstand(Bankkonto bankkonto) {
		return importe.stand(List.of(bankkonto.getId())).getOrDefault(bankkonto.getId(), Importstand.LEER);
	}

}
