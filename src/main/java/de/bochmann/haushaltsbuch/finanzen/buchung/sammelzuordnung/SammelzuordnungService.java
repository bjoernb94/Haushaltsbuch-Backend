package de.bochmann.haushaltsbuch.finanzen.buchung.sammelzuordnung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.BuchungRepository;
import de.bochmann.haushaltsbuch.kategorien.Kategorien;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Mehrere Buchungen eines Kontos gemeinsam zuordnen und das rückgängig machen (AN-16, ADR 0059). Zugriff wie beim
 * Ändern einer Buchung ({@code finanzen.bankkonto.Bankkonten}, HK-2), mit gesperrter Zeile des Kontos; der
 * Buchungsstand bleibt, weil sich nur Kategorien ändern ({@code bearbeitung.BuchungService#aendern}).
 */
@Service
class SammelzuordnungService {

	/** Höchstens so viele Buchungen auf einmal; die Liste liefert höchstens 200 Treffer. */
	static final int HOECHSTENS_BUCHUNGEN = 500;

	static final String UNBEKANNT = "Unbekannt";

	private final Bankkonten bankkonten;

	private final BuchungRepository buchungen;

	private final SammelzuordnungRepository repository;

	private final Kategorien kategorien;

	SammelzuordnungService(Bankkonten bankkonten, BuchungRepository buchungen, SammelzuordnungRepository repository,
			Kategorien kategorien) {
		this.bankkonten = bankkonten;
		this.buchungen = buchungen;
		this.repository = repository;
		this.kategorien = kategorien;
	}

	/**
	 * Ordnet alle Buchungen der Kategorie zu, mit Kategorie immer von Hand ({@link Buchung#kategorieGemeinsamZuordnen});
	 * {@code null} macht sie offen. Alles oder nichts, ohne {@code version} je Buchung: Die letzte Zuordnung gilt. Der
	 * Stand davor ersetzt den der vorigen Zuordnung im Konto. Doppelte IDs zählen einmal.
	 *
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht oder eine Buchung nicht im Konto ist
	 * @throws NurFuerInhaberException bei einem sichtbaren eigenen Konto eines anderen Mitglieds
	 * @throws UngueltigeEingabeException {@value #UNBEKANNT} an {@code kategorieId}, wenn die Kategorie unbekannt ist,
	 *         nicht für Buchungen gilt oder ausgeblendet ist
	 */
	@Transactional
	SammelzuordnungAntwort zuordnen(UUID bankkontoId, SammelzuordnungAnfrage anfrage, UUID nutzerId) {
		Kontobezug konto = bankkonten.zumBuchen(bankkontoId, nutzerId);
		Set<UUID> ids = new LinkedHashSet<>(anfrage.buchungIds());
		List<Buchung> gewaehlte = buchungen.findByBankkontoIdAndIdIn(konto.id(), ids);
		if (gewaehlte.size() != ids.size()) {
			throw new NichtGefundenException("Booking not found in bank account %s.".formatted(konto.id()));
		}
		UUID kategorieId = anfrage.kategorieId();
		if (kategorieId != null && kategorien.fuerBuchungZuordnen(kategorieId, null).isEmpty()) {
			throw new UngueltigeEingabeException("kategorieId", UNBEKANNT,
					"Category %s not available for bookings.".formatted(kategorieId));
		}
		repository.findByBankkontoId(konto.id()).ifPresent(vorige -> {
			repository.delete(vorige);
			repository.flush();
		});
		List<Vorherstand> vorher = gewaehlte.stream().map(Vorherstand::von).toList();
		gewaehlte.forEach(buchung -> buchung.kategorieGemeinsamZuordnen(kategorieId));
		Sammelzuordnung zuordnung = repository.save(new Sammelzuordnung(konto.id(), kategorieId, vorher));
		return new SammelzuordnungAntwort(zuordnung.getId(), gewaehlte.size());
	}

	/**
	 * Stellt Kategorie und Herkunft jeder Buchung wieder her, wie sie vor der Zuordnung waren, und verbraucht diese.
	 * Eine Buchung, die inzwischen eine andere Kategorie hat als die der Zuordnung, bleibt, wie sie ist; ebenso eine,
	 * deren alte Kategorie es nicht mehr gibt oder die nicht mehr für Buchungen gilt. Eine ausgeblendete wird
	 * wiederhergestellt.
	 *
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht oder es die Zuordnung im Konto nicht (mehr)
	 *         gibt: ersetzt, verbraucht oder unbekannt
	 * @throws NurFuerInhaberException wie bei {@link #zuordnen}
	 */
	@Transactional
	void zuruecknehmen(UUID bankkontoId, UUID zuordnungId, UUID nutzerId) {
		Kontobezug konto = bankkonten.zumBuchen(bankkontoId, nutzerId);
		Sammelzuordnung zuordnung = repository.findByIdAndBankkontoId(zuordnungId, konto.id())
				.orElseThrow(() -> new NichtGefundenException("Assignment %s not found.".formatted(zuordnungId)));
		Map<UUID, Vorherstand> vorher = zuordnung.getVorher().stream()
				.collect(Collectors.toMap(Vorherstand::buchungId, Function.identity()));
		Map<UUID, Boolean> gibtEs = new HashMap<>();
		for (Buchung buchung : buchungen.findByBankkontoIdAndIdIn(konto.id(), vorher.keySet())) {
			if (!Objects.equals(buchung.getKategorieId(), zuordnung.getKategorieId())) {
				continue;
			}
			Vorherstand stand = vorher.get(buchung.getId());
			UUID alte = stand.kategorieId();
			// Mit sich selbst als bisheriger: Eine ausgeblendete darf zurück, gesperrt wie beim Zuordnen.
			if (alte == null || gibtEs.computeIfAbsent(alte,
					id -> kategorien.fuerBuchungZuordnen(id, id).isPresent())) {
				buchung.kategorieWiederherstellen(alte, stand.kategorieHerkunft());
			}
		}
		repository.delete(zuordnung);
	}

}
