package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.finanzen.bank.Bank;
import de.bochmann.haushaltsbuch.finanzen.bank.Banken;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Bankkonten des aktuellen Haushalts, die der Nutzer sehen darf ({@link SichtbareBankkonten}); die Trennung der
 * Haushalte übernimmt {@code FachEntity}.
 */
@Service
class BankkontoService {

	static final String UNBEKANNT = "Unbekannt";

	static final String BANK_IN_AUSWAHL = "BankInAuswahl";

	static final String IBAN_VERGEBEN = "IbanVergeben";

	static final String IBAN_ANDERER_BANK = "IbanAndererBank";

	static final String IBAN_NICHT_VON_BANK = "IbanNichtVonBank";

	/** Ohne Groß-/Kleinschreibung und Akzente, „Ärzte“ also bei A; {@code compare} ist synchronisiert. */
	private static final Collator ALPHABETISCH = Collator.getInstance(Locale.GERMAN);

	static {
		ALPHABETISCH.setStrength(Collator.PRIMARY);
	}

	private static final Comparator<Bank> BANKEN = Comparator.comparing(Bank::name, ALPHABETISCH);

	private static final Comparator<BankkontoAntwort> BANKKONTEN = Comparator
			.comparing(BankkontoAntwort::name, ALPHABETISCH)
			.thenComparing(BankkontoAntwort::id);

	private final SichtbareBankkonten sichtbare;

	private final BankkontoRepository repository;

	BankkontoService(SichtbareBankkonten sichtbare, BankkontoRepository repository) {
		this.sichtbare = sichtbare;
		this.repository = repository;
	}

	/**
	 * Legt ein eigenes, privates Konto des Nutzers an (KA-7).
	 *
	 * @throws UngueltigeEingabeException bei Verstößen gegen die {@link Bankkontoregeln}, sonst wenn die Bank oder die
	 *         IBAN nicht passt, siehe {@link #pruefen}
	 */
	@Transactional
	BankkontoAntwort anlegen(BankkontoAnfrage anfrage, UUID nutzerId) {
		var bankkonto = new Bankkonto(angaben(anfrage, nutzerId), nutzerId);
		pruefen(bankkonto);
		repository.save(bankkonto);
		return BankkontoAntwort.aus(bankkonto);
	}

	/** @throws NichtGefundenException wie bei {@link SichtbareBankkonten#eines} */
	@Transactional(readOnly = true)
	BankkontoAntwort abrufen(UUID id, UUID nutzerId) {
		return BankkontoAntwort.aus(sichtbare.eines(id, nutzerId));
	}

	/** Die sichtbaren Konten je Bank, Banken alphabetisch (FÜ-1), darin die Konten nach Name. */
	@Transactional(readOnly = true)
	List<BankMitBankkontenAntwort> jeBank(UUID nutzerId) {
		Map<String, List<BankkontoAntwort>> jeBank = new LinkedHashMap<>();
		Map<String, Bank> banken = new LinkedHashMap<>();
		for (Bankkonto bankkonto : sichtbare.alle(nutzerId)) {
			Bank bank = bankkonto.bank();
			banken.putIfAbsent(gruppe(bank), bank);
			jeBank.computeIfAbsent(gruppe(bank), schluessel -> new ArrayList<>()).add(BankkontoAntwort.aus(bankkonto));
		}
		return banken.entrySet().stream()
				.sorted(Map.Entry.comparingByValue(BANKEN))
				.map(eintrag -> new BankMitBankkontenAntwort(BankAntwort.aus(eintrag.getValue()),
						jeBank.get(eintrag.getKey()).stream().sorted(BANKKONTEN).toList()))
				.toList();
	}

	/** Die bekannten Banken in der Reihenfolge des Katalogs, dann die anderen aus sichtbaren Konten (KA-3). */
	@Transactional(readOnly = true)
	List<BankAntwort> banken(UUID nutzerId) {
		Map<String, Bank> andere = new LinkedHashMap<>();
		sichtbare.andereBanken(nutzerId).forEach(name -> andere.putIfAbsent(gruppe(Bank.andere(name)),
				Bank.andere(name)));
		return Stream.concat(Banken.bekannte().stream(), andere.values().stream().sorted(BANKEN))
				.map(BankAntwort::aus)
				.toList();
	}

	/**
	 * Bereinigt die Angaben: IBAN ohne Leerzeichen in Großbuchstaben; eine andere Bank, die es in einem sichtbaren
	 * Konto schon in anderer Schreibweise gibt, bekommt deren Schreibweise, damit sie eine Gruppe bleibt.
	 */
	private Bankkontoangaben angaben(BankkontoAnfrage anfrage, UUID nutzerId) {
		String bankName = anfrage.bankName();
		if (bankName != null) {
			String gesucht = gruppe(Bank.andere(bankName));
			bankName = sichtbare.andereBanken(nutzerId).stream()
					.filter(vorhanden -> gruppe(Bank.andere(vorhanden)).equals(gesucht))
					.sorted()
					.findFirst()
					.orElse(bankName);
		}
		return new Bankkontoangaben(anfrage.bankSchluessel(), bankName, anfrage.name(), anfrage.kontotyp(),
				Waehrung.aus(anfrage.waehrung()), Ibans.bereinigt(anfrage.iban()),
				Dezimalzahlen.wert(anfrage.zinssatz()));
	}

	/**
	 * Was den Bankkatalog und die anderen Konten des Haushalts braucht (KA-3, KA-10, KA-12), alle Verstöße auf einmal.
	 * Ob Bank und IBAN zusammenpassen, lässt sich nur bei deutschen IBANs prüfen ({@link Banken#zurIban}).
	 */
	private void pruefen(Bankkonto bankkonto) {
		List<Verstoss> verstoesse = new ArrayList<>();
		Optional<Bank> gewaehlt = Optional.empty();
		if (bankkonto.getBankSchluessel() != null) {
			gewaehlt = Banken.mitSchluessel(bankkonto.getBankSchluessel());
			if (gewaehlt.isEmpty()) {
				verstoesse.add(new Verstoss("bankSchluessel", UNBEKANNT));
			}
		}
		else {
			Optional<Bank> bekannte = Banken.mitName(bankkonto.getBankName());
			bekannte.ifPresent(bank -> verstoesse.add(
					new Verstoss("bankName", BANK_IN_AUSWAHL, Map.of("bank", bank.name()))));
			gewaehlt = bekannte.isPresent() ? Optional.empty() : Optional.of(bankkonto.bank());
		}
		String iban = bankkonto.getIban();
		if (repository.existsByIban(iban)) {
			verstoesse.add(new Verstoss("iban", IBAN_VERGEBEN));
		}
		else {
			gewaehlt.flatMap(bank -> ibanPasstNicht(bank, iban)).ifPresent(verstoesse::add);
		}
		if (!verstoesse.isEmpty()) {
			// Nur Felder und Codes, keine Werte: Die Meldung landet womöglich im Log.
			throw new UngueltigeEingabeException(verstoesse, "Bank account does not fit its bank or household: %s"
					.formatted(verstoesse.stream().map(verstoss -> verstoss.feld() + " " + verstoss.code()).toList()));
		}
	}

	private static Optional<Verstoss> ibanPasstNicht(Bank gewaehlt, String iban) {
		if (!iban.startsWith("DE")) {
			return Optional.empty();
		}
		Optional<Bank> zurIban = Banken.zurIban(iban);
		if (zurIban.isPresent() && !zurIban.get().equals(gewaehlt)) {
			return Optional.of(new Verstoss("iban", IBAN_ANDERER_BANK, Map.of("bank", zurIban.get().name())));
		}
		if (zurIban.isEmpty() && gewaehlt.bekannt()) {
			return Optional.of(new Verstoss("iban", IBAN_NICHT_VON_BANK, Map.of("bank", gewaehlt.name())));
		}
		return Optional.empty();
	}

	/** Bekannte Banken nach Schlüssel, andere nach Name ohne Groß- und Kleinschreibung. */
	private static String gruppe(Bank bank) {
		return bank.bekannt() ? "katalog:" + bank.schluessel() : "name:" + bank.name().toLowerCase(Locale.GERMAN);
	}

}
