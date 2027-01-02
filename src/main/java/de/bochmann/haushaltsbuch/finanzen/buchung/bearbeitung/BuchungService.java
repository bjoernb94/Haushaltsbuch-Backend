package de.bochmann.haushaltsbuch.finanzen.buchung.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.BuchungKategorieAntwort;
import de.bochmann.haushaltsbuch.finanzen.buchung.BuchungRepository;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsangaben;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsauswertung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungszeile;
import de.bochmann.haushaltsbuch.finanzen.saldo.Kontosalden;
import de.bochmann.haushaltsbuch.finanzen.saldo.Salden;
import de.bochmann.haushaltsbuch.kategorien.Kategorien;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Buchungen von Hand erfassen, ändern und löschen (BE, BU), Namen von Buchungen aus Auszügen ändern (BU-4) und die
 * Kategorie jeder Buchung (AN-11). Auflisten: {@code ansicht.BuchungAnsicht}.
 * Zugriff wie beim Ändern des Kontos ({@code finanzen.bankkonto.Bankkonten}, HK-2); jede Änderung sperrt die Zeile des
 * Kontos und erhöht seinen Buchungsstand, außer sie ändert nur die Kategorie.
 * <p>
 * Ob das Datum passt, hängt an „heute“ und an den anderen Buchungen; das ist deshalb keine Aggregatregel, sondern eine
 * Prüfung hier. Ebenso die Nachkommastellen, weil die Währung am Konto steht.
 */
@Service
class BuchungService {

	static final String DATUM_IN_ZUKUNFT = "DatumInZukunft";

	static final String VOR_ERSTEM_BUCHUNGSTAG = "VorErstemBuchungstag";

	static final String NICHT_AENDERBAR = "NichtAenderbar";

	static final String UNBEKANNT = "Unbekannt";

	private final Bankkonten bankkonten;

	private final BuchungRepository repository;

	private final Kontosalden salden;

	private final Kategorien kategorien;

	private final Clock clock;

	BuchungService(Bankkonten bankkonten, BuchungRepository repository, Kontosalden salden, Kategorien kategorien,
			Clock clock) {
		this.bankkonten = bankkonten;
		this.repository = repository;
		this.salden = salden;
		this.kategorien = kategorien;
		this.clock = clock;
	}

	/**
	 * Erfasst eine Buchung von Hand. Ohne Saldo ist {@code kontostandDavor} Pflicht und wird zum Saldo am Tag vor der
	 * Buchung (BE-6), sonst nicht erlaubt. Mit {@code kategorieId} ist die Kategorie von Hand gesetzt, ohne bleibt die
	 * Buchung offen.
	 *
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht
	 * @throws NurFuerInhaberException bei einem sichtbaren eigenen Konto eines anderen Mitglieds
	 * @throws UngueltigeEingabeException siehe {@link #datumPruefen} und {@code docs/api/finanzen.md}
	 */
	@Transactional
	BuchungAntwort anlegen(UUID bankkontoId, BuchungAnfrage anfrage, UUID nutzerId) {
		Kontobezug konto = bankkonten.zumBuchen(bankkontoId, nutzerId);
		boolean bekannt = salden.vorhanden(konto.id());
		var angaben = anfrage.angaben();
		BigDecimal kontostandDavor = Dezimalzahlen.wert(anfrage.kontostandDavor());
		List<Verstoss> verstoesse = new ArrayList<>();
		pruefen(angaben, konto, werte(konto), verstoesse);
		if (bekannt && kontostandDavor != null) {
			verstoesse.add(new Verstoss("kontostandDavor", NICHT_AENDERBAR));
		}
		else if (!bekannt && kontostandDavor == null) {
			verstoesse.add(new Verstoss("kontostandDavor", "NotNull"));
		}
		Nachkommastellen.pruefe("kontostandDavor", kontostandDavor, konto.waehrung(), verstoesse);
		kategoriePruefen(anfrage.kategorieId(), null, verstoesse);
		werfen(verstoesse, konto);
		if (!bekannt) {
			salden.vorErsterBuchungEingeben(konto.id(), angaben.datum().minusDays(1), kontostandDavor);
		}
		Buchung neu = new Buchung(konto.id(), angaben);
		neu.kategorieVonHandSetzen(anfrage.kategorieId());
		Buchung buchung = repository.save(neu);
		bankkonten.buchungsstandErhoehen(konto.id());
		return antwort(buchung, konto);
	}

	/**
	 * Eine Buchung von Hand ändert alle Angaben mit denselben Prüfungen wie beim Erfassen (BU-2). Bei einer aus einem
	 * Auszug ändert sich nur der Name (BU-4); die übrigen Angaben müssen bleiben, wie sie sind. Die Kategorie ändert
	 * sich bei beiden ({@link Buchung#kategorieVonHandSetzen}). Ändert sich nur sie, bleibt der Buchungsstand, damit die
	 * Vorschau eines offenen Imports gültig bleibt; die {@code version} der Buchung steigt.
	 *
	 * @throws NichtGefundenException wenn es die Buchung im Konto nicht gibt oder der Nutzer das Konto nicht sieht
	 * @throws NurFuerInhaberException wie bei {@link #anlegen}
	 * @throws KonfliktException wenn {@code version} veraltet ist
	 * @throws UngueltigeEingabeException wie bei {@link #anlegen}, bei einer Buchung aus einem Auszug
	 *         {@value #NICHT_AENDERBAR} an jeder Angabe außer Name und Kategorie, die sich ändern soll
	 */
	@Transactional
	BuchungAntwort aendern(UUID bankkontoId, UUID id, BuchungAenderung aenderung, UUID nutzerId) {
		Kontobezug konto = bankkonten.zumBuchen(bankkontoId, nutzerId);
		Buchung buchung = buchung(konto, id);
		buchung.versionPruefen(aenderung.version());
		var angaben = aenderung.angaben();
		boolean angabenBleiben = buchung.hatAngaben(angaben);
		List<Verstoss> verstoesse = new ArrayList<>();
		if (buchung.getHerkunft() == Buchungsherkunft.IMPORT) {
			unveraendert(buchung, angaben, verstoesse);
			kategoriePruefen(aenderung.kategorieId(), buchung.getKategorieId(), verstoesse);
			werfen(verstoesse, konto);
			buchung.eigenenNamenSetzen(angaben.name());
		}
		else {
			if (angaben.name() == null) {
				verstoesse.add(new Verstoss("name", "NotNull"));
			}
			pruefen(angaben, konto, werte(konto), verstoesse);
			kategoriePruefen(aenderung.kategorieId(), buchung.getKategorieId(), verstoesse);
			werfen(verstoesse, konto);
			buchung.setzen(angaben);
		}
		buchung.kategorieVonHandSetzen(aenderung.kategorieId());
		if (angabenBleiben) {
			repository.flush();
		}
		else {
			// Schreibt auch die Buchung; danach hat sie ihre neue Version.
			bankkonten.buchungsstandErhoehen(konto.id());
		}
		return antwort(buchung, konto);
	}

	/**
	 * Löscht eine Buchung von Hand (BU-3). War es die letzte, entfällt der Kontostand vor der ersten Buchung; die
	 * nächste Buchung fragt neu (BE-6). Salden aus Auszügen bleiben.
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
			salden.vorErsterBuchungEntfernen(konto.id());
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
		Salden bekannt = salden.salden(konto.id());
		List<Buchungszeile> danach = zeilen.stream().filter(zeile -> !zeile.id().equals(id)).toList();
		Salden bekanntDanach = danach.isEmpty() ? bekannt.ohneBekanntenKontostand() : bekannt;
		BigDecimal vorher = Objects.requireNonNull(Buchungsauswertung.werte(zeilen, bekannt).kontostand());
		BigDecimal nachher = Buchungsauswertung.werte(danach, bekanntDanach).kontostand();
		return new BuchungLoeschvorschauAntwort(new Betrag(vorher, konto.waehrung()),
				nachher == null ? null : new Betrag(nachher, konto.waehrung()));
	}

	/**
	 * Prüft eine Kategorie, die neu an die Buchung kommt, und sperrt sie bis zum Ende der Transaktion (siehe
	 * {@link Kategorien#fuerBuchungZuordnen}); die gespeicherte und {@code null} prüft sie nicht. Feldfehler
	 * {@value #UNBEKANNT} an {@code kategorieId}, wenn die Kategorie unbekannt ist, einem anderen Haushalt gehört, nicht
	 * für Buchungen gilt oder ausgeblendet ist.
	 *
	 * @param bisher die Kategorie, die die Buchung schon hat; {@code null} beim Erfassen und bei einer offenen
	 */
	private void kategoriePruefen(@Nullable UUID id, @Nullable UUID bisher, List<Verstoss> verstoesse) {
		if (id != null && !id.equals(bisher) && kategorien.fuerBuchungZuordnen(id, bisher).isEmpty()) {
			verstoesse.add(new Verstoss("kategorieId", UNBEKANNT));
		}
	}

	private BuchungAntwort antwort(Buchung buchung, Kontobezug konto) {
		return BuchungAntwort.aus(buchung, konto.waehrung(),
				BuchungKategorieAntwort.von(buchung, BuchungKategorieAntwort.zu(List.of(buchung), kategorien)));
	}

	private Kontowerte werte(Kontobezug konto) {
		return Buchungsauswertung.werte(repository.findZeilen(List.of(konto.id())), salden.salden(konto.id()));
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
