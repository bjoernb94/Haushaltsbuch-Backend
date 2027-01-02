package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsauswertung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsruecknahme;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoimport;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDateiRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportException;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.ImportierterAuszug;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.Kontoauszuege;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Einen Kontoimport mit seinen Dateien und dem Fortschritt abrufen, die übernommenen Importe eines Kontos auflisten
 * (IL-1) und die Rückfrage vor dem Löschen berechnen (IL-3). Zugriff wie beim Ändern
 * ({@code finanzen.bankkonto.Bankkonten#bearbeitbares}): Importe sieht nur, wer das Konto bearbeiten darf.
 */
@Service
class KontoimportAnsicht {

	private final Bankkonten bankkonten;

	private final KontoimportRepository repository;

	private final KontoimportDateiRepository dateien;

	private final Kontoauszuege kontoauszuege;

	private final Buchungsauswertung auswertung;

	private final Buchungsruecknahme ruecknahme;

	KontoimportAnsicht(Bankkonten bankkonten, KontoimportRepository repository, KontoimportDateiRepository dateien,
			Kontoauszuege kontoauszuege, Buchungsauswertung auswertung, Buchungsruecknahme ruecknahme) {
		this.bankkonten = bankkonten;
		this.repository = repository;
		this.dateien = dateien;
		this.kontoauszuege = kontoauszuege;
		this.auswertung = auswertung;
		this.ruecknahme = ruecknahme;
	}

	/**
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht, auch für einen unbekannten Import
	 * @throws NurFuerInhaberException bei einem sichtbaren eigenen Konto eines anderen Mitglieds
	 */
	@Transactional(readOnly = true)
	KontoimportAntwort abrufen(UUID id, UUID nutzerId) {
		Kontoimport kontoimport = kontoimport(id, nutzerId);
		return KontoimportAntwort.aus(kontoimport, dateien.findByKontoimport(kontoimport.getId()));
	}

	/**
	 * Die übernommenen Importe eines Kontos, der neueste zuerst, vollständig: Es sind wenige im Jahr.
	 *
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht
	 * @throws NurFuerInhaberException wie bei {@link #abrufen}
	 */
	@Transactional(readOnly = true)
	List<UebernommenerImportAntwort> auflisten(UUID bankkontoId, UUID nutzerId) {
		Kontobezug konto = bankkonten.bearbeitbares(bankkontoId, nutzerId);
		Map<UUID, List<ImportierterAuszug>> auszuegeJeImport = kontoauszuege.importierte(konto.id()).stream()
				.collect(Collectors.groupingBy(ImportierterAuszug::kontoimportId));
		// Ohne Auszug hätte ein übernommener Import nichts ins Konto gebracht; das schließt die Übernahme aus (PR-14).
		return repository.findUebernommene(konto.id()).stream()
				.filter(kontoimport -> auszuegeJeImport.containsKey(kontoimport.getId()))
				.map(kontoimport -> eintrag(konto, kontoimport, auszuegeJeImport.get(kontoimport.getId())))
				.toList();
	}

	private UebernommenerImportAntwort eintrag(Kontobezug konto, Kontoimport kontoimport,
			List<ImportierterAuszug> auszuege) {
		Set<UUID> ids = auszuege.stream().map(ImportierterAuszug::id).collect(Collectors.toSet());
		return new UebernommenerImportAntwort(kontoimport.getId(),
				Objects.requireNonNull(kontoimport.getUebernommenAm(), "A confirmed import has a time."),
				auszuege.size() == 1 ? auszuege.getFirst().datei() : null, auszuege.size(),
				auswertung.anzahlInAuszuegen(konto.id(), ids),
				auszuege.stream().map(ImportierterAuszug::von).min(Comparator.naturalOrder()).orElseThrow(),
				auszuege.stream().map(ImportierterAuszug::bis).max(Comparator.naturalOrder()).orElseThrow());
	}

	/**
	 * Was das Löschen eines übernommenen Imports bewirken würde, ohne etwas zu ändern; dieselbe Rechnung wie beim
	 * Löschen ({@code finanzen.buchung.Buchungsruecknahme}).
	 *
	 * @throws NichtGefundenException wie bei {@link #abrufen}
	 * @throws NurFuerInhaberException wie bei {@link #abrufen}
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} vor der Übernahme: Einen offenen verwirft man
	 */
	@Transactional(readOnly = true)
	KontoimportLoeschvorschauAntwort loeschvorschau(UUID id, UUID nutzerId) {
		Kontoimport kontoimport = repository.findById(id).orElseThrow(() -> nichtGefunden(id));
		Kontobezug konto = bankkonten.bearbeitbares(kontoimport.getBankkontoId(), nutzerId);
		kontoimport.loeschenPruefen();
		Buchungsruecknahme.Ruecknahme folgen = ruecknahme.berechnen(konto.id(),
				kontoauszuege.idsZuImport(kontoimport.getId()));
		BigDecimal vorher = Objects.requireNonNull(folgen.kontostandVorher(), "A statement gives a balance.");
		BigDecimal nachher = folgen.kontostandNachher();
		return new KontoimportLoeschvorschauAntwort(folgen.geloeschte(), folgen.vonHand(), folgen.kategorienVonHand(),
				new Betrag(vorher, konto.waehrung()), nachher == null ? null : new Betrag(nachher, konto.waehrung()),
				repository.findUebernommene(konto.id()).size() == 1);
	}

	private Kontoimport kontoimport(UUID id, UUID nutzerId) {
		Kontoimport kontoimport = repository.findById(id).orElseThrow(() -> nichtGefunden(id));
		bankkonten.bearbeitbares(kontoimport.getBankkontoId(), nutzerId);
		return kontoimport;
	}

	private static NichtGefundenException nichtGefunden(UUID id) {
		return new NichtGefundenException("Import %s not found.".formatted(id));
	}

}
