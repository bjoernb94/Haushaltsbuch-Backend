package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Kursreihe;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Wechselkurse;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Vertragsberechnung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Kuendigung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.uebersicht.Vertragsuebersicht;
import de.bochmann.haushaltsbuch.vertraege.kategorie.VertragKategorie;
import de.bochmann.haushaltsbuch.vertraege.kategorie.VertragKategorieService;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Wiederaufnahmeregeln;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Verträge des aktuellen Haushalts; die Trennung der Haushalte übernimmt {@code FachEntity}. */
@Service
class VertragService {

	/** Ohne Groß-/Kleinschreibung und Akzente, „Ärzte“ also bei A; {@code compare} ist synchronisiert. */
	private static final Collator NAME = Collator.getInstance(Locale.GERMAN);

	static {
		NAME.setStrength(Collator.PRIMARY);
	}

	/** Nach Dringlichkeit der Kündigung, dann nach dem angezeigten Namen, zuletzt nach ID (fest bei gleichen Namen). */
	private static final Comparator<VertragAntwort> REIHENFOLGE = Comparator
			.comparing((VertragAntwort v) -> v.berechnet().kuendigung(), Kuendigung.NACH_DRINGLICHKEIT)
			.thenComparing(VertragService::anzeigeName, NAME)
			.thenComparing(VertragAntwort::id);

	private final VertragRepository repository;

	private final VertragKategorieService kategorieService;

	private final HaushaltKontext haushaltKontext;

	private final Wechselkurse wechselkurse;

	private final Clock clock;

	VertragService(VertragRepository repository, VertragKategorieService kategorieService,
			HaushaltKontext haushaltKontext, Wechselkurse wechselkurse, Clock clock) {
		this.repository = repository;
		this.kategorieService = kategorieService;
		this.haushaltKontext = haushaltKontext;
		this.wechselkurse = wechselkurse;
		this.clock = clock;
	}

	/**
	 * @throws UngueltigeEingabeException wenn die Kategorie unbekannt ist oder einem anderen Haushalt gehört, und bei
	 *         Verstößen gegen die {@link Vertragsregeln} (Pfade wie in der Anfrage, siehe {@link VertragRegelpfade})
	 */
	@Transactional
	VertragAntwort anlegen(VertragAnfrage anfrage) {
		var kategorie = kategorie(anfrage.kategorieId());
		var berechnung = berechnung();
		var vertrag = new Vertrag();
		try {
			vertrag.setzen(anfrage, kategorie, berechnung);
			repository.save(vertrag);
		}
		catch (UngueltigeEingabeException e) {
			throw VertragRegelpfade.inAnfrage(e, vertrag, anfrage);
		}
		return VertragAntwort.aus(vertrag, berechnung);
	}

	/**
	 * @throws NichtGefundenException wenn es den Vertrag nicht gibt oder er einem anderen Haushalt gehört;
	 *         beides ist bewusst nicht zu unterscheiden
	 */
	@Transactional(readOnly = true)
	VertragAntwort abrufen(UUID id) {
		return VertragAntwort.aus(vertrag(id), berechnung());
	}

	/**
	 * Ersetzt alle Angaben des Vertrags und legt fällige Stufen der Preissteigerung an (siehe {@link Vertrag#setzen}).
	 * Unterbrechungen, deren ID in {@code unterbrechungIds} fehlt, fallen weg; zu den verbleibenden müssen Beginn,
	 * Kündigung und Laufzeitende passen ({@link Vertragsregeln}).
	 *
	 * @throws NichtGefundenException wie bei {@link #abrufen}
	 * @throws KonfliktException wenn {@code version} veraltet ist, also inzwischen jemand anderes geändert hat
	 * @throws UngueltigeEingabeException wie bei {@link #anlegen}, bei einer unbekannten ID in
	 *         {@code unterbrechungIds} und bei Verstößen gegen die {@link Vertragsregeln}, auch in Altdaten
	 */
	@Transactional
	VertragAntwort aendern(UUID id, VertragAenderung aenderung) {
		var vertrag = vertrag(id);
		vertrag.pruefeVersion(aenderung.version());
		var unbekannt = vertrag.unterbrechungenBehalten(aenderung.unterbrechungIds());
		if (!unbekannt.isEmpty()) {
			throw new UngueltigeEingabeException("unterbrechungIds[%d]".formatted(
					aenderung.unterbrechungIds().indexOf(unbekannt.getFirst())), "Unbekannt",
					"Interruption %s not found in contract %s.".formatted(unbekannt.getFirst(), id));
		}
		var kategorie = kategorie(aenderung.kategorieId());
		var berechnung = berechnung();
		try {
			vertrag.setzen(aenderung, kategorie, berechnung);
			// Hibernate erhöht die Version erst beim Schreiben; die Antwort braucht schon die neue.
			repository.flush();
		}
		catch (UngueltigeEingabeException e) {
			throw VertragRegelpfade.inAnfrage(e, vertrag, aenderung);
		}
		return VertragAntwort.aus(vertrag, berechnung);
	}

	/**
	 * Nimmt einen gekündigten oder beendeten Vertrag wieder auf (siehe {@link Vertrag#wiederaufnehmen}).
	 *
	 * @throws NichtGefundenException wie bei {@link #abrufen}
	 * @throws KonfliktException wenn {@code version} veraltet ist
	 * @throws WiederaufnahmeNichtMoeglichException wenn der Vertrag weder gekündigt noch beendet ist oder kein
	 *         Vertragsende hat
	 * @throws UngueltigeEingabeException wenn eine Angabe nicht passt, siehe {@code docs/api/vertraege.md}
	 */
	@Transactional
	VertragAntwort wiederaufnehmen(UUID id, VertragWiederaufnahme wiederaufnahme) {
		var vertrag = vertrag(id);
		vertrag.pruefeVersion(wiederaufnahme.version());
		var berechnung = berechnung();
		var daten = vertrag.daten();
		if (berechnung.laufzeit().wiederaufnahme(daten).isEmpty()) {
			throw new WiederaufnahmeNichtMoeglichException(
					"Contract %s with status %s cannot be resumed.".formatted(id, berechnung.laufzeit().status(daten)));
		}
		LocalDate vertragsende = berechnung.laufzeit().vertragsende(daten).orElseThrow();
		Wiederaufnahmeregeln.pruefe(wiederaufnahme, vertrag.isKuendbar(), vertragsende);
		try {
			vertrag.wiederaufnehmen(wiederaufnahme.datum(), vertragsende, wiederaufnahme.laufzeitende(),
					wiederaufnahme.verlaengerung(), wiederaufnahme.kuendigungsfristMonate(), wiederaufnahme.betrag(),
					berechnung);
			repository.flush();
		}
		catch (UngueltigeEingabeException e) {
			throw VertragRegelpfade.inWiederaufnahme(e, vertrag, wiederaufnahme);
		}
		return VertragAntwort.aus(vertrag, berechnung);
	}

	/** Alle Verträge des Haushalts in der {@link #REIHENFOLGE} der Vertragsliste; ohne Paging (überschaubar viele). */
	@Transactional(readOnly = true)
	List<VertragAntwort> auflisten() {
		return eintraege(berechnung()).stream().map(Vertragsuebersicht.Eintrag::vertrag).toList();
	}

	/** Jeder Vertrag als Antwort mit Grundlage und Werten (einmal berechnet), in der {@link #REIHENFOLGE}. */
	private List<Vertragsuebersicht.Eintrag<VertragAntwort>> eintraege(Vertragsberechnung berechnung) {
		int jahr = berechnung.heute().getYear();
		return repository.findAll().stream()
				.map(vertrag -> {
					var grundlage = vertrag.grundlage();
					var werte = berechnung.werte(grundlage);
					return new Vertragsuebersicht.Eintrag<>(VertragAntwort.aus(vertrag, werte, jahr), vertrag.getWaehrung(),
							grundlage, werte);
				})
				.sorted(Comparator.comparing(Vertragsuebersicht.Eintrag::vertrag, REIHENFOLGE))
				.toList();
	}

	/**
	 * Kennzahlen für Startseite und Vertragsseite; passt zur {@link #auflisten Liste}, weil es sie auswertet. Die Summen
	 * stehen in der Währung des Haushalts, umgerechnet mit den Kursen der EZB ({@link Wechselkurse}).
	 */
	@Transactional(readOnly = true)
	VertragsuebersichtAntwort uebersicht() {
		// Ein Stichtag für Liste und Jahr, auch um Mitternacht an Silvester.
		var berechnung = berechnung();
		var heute = berechnung.heute();
		var haushaltswaehrung = haushaltKontext.waehrung();
		// Je Währung eine Abfrage für das ganze Jahr, erst wenn ein Vertrag in ihr umgerechnet wird.
		var reihen = new EnumMap<Waehrung, Kursreihe>(Waehrung.class);
		Vertragsuebersicht.Kurse kurse = (waehrung, tag) -> reihen.computeIfAbsent(waehrung,
				quelle -> wechselkurse.kurse(quelle, haushaltswaehrung, heute.withDayOfYear(1),
						heute.withMonth(12).withDayOfMonth(31))).am(tag);
		return VertragsuebersichtAntwort.aus(
				Vertragsuebersicht.aus(eintraege(berechnung), heute, haushaltswaehrung, kurse), heute.getYear());
	}

	/**
	 * Löscht den Vertrag endgültig.
	 *
	 * @throws NichtGefundenException wie bei {@link #abrufen}, auch wenn er schon gelöscht ist
	 * @throws KonfliktException wenn {@code version} veraltet ist; dann bleibt der Vertrag
	 */
	@Transactional
	void loeschen(UUID id, long version) {
		var vertrag = vertrag(id);
		vertrag.pruefeVersion(version);
		repository.delete(vertrag);
	}

	/** Wie in der SPA: die Bezeichnung, ohne sie der Anbieter. */
	private static String anzeigeName(VertragAntwort vertrag) {
		return vertrag.bezeichnung() != null ? vertrag.bezeichnung() : vertrag.anbieter();
	}

	private Vertrag vertrag(UUID id) {
		return repository.findById(id)
				.orElseThrow(() -> new NichtGefundenException("Contract %s not found.".formatted(id)));
	}

	private VertragKategorie kategorie(UUID id) {
		return kategorieService.verwendbare(id).orElseThrow(() -> new UngueltigeEingabeException("kategorieId",
				"Unbekannt", "Contract category %s not found.".formatted(id)));
	}

	private Vertragsberechnung berechnung() {
		return new Vertragsberechnung(LocalDate.now(clock));
	}

}
