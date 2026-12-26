package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.buchung.BekannterKontostand;
import de.bochmann.haushaltsbuch.finanzen.buchung.BekannterKontostandRepository;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.BuchungRepository;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsauswertung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungssuche;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungszeile;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Die Buchungen eines Kontos, das der Nutzer sieht, nach Monaten (KO-2 bis KO-5, ADR 0047); lesen darf jeder, der das
 * Konto sieht. Erfassen, ändern und löschen: {@code bearbeitung.BuchungService}.
 */
@Service
class BuchungAnsicht {

	private final Bankkonten bankkonten;

	private final BuchungRepository repository;

	private final BekannterKontostandRepository kontostaende;

	BuchungAnsicht(Bankkonten bankkonten, BuchungRepository repository, BekannterKontostandRepository kontostaende) {
		this.bankkonten = bankkonten;
		this.repository = repository;
		this.kontostaende = kontostaende;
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

}
