package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoimport;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDateiRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportRepository;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Einen Kontoimport mit seinen Dateien und dem Fortschritt abrufen. Zugriff wie beim Ändern
 * ({@code finanzen.bankkonto.Bankkonten#bearbeitbares}): Den Import sieht nur, wer das Konto bearbeiten darf.
 */
@Service
class KontoimportAnsicht {

	private final Bankkonten bankkonten;

	private final KontoimportRepository repository;

	private final KontoimportDateiRepository dateien;

	KontoimportAnsicht(Bankkonten bankkonten, KontoimportRepository repository, KontoimportDateiRepository dateien) {
		this.bankkonten = bankkonten;
		this.repository = repository;
		this.dateien = dateien;
	}

	/**
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht, auch für einen unbekannten Import
	 * @throws NurFuerInhaberException bei einem sichtbaren eigenen Konto eines anderen Mitglieds
	 */
	@Transactional(readOnly = true)
	KontoimportAntwort abrufen(UUID id, UUID nutzerId) {
		Kontoimport kontoimport = repository.findById(id)
				.orElseThrow(() -> new NichtGefundenException("Import %s not found.".formatted(id)));
		bankkonten.bearbeitbares(kontoimport.getBankkontoId(), nutzerId);
		return antwort(kontoimport);
	}

	private KontoimportAntwort antwort(Kontoimport kontoimport) {
		return KontoimportAntwort.aus(kontoimport, dateien.findByKontoimport(kontoimport.getId()));
	}

}
