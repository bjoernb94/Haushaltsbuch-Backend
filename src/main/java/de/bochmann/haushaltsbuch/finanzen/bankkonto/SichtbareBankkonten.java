package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Der einzige lesende Zugriff auf Bankkonten: nur die, die der Nutzer sehen darf, also eigene, gemeinsame und für den
 * Haushalt freigegebene (KA-8, KA-9). Private Konten anderer Mitglieder gibt es für ihn nicht, auch nicht in Summen,
 * Listen oder im Datenexport. Endpunkte, Export und spätere Themen des Moduls (Buchungen, Kontoimport) lesen nur
 * hierüber.
 */
@Component
public class SichtbareBankkonten {

	private final BankkontoRepository repository;

	SichtbareBankkonten(BankkontoRepository repository) {
		this.repository = repository;
	}

	public List<Bankkonto> alle(UUID nutzerId) {
		return repository.findSichtbare(nutzerId);
	}

	/**
	 * @throws NichtGefundenException wenn es das Konto nicht gibt, es einem anderen Haushalt gehört oder ein privates
	 *         Konto eines anderen Mitglieds ist; das ist bewusst nicht zu unterscheiden
	 */
	public Bankkonto eines(UUID id, UUID nutzerId) {
		return repository.findSichtbares(id, nutzerId).orElseThrow(() -> nichtGefunden(id));
	}

	/**
	 * Ein Konto, das der Nutzer ändern und löschen darf: ein eigenes oder ein gemeinsames (HR-1, HR-2).
	 *
	 * @throws NichtGefundenException wie bei {@link #eines}
	 * @throws NurFuerInhaberException bei einem für den Haushalt sichtbaren eigenen Konto eines anderen Mitglieds
	 *         (HR-3)
	 */
	public Bankkonto bearbeitbares(UUID id, UUID nutzerId) {
		return nurFuerInhaber(eines(id, nutzerId), nutzerId);
	}

	/**
	 * Wie {@link #bearbeitbares}, die Zeile gesperrt bis zum Ende der Transaktion: Wer Buchungen oder den bekannten
	 * Kontostand ändert, wartet auf den anderen.
	 */
	public Bankkonto bearbeitbaresGesperrt(UUID id, UUID nutzerId) {
		return nurFuerInhaber(repository.findSichtbaresGesperrt(id, nutzerId).orElseThrow(() -> nichtGefunden(id)),
				nutzerId);
	}

	/**
	 * Ob der Nutzer das Konto ändern und löschen darf, ebenso seine Buchungen: ein eigenes oder ein gemeinsames (HR-1
	 * bis HR-3). Die Antworten liefern es aus, damit die SPA die Regel nicht nachbaut.
	 */
	public static boolean bearbeitbar(Bankkonto bankkonto, UUID nutzerId) {
		return bankkonto.getInhaber() == null || bankkonto.getInhaber().equals(nutzerId);
	}

	private static Bankkonto nurFuerInhaber(Bankkonto bankkonto, UUID nutzerId) {
		if (!bearbeitbar(bankkonto, nutzerId)) {
			throw new NurFuerInhaberException("Bank account %s belongs to another member.".formatted(bankkonto.getId()));
		}
		return bankkonto;
	}

	private static NichtGefundenException nichtGefunden(UUID id) {
		return new NichtGefundenException("Bank account %s not found.".formatted(id));
	}

	/** Namen der anderen Banken (nicht im Katalog) in den sichtbaren Konten, je Schreibweise einmal. */
	public List<String> andereBanken(UUID nutzerId) {
		return repository.findSichtbareBanknamen(nutzerId);
	}

}
