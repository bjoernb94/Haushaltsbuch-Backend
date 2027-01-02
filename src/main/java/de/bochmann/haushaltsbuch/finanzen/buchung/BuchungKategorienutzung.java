package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.kategorien.Kategorienutzung;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Wie viele Buchungen jede Kategorie nutzen. Gezählt werden die in Konten, die der Nutzer sieht (HK-4); Buchungen in
 * anderen Konten des Haushalts melden nur {@code weitereNichtSichtbare}, ohne Anzahl (HK-5).
 */
@Component
class BuchungKategorienutzung implements Kategorienutzung {

	private final Bankkonten bankkonten;

	private final BuchungRepository repository;

	BuchungKategorienutzung(Bankkonten bankkonten, BuchungRepository repository) {
		this.bankkonten = bankkonten;
		this.repository = repository;
	}

	@Override
	public Map<UUID, Nutzung> nutzung(UUID nutzerId) {
		Set<UUID> sichtbare = bankkonten.sichtbare(nutzerId).stream().map(Kontobezug::id).collect(Collectors.toSet());
		Map<UUID, Long> anzahl = new HashMap<>();
		Map<UUID, Boolean> weitere = new HashMap<>();
		for (BuchungRepository.Kategorieanzahl zeile : repository.anzahlJeKategorieUndKonto()) {
			if (sichtbare.contains(zeile.getBankkontoId())) {
				anzahl.merge(zeile.getKategorieId(), zeile.getAnzahl(), Long::sum);
				weitere.putIfAbsent(zeile.getKategorieId(), false);
			}
			else {
				anzahl.putIfAbsent(zeile.getKategorieId(), 0L);
				weitere.put(zeile.getKategorieId(), true);
			}
		}
		return anzahl.keySet().stream().collect(Collectors.toMap(id -> id,
				id -> Nutzung.buchungen(anzahl.get(id), weitere.get(id))));
	}

}
