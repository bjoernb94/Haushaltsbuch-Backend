package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Nachkommastellen;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Buchungen auflisten (KO-2 bis KO-5), von Hand erfassen, ändern und löschen (BE, BU) und den Namen von Buchungen aus
 * Auszügen ändern (BU-4).
 * Zugriff wie beim Ändern des Kontos ({@code finanzen.bankkonto.Bankkonten}); jede Änderung sperrt die Zeile des Kontos
 * und erhöht seinen Buchungsstand.
 * <p>
 * Ob das Datum passt, hängt an „heute“ und an den anderen Buchungen; das ist deshalb keine Aggregatregel, sondern eine
 * Prüfung hier. Ebenso die Nachkommastellen, weil die Währung am Konto steht.
 */
@Service
class BuchungService {

	static final String DATUM_IN_ZUKUNFT = "DatumInZukunft";

	static final String VOR_ERSTEM_BUCHUNGSTAG = "VorErstemBuchungstag";

	static final String NICHT_AENDERBAR = "NichtAenderbar";

	private final Bankkonten bankkonten;

	private final BuchungRepository repository;

	private final BekannterKontostandRepository kontostaende;

	private final Clock clock;

	BuchungService(Bankkonten bankkonten, BuchungRepository repository, BekannterKontostandRepository kontostaende,
			Clock clock) {
		this.bankkonten = bankkonten;
		this.repository = repository;
		this.kontostaende = kontostaende;
		this.clock = clock;
	}

	/**
	 * Erfasst eine Buchung von Hand. Ohne bekannten Kontostand ist {@code kontostandDavor} Pflicht und wird zum
	 * bekannten Kontostand am Tag vor der Buchung (BE-6), sonst nicht erlaubt.
	 *
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht
	 * @throws NurFuerInhaberException bei einem sichtbaren eigenen Konto eines anderen Mitglieds
	 * @throws UngueltigeEingabeException siehe {@link #datumPruefen} und {@code docs/api/finanzen.md}
	 */
	@Transactional
	BuchungAntwort anlegen(UUID bankkontoId, BuchungAnfrage anfrage, UUID nutzerId) {
		Kontobezug konto = bankkonten.zumBuchen(bankkontoId, nutzerId);
		Optional<BekannterKontostand> bekannt = kontostaende.findByBankkontoId(konto.id());
		var angaben = Buchungsangaben.aus(anfrage);
		BigDecimal kontostandDavor = Dezimalzahlen.wert(anfrage.kontostandDavor());
		List<Verstoss> verstoesse = new ArrayList<>();
		pruefen(angaben, konto, werte(konto, bekannt), verstoesse);
		if (bekannt.isPresent() && kontostandDavor != null) {
			verstoesse.add(new Verstoss("kontostandDavor", NICHT_AENDERBAR));
		}
		else if (bekannt.isEmpty() && kontostandDavor == null) {
			verstoesse.add(new Verstoss("kontostandDavor", "NotNull"));
		}
		Nachkommastellen.pruefe("kontostandDavor", kontostandDavor, konto.waehrung(), verstoesse);
		werfen(verstoesse, konto);
		if (bekannt.isEmpty()) {
			kontostaende.save(BekannterKontostand.eingegeben(konto.id(), angaben.datum().minusDays(1),
					kontostandDavor));
		}
		Buchung buchung = repository.save(new Buchung(konto.id(), angaben));
		bankkonten.buchungsstandErhoehen(konto.id());
		return BuchungAntwort.aus(buchung, konto.waehrung());
	}

	/**
	 * Eine Buchung von Hand ändert alle Angaben mit denselben Prüfungen wie beim Erfassen (BU-2). Bei einer aus einem
	 * Auszug ändert sich nur der Name (BU-4); die übrigen Angaben müssen bleiben, wie sie sind.
	 *
	 * @throws NichtGefundenException wenn es die Buchung im Konto nicht gibt oder der Nutzer das Konto nicht sieht
	 * @throws NurFuerInhaberException wie bei {@link #anlegen}
	 * @throws KonfliktException wenn {@code version} veraltet ist
	 * @throws UngueltigeEingabeException wie bei {@link #anlegen}, bei einer Buchung aus einem Auszug
	 *         {@value #NICHT_AENDERBAR} an jeder Angabe außer dem Namen, die sich ändern soll
	 */
	@Transactional
	BuchungAntwort aendern(UUID bankkontoId, UUID id, BuchungAenderung aenderung, UUID nutzerId) {
		Kontobezug konto = bankkonten.zumBuchen(bankkontoId, nutzerId);
		Buchung buchung = buchung(konto, id);
		buchung.versionPruefen(aenderung.version());
		var angaben = Buchungsangaben.aus(aenderung);
		List<Verstoss> verstoesse = new ArrayList<>();
		if (buchung.getHerkunft() == Buchungsherkunft.IMPORT) {
			unveraendert(buchung, angaben, verstoesse);
			werfen(verstoesse, konto);
			buchung.eigenenNamenSetzen(angaben.name());
		}
		else {
			if (angaben.name() == null) {
				verstoesse.add(new Verstoss("name", "NotNull"));
			}
			pruefen(angaben, konto, werte(konto, kontostaende.findByBankkontoId(konto.id())), verstoesse);
			werfen(verstoesse, konto);
			buchung.setzen(angaben);
		}
		// Schreibt auch die Buchung; danach hat sie ihre neue Version.
		bankkonten.buchungsstandErhoehen(konto.id());
		return BuchungAntwort.aus(buchung, konto.waehrung());
	}

	/**
	 * Löscht eine Buchung von Hand (BU-3). War es die letzte und stammt der bekannte Kontostand aus einer Eingabe,
	 * entfällt er; die nächste Buchung fragt neu (BE-6). Kontoauszüge, die ihn behalten, gibt es erst mit dem Import.
	 *
	 * @throws NichtGefundenException wie bei {@link #aendern}
	 * @throws NurFuerInhaberException wie bei {@link #anlegen}
	 * @throws KonfliktException wenn {@code version} veraltet ist; dann bleibt die Buchung
	 * @throws AusKontoauszugException bei einer Buchung aus einem Auszug
	 */
	@Transactional
	void loeschen(UUID bankkontoId, UUID id, long version, UUID nutzerId) {
		Kontobezug konto = bankkonten.zumBuchen(bankkontoId, nutzerId);
		Buchung buchung = vonHand(buchung(konto, id));
		buchung.versionPruefen(version);
		repository.delete(buchung);
		// Die Abfrage schreibt das Löschen vorher (Flush-Modus AUTO).
		if (!repository.existsByBankkontoId(konto.id())) {
			kontostaende.findByBankkontoId(konto.id())
					.filter(BekannterKontostand::isEingegeben)
					.ifPresent(kontostaende::delete);
		}
		bankkonten.buchungsstandErhoehen(konto.id());
	}

	/**
	 * Kontostand vor und nach dem Löschen für die Rückfrage (BU-3), ohne etwas zu ändern. Nach der letzten Buchung gibt
	 * es keinen Kontostand mehr.
	 *
	 * @throws NichtGefundenException wie bei {@link #aendern}
	 * @throws NurFuerInhaberException wie bei {@link #anlegen}
	 * @throws AusKontoauszugException wie bei {@link #loeschen}
	 */
	@Transactional(readOnly = true)
	BuchungLoeschvorschauAntwort loeschvorschau(UUID bankkontoId, UUID id, UUID nutzerId) {
		Kontobezug konto = bankkonten.bearbeitbares(bankkontoId, nutzerId);
		vonHand(buchung(konto, id));
		List<Buchungszeile> zeilen = repository.findZeilen(List.of(konto.id()));
		Optional<BekannterKontostand> bekannt = kontostaende.findByBankkontoId(konto.id());
		List<Buchungszeile> danach = zeilen.stream().filter(zeile -> !zeile.id().equals(id)).toList();
		Optional<BekannterKontostand> bekanntDanach = danach.isEmpty()
				? bekannt.filter(kontostand -> !kontostand.isEingegeben()) : bekannt;
		BigDecimal vorher = Objects.requireNonNull(Buchungsauswertung.werte(zeilen, bekannt).kontostand());
		BigDecimal nachher = Buchungsauswertung.werte(danach, bekanntDanach).kontostand();
		return new BuchungLoeschvorschauAntwort(new Betrag(vorher, konto.waehrung()),
				nachher == null ? null : new Betrag(nachher, konto.waehrung()));
	}

	/**
	 * Die Buchungen eines sichtbaren Kontos nach Monaten (KO-2 bis KO-5), mit Anfangsbestand. Ohne Suche eine Seite ab
	 * {@code monat} ({@link Buchungsliste#seite}), mit Suche alle Treffer.
	 *
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht
	 */
	@Transactional(readOnly = true)
	BuchungslisteAntwort auflisten(UUID bankkontoId, @Nullable YearMonth monat, Buchungssuche suche, UUID nutzerId) {
		Kontobezug konto = bankkonten.sichtbares(bankkontoId, nutzerId);
		List<Buchungszeile> zeilen = repository.findZeilen(List.of(konto.id()));
		Optional<BekannterKontostand> bekannt = kontostaende.findByBankkontoId(konto.id());
		Kontowerte werte = Buchungsauswertung.werte(zeilen, bekannt);
		KontostandAm anfangsbestand = werte.anfangsbestand();
		List<Buchung> gespeicherte;
		boolean mitAnfangsbestand;
		YearMonth naechsterMonat = null;
		if (suche.aktiv()) {
			gespeicherte = repository.findTreffer(konto.id(), suche);
			mitAnfangsbestand = anfangsbestand != null && suche.passt(anfangsbestand);
		}
		else {
			Buchungsliste.Seite seite = Buchungsliste.seite(zeilen.stream().map(Buchungszeile::datum).toList(),
					anfangsbestand == null ? List.of() : List.of(anfangsbestand.datum()), monat);
			if (seite == null) {
				return new BuchungslisteAntwort(konto.waehrung(), List.of(), null);
			}
			gespeicherte = repository.findImZeitraum(konto.id(), seite.von(), seite.bis());
			mitAnfangsbestand = anfangsbestand != null && seite.enthaelt(anfangsbestand.datum());
			naechsterMonat = seite.naechsterMonat();
		}
		List<MonatsbuchungAntwort> buchungen = new ArrayList<>();
		gespeicherte.forEach(buchung -> buchungen.add(MonatsbuchungAntwort.aus(buchung, werte.abgedeckteZeitraeume(),
				konto.waehrung(), konto.bearbeitbar())));
		if (mitAnfangsbestand) {
			buchungen.add(MonatsbuchungAntwort.anfangsbestand(anfangsbestand, berechnung(bekannt.orElseThrow()),
					konto.waehrung()));
		}
		return new BuchungslisteAntwort(konto.waehrung(), Buchungsliste.monate(buchungen, konto.waehrung()),
				naechsterMonat);
	}

	/** Die Datei des ältesten Auszugs kommt mit dem Import (#325). */
	private static BerechneteBuchungAntwort berechnung(BekannterKontostand bekannt) {
		return bekannt.isEingegeben() ? BerechneteBuchungAntwort.ausEingegebenemKontostand()
				: new BerechneteBuchungAntwort(Berechnungsgrund.AELTESTER_AUSZUG, null, null, null, null, null);
	}

	private Kontowerte werte(Kontobezug konto, Optional<BekannterKontostand> bekannt) {
		return Buchungsauswertung.werte(repository.findZeilen(List.of(konto.id())), bekannt);
	}

	private Buchung buchung(Kontobezug konto, UUID id) {
		return repository.findByIdAndBankkontoId(id, konto.id())
				.orElseThrow(() -> new NichtGefundenException("Booking %s not found.".formatted(id)));
	}

	private static Buchung vonHand(Buchung buchung) {
		if (buchung.getHerkunft() != Buchungsherkunft.VON_HAND) {
			throw new AusKontoauszugException("Booking %s is from a statement.".formatted(buchung.getId()));
		}
		return buchung;
	}

	/** Prüft die Angaben einer Buchung von Hand gegen Konto und „heute“. */
	private void pruefen(Buchungsangaben angaben, Kontobezug konto, Kontowerte werte, List<Verstoss> verstoesse) {
		datumPruefen(angaben.datum(), werte.ersterBuchungstag(), verstoesse);
		Nachkommastellen.pruefe("betrag", angaben.betrag(), konto.waehrung(), verstoesse);
	}

	/**
	 * Nicht nach heute ({@value #DATUM_IN_ZUKUNFT}) und nicht vor dem ersten Buchungstag
	 * ({@value #VOR_ERSTEM_BUCHUNGSTAG} mit {@code ab}): Alles davor steckt schon im Anfangsbestand.
	 */
	private void datumPruefen(LocalDate datum, LocalDate ersterBuchungstag, List<Verstoss> verstoesse) {
		if (datum.isAfter(LocalDate.now(clock))) {
			verstoesse.add(new Verstoss("datum", DATUM_IN_ZUKUNFT));
		}
		else if (ersterBuchungstag != null && datum.isBefore(ersterBuchungstag)) {
			verstoesse.add(new Verstoss("datum", VOR_ERSTEM_BUCHUNGSTAG, Map.of("ab", ersterBuchungstag)));
		}
	}

	/** Bei einer Buchung aus einem Auszug ist nur der Name änderbar (BU-4). */
	private static void unveraendert(Buchung buchung, Buchungsangaben angaben, List<Verstoss> verstoesse) {
		if (angaben.richtung() != buchung.richtung()) {
			verstoesse.add(new Verstoss("richtung", NICHT_AENDERBAR));
		}
		if (angaben.betrag().compareTo(buchung.getBetrag().abs()) != 0) {
			verstoesse.add(new Verstoss("betrag", NICHT_AENDERBAR));
		}
		if (!angaben.datum().equals(buchung.getDatum())) {
			verstoesse.add(new Verstoss("datum", NICHT_AENDERBAR));
		}
		if (!Objects.equals(angaben.verwendungszweck(), buchung.getVerwendungszweck())) {
			verstoesse.add(new Verstoss("verwendungszweck", NICHT_AENDERBAR));
		}
	}

	private static void werfen(List<Verstoss> verstoesse, Kontobezug konto) {
		if (!verstoesse.isEmpty()) {
			// Nur Felder und Codes, keine Werte: Die Meldung landet womöglich im Log.
			throw new UngueltigeEingabeException(verstoesse, "Booking does not fit bank account %s: %s"
					.formatted(konto.id(), verstoesse.stream().map(verstoss -> verstoss.feld() + " " + verstoss.code())
							.toList()));
		}
	}

}
