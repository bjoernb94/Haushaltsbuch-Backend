package de.bochmann.haushaltsbuch.finanzen.buchung.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Ausgleich;
import de.bochmann.haushaltsbuch.finanzen.berechnung.BerechneteBuchungAntwort;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.BuchungKategorieAntwort;
import de.bochmann.haushaltsbuch.finanzen.buchung.BuchungRepository;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsauswertung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungssuche;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungszeile;
import de.bochmann.haushaltsbuch.finanzen.buchung.Kategoriefilter;
import de.bochmann.haushaltsbuch.finanzen.buchung.Kategoriezeile;
import de.bochmann.haushaltsbuch.finanzen.saldo.Kontosalden;
import de.bochmann.haushaltsbuch.kategorien.Kategorien;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Die Buchungen eines Kontos, das der Nutzer sieht, monatsweise (KO-2 bis KO-5, KO-12, ADR 0056), auch nach Kategorie
 * gefiltert (AN-15); lesen darf jeder, der das Konto sieht. Erfassen, ändern und löschen:
 * {@code bearbeitung.BuchungService}.
 */
@Service
class BuchungAnsicht {

	/** Höchstens so viele gespeicherte Buchungen liefert eine Suche, die neuesten. */
	static final int HOECHSTENS_TREFFER = 200;

	private final Bankkonten bankkonten;

	private final BuchungRepository repository;

	private final Kontosalden salden;

	private final Kategorien kategorien;

	/** Für den laufenden Monat (KO-12). */
	private final Clock clock;

	BuchungAnsicht(Bankkonten bankkonten, BuchungRepository repository, Kontosalden salden, Kategorien kategorien,
			Clock clock) {
		this.bankkonten = bankkonten;
		this.repository = repository;
		this.salden = salden;
		this.kategorien = kategorien;
		this.clock = clock;
	}

	/**
	 * Die Buchungen eines sichtbaren Kontos (KO-2 bis KO-5) mit Anfangsbestand und Ausgleichen: ohne Suche ein Monat
	 * ({@link Buchungsliste.Monatswahl#gewaehlt}), mit Suche die neuesten {@value #HOECHSTENS_TREFFER} Treffer; dazu
	 * immer die wählbaren Monate. Ein {@link Kategoriefilter} grenzt beides weiter ein, ohne Anfangsbestand und
	 * Ausgleich (AN-15); {@code alleMonate} liefert die neuesten {@value #HOECHSTENS_TREFFER} offenen aus allen Monaten.
	 *
	 * @param alleMonate nur mit dem Filter auf die offenen und ohne Suche, das prüft der Controller
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht
	 */
	@Transactional(readOnly = true)
	BuchungslisteAntwort auflisten(UUID bankkontoId, @Nullable YearMonth monat, Buchungssuche suche,
			@Nullable Kategoriefilter filter, boolean alleMonate, UUID nutzerId) {
		Kontobezug konto = bankkonten.sichtbares(bankkontoId, nutzerId);
		List<Buchungszeile> zeilen = repository.findZeilen(List.of(konto.id()));
		Kontowerte werte = Buchungsauswertung.werte(zeilen, salden.salden(konto.id()));
		KontostandAm anfangsbestand = werte.anfangsbestand();
		List<LocalDate> tage = new ArrayList<>(zeilen.stream().map(Buchungszeile::datum).toList());
		if (anfangsbestand != null) {
			tage.add(anfangsbestand.datum());
		}
		werte.ausgleiche().forEach(ausgleich -> tage.add(ausgleich.datum()));
		Buchungsliste.Monatswahl wahl = Buchungsliste.monatswahl(tage, YearMonth.now(clock));
		List<Kategoriezeile> kategoriezeilen = repository.findKategoriezeilen(konto.id());
		BuchungslisteAntwort.Kategorienstand stand = Buchungsliste.kategorienstand(kategoriezeilen);
		if (filter != null) {
			wahl = wahl.nurMitTreffern(kategoriezeilen.stream()
					.filter(zeile -> filter.passt(zeile.kategorieId()))
					.map(Kategoriezeile::datum)
					.toList());
		}
		if (alleMonate) {
			return treffer(repository.findOffene(konto.id(), Limit.of(HOECHSTENS_TREFFER + 1)), werte, konto,
					berechnet -> false, wahl, stand);
		}
		if (suche.aktiv()) {
			return treffer(repository.findTreffer(konto.id(), suche, filter, Limit.of(HOECHSTENS_TREFFER + 1)), werte,
					konto, berechnet -> filter == null && suche.passt(berechnet), wahl, stand);
		}
		YearMonth gewaehlt = wahl.gewaehlt(monat);
		if (gewaehlt == null) {
			return new BuchungslisteAntwort(konto.waehrung(), List.of(), wahl, false, stand);
		}
		List<Buchung> gespeicherte = repository.findImZeitraum(konto.id(), gewaehlt.atDay(1), gewaehlt.atEndOfMonth());
		List<MonatsbuchungAntwort> buchungen = buchungen(gespeicherte, werte, konto,
				berechnet -> YearMonth.from(berechnet.datum()).equals(gewaehlt));
		Set<UUID> treffer = gespeicherte.stream()
				.filter(buchung -> filter == null || filter.passt(buchung.getKategorieId()))
				.map(Buchung::getId)
				.collect(Collectors.toSet());
		Predicate<MonatsbuchungAntwort> zeigen = filter == null ? buchung -> true
				: buchung -> buchung.id() != null && treffer.contains(buchung.id());
		return new BuchungslisteAntwort(konto.waehrung(),
				List.of(Buchungsliste.monat(gewaehlt, buchungen, zeigen, konto.waehrung())), wahl, false, stand);
	}

	/**
	 * Die ersten {@value #HOECHSTENS_TREFFER} der gespeicherten {@code treffer} nach Monaten, dazu Anfangsbestand und
	 * Ausgleiche, die {@code aufnehmen}. Fehlen ältere Treffer, fehlen auch die berechneten vor dem ältesten gelieferten,
	 * der Anfangsbestand immer.
	 *
	 * @param treffer bis zu {@value #HOECHSTENS_TREFFER} + 1, damit sich weitere erkennen lassen
	 */
	private BuchungslisteAntwort treffer(List<Buchung> treffer, Kontowerte werte, Kontobezug konto,
			Predicate<KontostandAm> aufnehmen, Buchungsliste.Monatswahl wahl,
			BuchungslisteAntwort.Kategorienstand stand) {
		boolean weitereTreffer = treffer.size() > HOECHSTENS_TREFFER;
		List<Buchung> gespeicherte = weitereTreffer ? treffer.subList(0, HOECHSTENS_TREFFER) : treffer;
		LocalDate ab = weitereTreffer ? gespeicherte.getLast().getDatum() : LocalDate.MIN;
		List<MonatsbuchungAntwort> buchungen = buchungen(gespeicherte, werte, konto,
				berechnet -> aufnehmen.test(berechnet) && !berechnet.datum().isBefore(ab));
		return new BuchungslisteAntwort(konto.waehrung(), Buchungsliste.monate(buchungen, konto.waehrung()), wahl,
				weitereTreffer, stand);
	}

	/**
	 * Die gespeicherten in ihrer Reihenfolge mit ihren Kategorien (eine Abfrage), dazu Anfangsbestand und Ausgleiche, die
	 * {@code aufnehmen}.
	 */
	private List<MonatsbuchungAntwort> buchungen(List<Buchung> gespeicherte, Kontowerte werte, Kontobezug konto,
			Predicate<KontostandAm> aufnehmen) {
		List<MonatsbuchungAntwort> buchungen = new ArrayList<>();
		Map<UUID, BuchungKategorieAntwort> zugeordnet = BuchungKategorieAntwort.zu(gespeicherte, kategorien);
		gespeicherte.forEach(buchung -> buchungen.add(MonatsbuchungAntwort.aus(buchung, werte.abgedeckteZeitraeume(),
				konto.waehrung(), konto.bearbeitbar(), BuchungKategorieAntwort.von(buchung, zugeordnet))));
		KontostandAm anfangsbestand = werte.anfangsbestand();
		if (anfangsbestand != null && aufnehmen.test(anfangsbestand)) {
			buchungen.add(MonatsbuchungAntwort.anfangsbestand(anfangsbestand,
					BerechneteBuchungAntwort.aus(Objects.requireNonNull(werte.anfangsbestandHerleitung()),
							konto.waehrung()),
					konto.waehrung()));
		}
		for (Ausgleich ausgleich : werte.ausgleiche()) {
			if (aufnehmen.test(alsKontostand(ausgleich))) {
				buchungen.add(MonatsbuchungAntwort.ausgleich(ausgleich, konto.waehrung()));
			}
		}
		return buchungen;
	}

	/** Ein Ausgleich mit Tag und Betrag, wie die Suche ihn vergleicht. */
	private static KontostandAm alsKontostand(Ausgleich ausgleich) {
		return new KontostandAm(ausgleich.datum(), ausgleich.betrag());
	}

}
