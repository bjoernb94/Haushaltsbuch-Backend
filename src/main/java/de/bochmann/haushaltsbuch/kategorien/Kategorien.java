package de.bochmann.haushaltsbuch.kategorien;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Der Kategorienkatalog des aktuellen Haushalts für andere Module; Kategorien anderer Haushalte gelten als unbekannt
 * (Trennung der Haushalte über {@code FachEntity}).
 */
@Service
@Transactional(readOnly = true)
public class Kategorien {

	private final KategorieRepository repository;

	private final List<Kategorienutzung> nutzungen;

	Kategorien(KategorieRepository repository, List<Kategorienutzung> nutzungen) {
		this.repository = repository;
		this.nutzungen = nutzungen;
	}

	/**
	 * Die Angaben zu mehreren Kategorien mit einer Abfrage, z.&nbsp;B. für eine Liste von Verträgen.
	 *
	 * @return je bekannter ID ihre Angaben; unbekannte und fremde IDs fehlen
	 */
	public Map<UUID, Kategorieangaben> angaben(Collection<UUID> ids) {
		return repository.findAllById(ids.stream().filter(Objects::nonNull).distinct().toList()).stream()
				.map(Kategorieangaben::aus)
				.collect(Collectors.toMap(Kategorieangaben::id, Function.identity()));
	}

	/**
	 * Der ganze Katalog, auch ausgeblendete, in der {@link Kategorie#REIHENFOLGE}, mit der Nutzung aus Sicht des
	 * Nutzers; für {@link KategorieController}.
	 */
	List<KategorieAntwort> alle(UUID nutzerId) {
		Map<UUID, Kategorienutzung.Nutzung> nutzung = nutzung(nutzerId);
		return repository.findAll().stream()
				.sorted(Kategorie.REIHENFOLGE)
				.map(kategorie -> KategorieAntwort.aus(kategorie,
						nutzung.getOrDefault(kategorie.getId(), Kategorienutzung.Nutzung.KEINE)))
				.toList();
	}

	/**
	 * Die Nutzung der Kategorien, aus allen Modulen zusammengezählt ({@link Kategorienutzung}).
	 *
	 * @return je genutzter Kategorie ihre Nutzung; ungenutzte fehlen
	 */
	Map<UUID, Kategorienutzung.Nutzung> nutzung(UUID nutzerId) {
		Map<UUID, Kategorienutzung.Nutzung> summe = new HashMap<>();
		nutzungen.forEach(modul -> modul.nutzung(nutzerId)
				.forEach((id, nutzung) -> summe.merge(id, nutzung, Kategorienutzung.Nutzung::plus)));
		return summe;
	}

	/**
	 * Prüft, ob ein Vertrag die Kategorie bekommen darf, und sperrt sie bis zum Ende der Transaktion des Aufrufers,
	 * damit sie nicht gleichzeitig gelöscht wird ({@link KategorieRepository#findGesperrt}). Erlaubt sind Kategorien
	 * für Verträge; eine ausgeblendete nur, wenn der Vertrag sie schon hat.
	 *
	 * @param bisher die Kategorie, die der Vertrag schon hat; {@code null} beim Anlegen
	 * @return leer, wenn die Kategorie unbekannt ist, einem anderen Haushalt gehört oder nicht passt
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<Kategorieangaben> fuerVertragZuordnen(UUID id, @Nullable UUID bisher) {
		return repository.findGesperrt(id)
				.filter(kategorie -> kategorie.isFuerVertraege()
						&& (!kategorie.isAusgeblendet() || kategorie.getId().equals(bisher)))
				.map(Kategorieangaben::aus);
	}

	/**
	 * Wie {@link #fuerVertragZuordnen}, für eine Buchung: Erlaubt sind Kategorien für Buchungen jeder Art, unabhängig
	 * von der Richtung der Buchung (eine Erstattung steht in einer Ausgabenkategorie); eine ausgeblendete nur, wenn die
	 * Buchung sie schon hat.
	 *
	 * @param bisher die Kategorie, die die Buchung schon hat; {@code null}, wenn sie offen ist
	 * @return leer, wenn die Kategorie unbekannt ist, einem anderen Haushalt gehört oder nicht passt
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<Kategorieangaben> fuerBuchungZuordnen(UUID id, @Nullable UUID bisher) {
		return repository.findGesperrt(id)
				.filter(kategorie -> kategorie.isFuerBuchungen()
						&& (!kategorie.isAusgeblendet() || kategorie.getId().equals(bisher)))
				.map(Kategorieangaben::aus);
	}

}
