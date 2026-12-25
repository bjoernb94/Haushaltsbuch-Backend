package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Bankkonten für andere Themen des Moduls (Buchungen, später der Kontoimport): dieselben Zugriffsregeln wie bei
 * {@link SichtbareBankkonten}, ohne das Konto selbst herauszugeben. Läuft in der Transaktion des Aufrufers.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Bankkonten {

	private final SichtbareBankkonten sichtbare;

	private final BankkontoRepository repository;

	Bankkonten(SichtbareBankkonten sichtbare, BankkontoRepository repository) {
		this.sichtbare = sichtbare;
		this.repository = repository;
	}

	/** Alle Konten, die der Nutzer sehen darf, z.&nbsp;B. für den Datenexport. */
	public List<Kontobezug> sichtbare(UUID nutzerId) {
		return sichtbare.alle(nutzerId).stream().map(bankkonto -> Kontobezug.aus(bankkonto, nutzerId)).toList();
	}

	/** @throws NichtGefundenException wie bei {@link SichtbareBankkonten#eines} */
	public Kontobezug sichtbares(UUID id, UUID nutzerId) {
		return Kontobezug.aus(sichtbare.eines(id, nutzerId), nutzerId);
	}

	/**
	 * Ein Konto, dessen Buchungen der Nutzer ändern darf (HR-1 bis HR-3), ohne es zu sperren, z.&nbsp;B. für eine
	 * Vorschau.
	 *
	 * @throws NichtGefundenException wie bei {@link SichtbareBankkonten#eines}
	 * @throws NurFuerInhaberException wie bei {@link SichtbareBankkonten#bearbeitbares}
	 */
	public Kontobezug bearbeitbares(UUID id, UUID nutzerId) {
		return Kontobezug.aus(sichtbare.bearbeitbares(id, nutzerId), nutzerId);
	}

	/**
	 * Wie {@link #bearbeitbares}, mit gesperrter Zeile bis zum Ende der Transaktion: Änderungen an den Buchungen eines
	 * Kontos laufen nacheinander, damit z.&nbsp;B. zwei erste Buchungen nicht beide einen Kontostand anlegen.
	 */
	public Kontobezug zumBuchen(UUID id, UUID nutzerId) {
		return Kontobezug.aus(sichtbare.bearbeitbaresGesperrt(id, nutzerId), nutzerId);
	}

	/**
	 * Nach jeder Änderung an Buchungen, bekanntem Kontostand oder Importen, ohne die {@code version} des Kontos zu
	 * erhöhen: Sonst gäbe eine neue Buchung beim gleichzeitigen Bearbeiten des Kontos einen Konflikt. Schreibt vorher
	 * alle Änderungen und leert danach den Persistenzkontext, damit niemand den alten Stand liest; danach also nur
	 * noch Antworten bauen.
	 */
	public void buchungsstandErhoehen(UUID id) {
		repository.buchungsstandErhoehen(id);
	}

}
