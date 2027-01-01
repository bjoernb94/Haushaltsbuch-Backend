package de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht;

import de.bochmann.haushaltsbuch.kategorien.Kategorien;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Kursreihe;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Wechselkurse;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Vertragsberechnung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Kuendigung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.uebersicht.Vertragsuebersicht;
import de.bochmann.haushaltsbuch.vertraege.vertrag.Vertrag;
import de.bochmann.haushaltsbuch.vertraege.vertrag.VertragRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.text.Collator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Verträge des aktuellen Haushalts zum Ansehen: Liste, Übersicht und ein Vertrag; die Trennung der Haushalte übernimmt
 * {@code FachEntity}. Ändern: {@code bearbeitung.VertragService}, das hier den Vertrag und den Stichtag holt.
 */
@Service
public class VertragAnsicht {

	/** Ohne Groß-/Kleinschreibung und Akzente, „Ärzte“ also bei A; {@code compare} ist synchronisiert. */
	private static final Collator NAME = Collator.getInstance(Locale.GERMAN);

	static {
		NAME.setStrength(Collator.PRIMARY);
	}

	/** Nach Dringlichkeit der Kündigung, dann nach dem angezeigten Namen, zuletzt nach ID (fest bei gleichen Namen). */
	private static final Comparator<VertragAntwort> REIHENFOLGE = Comparator
			.comparing((VertragAntwort v) -> v.berechnet().kuendigung(), Kuendigung.NACH_DRINGLICHKEIT)
			.thenComparing(VertragAnsicht::anzeigeName, NAME)
			.thenComparing(VertragAntwort::id);

	private final VertragRepository repository;

	private final HaushaltKontext haushaltKontext;

	private final Wechselkurse wechselkurse;

	private final Clock clock;

	private final TransactionTemplate lesetransaktion;

	private final Kategorien kategorien;

	VertragAnsicht(VertragRepository repository, HaushaltKontext haushaltKontext, Wechselkurse wechselkurse,
			Clock clock, PlatformTransactionManager transaktionen, Kategorien kategorien) {
		this.repository = repository;
		this.kategorien = kategorien;
		this.haushaltKontext = haushaltKontext;
		this.wechselkurse = wechselkurse;
		this.clock = clock;
		this.lesetransaktion = new TransactionTemplate(transaktionen);
		this.lesetransaktion.setReadOnly(true);
	}

	/** Was {@link #uebersicht} aus der Datenbank braucht, in einer Lesetransaktion gelesen. */
	private record Gelesen(List<Vertragsuebersicht.Eintrag<VertragAntwort>> eintraege, Waehrung haushaltswaehrung) {
	}

	/**
	 * @throws NichtGefundenException wenn es den Vertrag nicht gibt oder er einem anderen Haushalt gehört;
	 *         beides ist bewusst nicht zu unterscheiden
	 */
	@Transactional(readOnly = true)
	public VertragAntwort abrufen(UUID id) {
		return antwort(vertrag(id), berechnung());
	}

	/** Alle Verträge des Haushalts in der {@link #REIHENFOLGE} der Vertragsliste; ohne Paging (überschaubar viele). */
	@Transactional(readOnly = true)
	public List<VertragAntwort> auflisten() {
		return eintraege(berechnung()).stream().map(Vertragsuebersicht.Eintrag::vertrag).toList();
	}

	/**
	 * Kennzahlen für Startseite und Vertragsseite; passt zur {@link #auflisten Liste}, weil es sie auswertet. Die Summen
	 * stehen in der Währung des Haushalts, umgerechnet mit den Kursen der EZB ({@link Wechselkurse}). Erst liest sie in
	 * einer Lesetransaktion die Verträge, dann rechnet sie ohne Transaktion um: Bei leerem Cache wartet sie auf die
	 * EZB und soll dabei keine Verbindung aus dem Pool halten.
	 */
	public VertragsuebersichtAntwort uebersicht() {
		// Ein Stichtag für Liste und Jahr, auch um Mitternacht an Silvester.
		var berechnung = berechnung();
		var heute = berechnung.heute();
		Gelesen gelesen = Objects.requireNonNull(lesetransaktion.execute(status -> new Gelesen(eintraege(berechnung),
				haushaltKontext.waehrung())));
		var haushaltswaehrung = gelesen.haushaltswaehrung();
		// Je Währung eine Abfrage für das ganze Jahr, erst wenn ein Vertrag in ihr umgerechnet wird.
		var reihen = new EnumMap<Waehrung, Kursreihe>(Waehrung.class);
		Vertragsuebersicht.Kurse kurse = (waehrung, tag) -> reihen.computeIfAbsent(waehrung,
				quelle -> wechselkurse.kurse(quelle, haushaltswaehrung, heute.withDayOfYear(1),
						heute.withMonth(12).withDayOfMonth(31))).am(tag);
		return VertragsuebersichtAntwort.aus(
				Vertragsuebersicht.aus(gelesen.eintraege(), heute, haushaltswaehrung, kurse), heute.getYear());
	}

	/**
	 * Der Vertrag des aktuellen Haushalts.
	 *
	 * @throws NichtGefundenException wie bei {@link #abrufen}, auch wenn er schon gelöscht ist
	 */
	public Vertrag vertrag(UUID id) {
		return repository.findById(id)
				.orElseThrow(() -> new NichtGefundenException("Contract %s not found.".formatted(id)));
	}

	/** Der Vertrag als Antwort, mit seiner Kategorie aus dem Katalog; auch nach dem Speichern. */
	public VertragAntwort antwort(Vertrag vertrag, Vertragsberechnung berechnung) {
		return VertragAntwort.aus(vertrag, kategorien(List.of(vertrag.getKategorieId())).get(vertrag.getKategorieId()), berechnung);
	}

	/** Mit „heute“ aus der {@link Clock}; ein Stichtag je Anfrage. */
	public Vertragsberechnung berechnung() {
		return new Vertragsberechnung(LocalDate.now(clock));
	}

	/**
	 * Jeder Vertrag als Antwort mit Grundlage und Werten (einmal berechnet), in der {@link #REIHENFOLGE}. Die
	 * Kategorien kommen mit einer Abfrage für alle Verträge.
	 */
	private List<Vertragsuebersicht.Eintrag<VertragAntwort>> eintraege(Vertragsberechnung berechnung) {
		int jahr = berechnung.heute().getYear();
		List<Vertrag> vertraege = repository.findAll();
		var kategorieJeId = kategorien(vertraege.stream().map(Vertrag::getKategorieId).toList());
		return vertraege.stream()
				.map(vertrag -> {
					var grundlage = vertrag.grundlage();
					var werte = berechnung.werte(grundlage);
					return new Vertragsuebersicht.Eintrag<>(VertragAntwort.aus(vertrag,
							kategorieJeId.get(vertrag.getKategorieId()), werte, jahr),
							vertrag.getWaehrung(), grundlage, werte);
				})
				.sorted(Comparator.comparing(Vertragsuebersicht.Eintrag::vertrag, REIHENFOLGE))
				.toList();
	}

	/**
	 * Die Kategorien mehrerer Verträge aus dem Katalog des Haushalts, mit einer Abfrage.
	 *
	 * @throws IllegalStateException wenn eine fehlt; ein Vertrag verweist immer auf eine Kategorie seines Haushalts
	 */
	private Map<UUID, VertragKategorieAntwort> kategorien(Collection<UUID> ids) {
		var gefunden = kategorien.angaben(ids);
		ids.stream().filter(id -> !gefunden.containsKey(id)).findAny().ifPresent(id -> {
			throw new IllegalStateException("Category %s of a contract not found.".formatted(id));
		});
		return gefunden.values().stream()
				.collect(Collectors.toMap(kategorie -> kategorie.id(), VertragKategorieAntwort::aus));
	}

	/** Wie in der SPA: die Bezeichnung, ohne sie der Anbieter. */
	private static String anzeigeName(VertragAntwort vertrag) {
		return vertrag.bezeichnung() != null ? vertrag.bezeichnung() : vertrag.anbieter();
	}

}
