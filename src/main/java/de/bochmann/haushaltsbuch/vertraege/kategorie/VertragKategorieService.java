package de.bochmann.haushaltsbuch.vertraege.kategorie;

import de.bochmann.haushaltsbuch.kategorien.KategorieSchluessel;
import de.bochmann.haushaltsbuch.kategorien.Kategorien;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Die Kategorien der Verträge aus dem Katalog des Haushalts (Modul {@code kategorien}): Auswahl, Antworten und die
 * Prüfung beim Speichern. Ein Vertrag speichert nur die ID seiner Kategorie.
 */
@Service
public class VertragKategorieService {

	/**
	 * Die Schlüssel, für die die heutige SPA einen Text hat; die übrigen Standardkategorien fehlen in
	 * {@link #auswahl()}, bis die SPA den Katalog nutzt und der Endpunkt entfällt (#416).
	 */
	private static final Set<KategorieSchluessel> BISHERIGE = EnumSet.of(KategorieSchluessel.STREAMING_ABOS,
			KategorieSchluessel.SOFTWARE_APPS, KategorieSchluessel.VERSICHERUNG, KategorieSchluessel.MOBILFUNK_INTERNET,
			KategorieSchluessel.MITGLIEDSCHAFTEN, KategorieSchluessel.GEBUEHREN_BEITRAEGE, KategorieSchluessel.SONSTIGES);

	private final Kategorien kategorien;

	VertragKategorieService(Kategorien kategorien) {
		this.kategorien = kategorien;
	}

	/**
	 * Auswahlliste für {@code GET /api/vertraege/kategorien}: was für Verträge gilt und nicht ausgeblendet ist, ohne
	 * die neuen Schlüssel ({@link #BISHERIGE}), in der Reihenfolge des Katalogs.
	 */
	List<VertragKategorieAntwort> auswahl() {
		return kategorien.fuerVertraege().stream()
				.filter(kategorie -> kategorie.schluessel() == null || BISHERIGE.contains(kategorie.schluessel()))
				.map(VertragKategorieAntwort::aus)
				.toList();
	}

	/**
	 * Die Kategorien mehrerer Verträge mit einer Abfrage.
	 *
	 * @throws IllegalStateException wenn eine fehlt; ein Vertrag verweist immer auf eine Kategorie seines Haushalts
	 */
	public Map<UUID, VertragKategorieAntwort> antworten(Collection<UUID> ids) {
		var gefunden = kategorien.angaben(ids);
		ids.stream().filter(id -> !gefunden.containsKey(id)).findAny().ifPresent(id -> {
			throw new IllegalStateException("Category %s of a contract not found.".formatted(id));
		});
		return gefunden.values().stream()
				.collect(Collectors.toMap(kategorie -> kategorie.id(), VertragKategorieAntwort::aus));
	}

	/** Wie {@link #antworten} für einen Vertrag. */
	public VertragKategorieAntwort antwort(UUID id) {
		return antworten(List.of(id)).get(id);
	}

	/**
	 * Prüft die Kategorie vor dem Speichern eines Vertrags und sperrt sie bis zum Ende der Transaktion (siehe
	 * {@link Kategorien#fuerVertragZuordnen}).
	 *
	 * @param bisher die Kategorie, die der Vertrag schon hat; {@code null} beim Anlegen
	 * @throws UngueltigeEingabeException mit dem Feldfehler {@code Unbekannt} an {@code kategorieId}, wenn die Kategorie
	 *         unbekannt ist, einem anderen Haushalt gehört, nicht für Verträge gilt oder ausgeblendet ist
	 */
	public void zuordnen(UUID id, @Nullable UUID bisher) {
		if (kategorien.fuerVertragZuordnen(id, bisher).isEmpty()) {
			throw new UngueltigeEingabeException("kategorieId", "Unbekannt",
					"Category %s not found or not usable for contracts.".formatted(id));
		}
	}

}
