package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.finanzen.bank.Bank;
import de.bochmann.haushaltsbuch.finanzen.bank.Banken;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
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

	static final String NICHT_AENDERBAR = "NichtAenderbar";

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
		Bankkontoangaben angaben = angaben(anfrage, nutzerId);
		boolean ibanVergeben = repository.existsByIban(angaben.iban());
		var bankkonto = new Bankkonto(angaben, nutzerId);
		pruefen(bankkonto, ibanVergeben, List.of());
		repository.save(bankkonto);
		return BankkontoAntwort.aus(bankkonto);
	}

	/** @throws NichtGefundenException wie bei {@link SichtbareBankkonten#eines} */
	@Transactional(readOnly = true)
	BankkontoDetailsAntwort abrufen(UUID id, UUID nutzerId) {
		Bankkonto bankkonto = sichtbare.eines(id, nutzerId);
		return BankkontoDetailsAntwort.aus(bankkonto, inhalt(bankkonto));
	}

	/**
	 * Ersetzt alle Angaben mit denselben Prüfungen wie beim Anlegen (KB-1). Eine gesperrte Währung oder IBAN (KB-4,
	 * KB-8, {@link Kontoinhalt}) darf sich nicht ändern. Inhaber und Sichtbarkeit bleiben (#15).
	 *
	 * @throws NichtGefundenException wie bei {@link SichtbareBankkonten#eines}
	 * @throws NurFuerInhaberException wie bei {@link SichtbareBankkonten#bearbeitbares}
	 * @throws KonfliktException wenn {@code version} veraltet ist, also inzwischen jemand anderes geändert hat
	 * @throws UngueltigeEingabeException wie bei {@link #anlegen} und mit {@value #NICHT_AENDERBAR} an einer gesperrten
	 *         Angabe, die sich ändern soll
	 */
	@Transactional
	BankkontoDetailsAntwort aendern(UUID id, BankkontoAenderung aenderung, UUID nutzerId) {
		Bankkonto bankkonto = sichtbare.bearbeitbares(id, nutzerId);
		bankkonto.versionPruefen(aenderung.version());
		Kontoinhalt inhalt = inhalt(bankkonto);
		Bankkontoangaben angaben = angaben(aenderung, nutzerId);
		List<Verstoss> gesperrt = gesperrt(bankkonto, angaben, inhalt);
		// Vor dem Ändern abfragen: Danach schriebe Hibernate die neue IBAN vor der Abfrage, und eine vergebene
		// verletzte die Eindeutigkeit, statt einen Feldfehler zu ergeben.
		boolean ibanVergeben = repository.existsByIbanAndIdNot(angaben.iban(), id);
		try {
			bankkonto.setzen(angaben);
		}
		catch (UngueltigeEingabeException e) {
			if (gesperrt.isEmpty()) {
				throw e;
			}
			throw new UngueltigeEingabeException(Stream.concat(gesperrt.stream(), e.getVerstoesse().stream()).toList(),
					e.getMessage());
		}
		pruefen(bankkonto, ibanVergeben, gesperrt);
		// Hibernate erhöht die Version erst beim Schreiben; die Antwort braucht schon die neue.
		repository.flush();
		return BankkontoDetailsAntwort.aus(bankkonto, inhalt);
	}

	/**
	 * Löscht das Konto endgültig (KB-6), auch mit Buchungen und Importen, auch einem offenen.
	 *
	 * @throws NichtGefundenException wie bei {@link SichtbareBankkonten#eines}, auch wenn es schon gelöscht ist
	 * @throws NurFuerInhaberException wie bei {@link SichtbareBankkonten#bearbeitbares}
	 * @throws KonfliktException wenn {@code version} veraltet ist; dann bleibt das Konto
	 */
	@Transactional
	void loeschen(UUID id, long version, UUID nutzerId) {
		Bankkonto bankkonto = sichtbare.bearbeitbares(id, nutzerId);
		bankkonto.versionPruefen(version);
		repository.delete(bankkonto);
	}

	/** Buchungen und Importe des Kontos; bis es sie gibt, ist jedes leer ({@link Kontoinhalt#LEER}). */
	private static Kontoinhalt inhalt(Bankkonto bankkonto) {
		return Kontoinhalt.LEER;
	}

	/** Gesperrte Angaben, die sich ändern sollen; die IBAN bereinigt verglichen. */
	private static List<Verstoss> gesperrt(Bankkonto bankkonto, Bankkontoangaben angaben, Kontoinhalt inhalt) {
		List<Verstoss> verstoesse = new ArrayList<>();
		if (!inhalt.waehrungAenderbar() && angaben.waehrung() != bankkonto.getWaehrung()) {
			verstoesse.add(new Verstoss("waehrung", NICHT_AENDERBAR));
		}
		if (!inhalt.ibanAenderbar() && !angaben.iban().equals(bankkonto.getIban())) {
			verstoesse.add(new Verstoss("iban", NICHT_AENDERBAR));
		}
		return verstoesse;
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
	private Bankkontoangaben angaben(Bankkontoformular anfrage, UUID nutzerId) {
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
	 * Ob Bank und IBAN zusammenpassen, lässt sich nur bei deutschen IBANs prüfen ({@link Banken#zurIban}). Fragt die
	 * Datenbank nicht ab: Das geänderte Konto wäre sonst schon geschrieben.
	 *
	 * @param ibanVergeben ob ein anderes Konto des Haushalts die IBAN schon hat
	 * @param vorher Verstöße, die der Aufrufer schon gefunden hat; sie kommen mit in die Antwort. Steht darunter einer an
	 *        {@code iban}, entfallen die übrigen Prüfungen der IBAN
	 */
	private static void pruefen(Bankkonto bankkonto, boolean ibanVergeben, List<Verstoss> vorher) {
		List<Verstoss> verstoesse = new ArrayList<>(vorher);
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
		boolean ibanGesperrt = vorher.stream().anyMatch(verstoss -> verstoss.feld().equals("iban"));
		if (ibanVergeben && !ibanGesperrt) {
			verstoesse.add(new Verstoss("iban", IBAN_VERGEBEN));
		}
		else if (!ibanGesperrt) {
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
