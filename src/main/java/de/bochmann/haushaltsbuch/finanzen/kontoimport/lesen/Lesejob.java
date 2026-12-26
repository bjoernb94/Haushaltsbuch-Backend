package de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Leseauftraege;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Leseauftraege.Leseauftrag;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Liest die Dateien aller Importe, die gelesen werden, im kurzen Takt aus {@code application.yml} (ADR 0041). Was zu
 * tun ist, steht in der Datenbank; nach einem Neustart geht es mit den ungelesenen Dateien weiter. Reihum je Import
 * eine Datei, damit ein Import mit vielen Dateien andere nicht aufhält, bis keiner mehr eine hat.
 */
@Component
class Lesejob {

	private final Leseauftraege leseauftraege;

	private final Lesevorgang lesevorgang;

	Lesejob(Leseauftraege leseauftraege, Lesevorgang lesevorgang) {
		this.leseauftraege = leseauftraege;
		this.lesevorgang = lesevorgang;
	}

	@Scheduled(cron = "${haushaltsbuch.kontoimport.zeitplan}")
	void ausfuehren() {
		boolean weiter = true;
		while (weiter) {
			weiter = false;
			for (Leseauftrag auftrag : leseauftraege.faellige()) {
				weiter |= lesevorgang.naechsteDateiLesen(auftrag);
			}
		}
	}

}
