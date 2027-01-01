package de.bochmann.haushaltsbuch.vertraege.vertrag.bearbeitung;

import de.bochmann.haushaltsbuch.kategorien.Kategorien;
import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.vertraege.berechnung.Vertragsberechnung;
import de.bochmann.haushaltsbuch.vertraege.vertrag.Vertrag;
import de.bochmann.haushaltsbuch.vertraege.vertrag.VertragRegelpfade;
import de.bochmann.haushaltsbuch.vertraege.vertrag.VertragRepository;
import de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht.VertragAnsicht;
import de.bochmann.haushaltsbuch.vertraege.vertrag.ansicht.VertragAntwort;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Wiederaufnahmeregeln;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Verträge des aktuellen Haushalts anlegen, ändern, wiederaufnehmen und löschen; die Trennung der Haushalte übernimmt
 * {@code FachEntity}. Antworten wie beim Ansehen ({@link VertragAnsicht}).
 */
@Service
class VertragService {

	private final VertragRepository repository;

	private final VertragAnsicht ansicht;

	private final Kategorien kategorien;

	VertragService(VertragRepository repository, VertragAnsicht ansicht, Kategorien kategorien) {
		this.repository = repository;
		this.ansicht = ansicht;
		this.kategorien = kategorien;
	}

	/**
	 * @throws UngueltigeEingabeException wenn die Kategorie nicht passt ({@link #kategorieZuordnen}), und bei
	 *         Verstößen gegen die {@link Vertragsregeln} (Pfade wie in der Anfrage, siehe {@link VertragRegelpfade})
	 */
	@Transactional
	VertragAntwort anlegen(VertragAnfrage anfrage) {
		kategorieZuordnen(anfrage.kategorieId(), null);
		var berechnung = ansicht.berechnung();
		var vertrag = new Vertrag();
		try {
			vertrag.setzen(anfrage, berechnung);
			repository.save(vertrag);
		}
		catch (UngueltigeEingabeException e) {
			throw VertragRegelpfade.inAnfrage(e, vertrag, anfrage);
		}
		return ansicht.antwort(vertrag, berechnung);
	}

	/**
	 * Ersetzt alle Angaben des Vertrags und legt fällige Stufen der Preissteigerung an (siehe {@link Vertrag#setzen}).
	 * Unterbrechungen, deren ID in {@code unterbrechungIds} fehlt, fallen weg; zu den verbleibenden müssen Beginn,
	 * Kündigung und Laufzeitende passen ({@link Vertragsregeln}).
	 *
	 * @throws NichtGefundenException wie bei {@link VertragAnsicht#abrufen}
	 * @throws KonfliktException wenn {@code version} veraltet ist, also inzwischen jemand anderes geändert hat
	 * @throws UngueltigeEingabeException wie bei {@link #anlegen}, bei einer unbekannten ID in
	 *         {@code unterbrechungIds} und bei Verstößen gegen die {@link Vertragsregeln}, auch in Altdaten
	 */
	@Transactional
	VertragAntwort aendern(UUID id, VertragAenderung aenderung) {
		var vertrag = ansicht.vertrag(id);
		vertrag.versionPruefen(aenderung.version());
		var unbekannt = vertrag.unterbrechungenBehalten(aenderung.unterbrechungIds());
		if (!unbekannt.isEmpty()) {
			throw new UngueltigeEingabeException("unterbrechungIds[%d]".formatted(
					aenderung.unterbrechungIds().indexOf(unbekannt.getFirst())), "Unbekannt",
					"Interruption %s not found in contract %s.".formatted(unbekannt.getFirst(), id));
		}
		kategorieZuordnen(aenderung.kategorieId(), vertrag.getKategorieId());
		var berechnung = ansicht.berechnung();
		try {
			vertrag.setzen(aenderung, berechnung);
			// Hibernate erhöht die Version erst beim Schreiben; die Antwort braucht schon die neue.
			repository.flush();
		}
		catch (UngueltigeEingabeException e) {
			throw VertragRegelpfade.inAnfrage(e, vertrag, aenderung);
		}
		return ansicht.antwort(vertrag, berechnung);
	}

	/**
	 * Nimmt einen gekündigten oder beendeten Vertrag wieder auf (siehe {@link Vertrag#wiederaufnehmen}).
	 *
	 * @throws NichtGefundenException wie bei {@link VertragAnsicht#abrufen}
	 * @throws KonfliktException wenn {@code version} veraltet ist
	 * @throws WiederaufnahmeNichtMoeglichException wenn der Vertrag weder gekündigt noch beendet ist oder kein
	 *         Vertragsende hat
	 * @throws UngueltigeEingabeException wenn eine Angabe nicht passt, siehe {@code docs/api/vertraege.md}
	 */
	@Transactional
	VertragAntwort wiederaufnehmen(UUID id, VertragWiederaufnahme wiederaufnahme) {
		var vertrag = ansicht.vertrag(id);
		vertrag.versionPruefen(wiederaufnahme.version());
		var berechnung = ansicht.berechnung();
		var daten = vertrag.daten();
		if (berechnung.laufzeit().wiederaufnahme(daten).isEmpty()) {
			throw new WiederaufnahmeNichtMoeglichException(
					"Contract %s with status %s cannot be resumed.".formatted(id, berechnung.laufzeit().status(daten)));
		}
		LocalDate vertragsende = berechnung.laufzeit().vertragsende(daten).orElseThrow();
		Wiederaufnahmeregeln.pruefe(wiederaufnahme, vertrag.isKuendbar(), vertragsende);
		var angaben = wiederaufnahme.wiederaufnahme();
		try {
			vertrag.wiederaufnehmen(angaben, vertragsende, berechnung);
			repository.flush();
		}
		catch (UngueltigeEingabeException e) {
			throw VertragRegelpfade.inWiederaufnahme(e, vertrag, angaben);
		}
		return ansicht.antwort(vertrag, berechnung);
	}

	/**
	 * Löscht den Vertrag endgültig.
	 *
	 * @throws NichtGefundenException wie bei {@link VertragAnsicht#abrufen}, auch wenn er schon gelöscht ist
	 * @throws KonfliktException wenn {@code version} veraltet ist; dann bleibt der Vertrag
	 */
	@Transactional
	void loeschen(UUID id, long version) {
		var vertrag = ansicht.vertrag(id);
		vertrag.versionPruefen(version);
		repository.delete(vertrag);
	}

	/**
	 * Prüft die Kategorie vor dem Speichern eines Vertrags und sperrt sie bis zum Ende der Transaktion (siehe
	 * {@link Kategorien#fuerVertragZuordnen}).
	 *
	 * @param bisher die Kategorie, die der Vertrag schon hat; {@code null} beim Anlegen
	 * @throws UngueltigeEingabeException mit dem Feldfehler {@code Unbekannt} an {@code kategorieId}, wenn die Kategorie
	 *         unbekannt ist, einem anderen Haushalt gehört, nicht für Verträge gilt oder ausgeblendet ist
	 */
	private void kategorieZuordnen(UUID id, @Nullable UUID bisher) {
		if (kategorien.fuerVertragZuordnen(id, bisher).isEmpty()) {
			throw new UngueltigeEingabeException("kategorieId", "Unbekannt",
					"Category %s not found or not usable for contracts.".formatted(id));
		}
	}

}
