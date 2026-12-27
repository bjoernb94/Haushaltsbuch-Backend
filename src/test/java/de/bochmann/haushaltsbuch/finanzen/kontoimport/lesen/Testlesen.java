package de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen;

import org.springframework.context.ApplicationContext;

/**
 * Liest in Tests anderer Pakete alle Dateien, die gelesen werden sollen, wie der Job im Takt ({@link Lesejob}); der
 * Job selbst bleibt in seinem Paket.
 */
public final class Testlesen {

	private Testlesen() {
	}

	public static void allesLesen(ApplicationContext kontext) {
		kontext.getBean(Lesejob.class).ausfuehren();
	}

}
