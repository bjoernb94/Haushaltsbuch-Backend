package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Die Importe für den Job, der Dateien liest ({@code finanzen.kontoimport.lesen}): fällige finden, die nächste Datei
 * holen und das Ergebnis vermerken. Jeder Schritt sperrt die Zeile des Imports. Wurde der Import inzwischen verworfen,
 * gibt es nichts mehr zu tun.
 * <p>
 * Ohne Request: Bis auf {@link #faellige} muss der Haushalt gesetzt sein ({@code HaushaltKontext.fuer}).
 */
@Component
public class Leseauftraege {

	private final KontoimportRepository repository;

	private final KontoimportDateiRepository dateien;

	private final DateiinhaltRepository inhalte;

	private final Bankkonten bankkonten;

	private final Clock clock;

	Leseauftraege(KontoimportRepository repository, KontoimportDateiRepository dateien, DateiinhaltRepository inhalte,
			Bankkonten bankkonten, Clock clock) {
		this.repository = repository;
		this.dateien = dateien;
		this.inhalte = inhalte;
		this.bankkonten = bankkonten;
		this.clock = clock;
	}

	/** Ein Import, der gelesen wird, mit seinem Haushalt. */
	public record Leseauftrag(UUID kontoimportId, UUID haushaltId) {
	}

	/**
	 * Die nächste Datei mit allem, was der Leser braucht.
	 *
	 * @param konto das Konto des Imports, gesehen vom Nutzer, der das Lesen gestartet hat
	 */
	public record Lesedatei(UUID dateiId, String name, byte[] inhalt, Kontobezug konto) {
	}

	/** Über alle Haushalte, die ältesten zuerst; ohne Haushalt aufzurufen. */
	@Transactional(readOnly = true)
	public List<Leseauftrag> faellige() {
		return repository.findFaellige(clock.instant()).stream()
				.map(zeile -> new Leseauftrag((UUID) zeile[0], (UUID) zeile[1]))
				.toList();
	}

	/**
	 * Zählt den Versuch an der nächsten ungelesenen Datei, bevor sie gelesen wird
	 * ({@link KontoimportDatei#lesenBeginnen}). Gibt es keine mehr, ist das Lesen beendet
	 * ({@link Kontoimport#lesenAbschliessen}). Eigene Transaktion, damit der Versuch auch zählt, wenn das Backend beim
	 * Lesen abstürzt.
	 *
	 * @return leer, wenn es nichts zu lesen gibt: Import verworfen, nicht fällig oder fertig
	 * @throws NichtGefundenException wenn der Nutzer, der gestartet hat, das Konto nicht mehr sieht
	 * @throws NurFuerInhaberException wenn er es nicht mehr bearbeiten darf
	 */
	@Transactional
	public Optional<Lesedatei> naechsteDatei(UUID kontoimportId) {
		Kontoimport kontoimport = repository.findGesperrt(kontoimportId).orElse(null);
		if (kontoimport == null || !kontoimport.faellig(clock.instant())) {
			return Optional.empty();
		}
		UUID gestartetVon = kontoimport.getGestartetVon();
		if (gestartetVon == null) {
			throw new IllegalStateException("Import %s is being read but nobody started it.".formatted(kontoimportId));
		}
		Kontobezug konto = bankkonten.bearbeitbares(kontoimport.getBankkontoId(), gestartetVon);
		List<KontoimportDatei> alle = dateien.findByKontoimport(kontoimportId);
		for (KontoimportDatei datei : alle) {
			if (datei.getErgebnis() != null) {
				continue;
			}
			if (datei.lesenBeginnen()) {
				byte[] inhalt = inhalte.findByDateiId(datei.getId())
						.orElseThrow(() -> new IllegalStateException(
								"File %s has no content.".formatted(datei.getId())))
						.getInhalt();
				return Optional.of(new Lesedatei(datei.getId(), datei.getName(), inhalt, konto));
			}
			kontoimport.dateiGelesen();
		}
		boolean anderesKonto = alle.stream().anyMatch(datei -> datei.getErgebnis() == Dateiergebnis.ANDERES_KONTO);
		kontoimport.lesenAbschliessen(anderesKonto, clock.instant());
		return Optional.empty();
	}

	/**
	 * Vermerkt, was beim Lesen herauskam. Läuft in der Transaktion des Aufrufers, wenn es eine gibt, damit Ergebnis
	 * und Auszug zusammen gespeichert werden.
	 *
	 * @return ob der Import und die Datei noch da sind und das Ergebnis zählt; sonst den Auszug nicht speichern
	 */
	@Transactional
	public boolean ergebnisVermerken(UUID kontoimportId, UUID dateiId, Dateiergebnis ergebnis,
			@Nullable Dateiformat format) {
		Optional<Kontoimport> kontoimport = repository.findGesperrt(kontoimportId);
		Optional<KontoimportDatei> datei = dateien.findByIdAndKontoimportId(dateiId, kontoimportId);
		if (kontoimport.isEmpty() || datei.isEmpty() || !kontoimport.get().faellig(clock.instant())) {
			return false;
		}
		datei.get().ergebnisSetzen(ergebnis, format);
		kontoimport.get().dateiGelesen();
		return true;
	}

	/** Ein Versuch ist gescheitert, nicht an einer Datei; nach dem letzten ist der Import fehlgeschlagen. */
	@Transactional
	public void fehlversuchVermerken(UUID kontoimportId) {
		repository.findGesperrt(kontoimportId)
				.ifPresent(kontoimport -> kontoimport.fehlversuchVermerken(clock.instant()));
	}

}
