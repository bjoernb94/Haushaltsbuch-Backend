package de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Leseauftraege;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Leseauftraege.Leseauftrag;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Leseauftraege.Lesedatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.Kontoauszuege;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fachdaten.WechseltHaushalt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

/**
 * Liest eine Datei eines Imports in drei Schritten: Versuch zählen und Inhalt holen (eigene Transaktion), lesen (ohne
 * Transaktion, das dauert; in eigenem Thread mit Zeitlimit, {@link ZeitbegrenztesLesen}), Ergebnis und Auszug zusammen
 * speichern. Was an der Datei scheitert, ist ein Ergebnis
 * ({@link Auszugleser}); scheitert etwas anderes, zählt es als Fehlversuch des Imports (ADR 0041).
 */
@Component
@WechseltHaushalt("Der Job läuft ohne Request und liest die Dateien eines Imports in dessen Haushalt.")
class Lesevorgang {

	private static final Logger log = LoggerFactory.getLogger(Lesevorgang.class);

	private final Leseauftraege leseauftraege;

	private final Kontoauszuege kontoauszuege;

	private final ZeitbegrenztesLesen lesen;

	private final TransactionTemplate transaktion;

	Lesevorgang(Leseauftraege leseauftraege, Kontoauszuege kontoauszuege, ZeitbegrenztesLesen lesen,
			PlatformTransactionManager transaktionen) {
		this.leseauftraege = leseauftraege;
		this.kontoauszuege = kontoauszuege;
		this.lesen = lesen;
		this.transaktion = new TransactionTemplate(transaktionen);
	}

	/**
	 * Liest die nächste Datei des Imports, wenn es eine gibt.
	 *
	 * @return ob eine Datei gelesen wurde, es also noch etwas zu tun geben kann; nein auch, solange Lese-Threads hängen
	 */
	boolean naechsteDateiLesen(Leseauftrag auftrag) {
		// Vor dem Zählen des Versuchs: Eine Datei, die nur wartet, soll keinen Versuch verlieren.
		if (!lesen.bereit()) {
			return false;
		}
		return HaushaltKontext.fuer(auftrag.haushaltId(), () -> {
			try {
				Optional<Lesedatei> datei = leseauftraege.naechsteDatei(auftrag.kontoimportId());
				if (datei.isEmpty()) {
					return false;
				}
				Lesedatei lesedatei = datei.get();
				Leseergebnis ergebnis = lesen.lesen(lesedatei);
				transaktion.executeWithoutResult(status -> {
					boolean vermerkt = leseauftraege.ergebnisVermerken(auftrag.kontoimportId(), lesedatei.dateiId(),
							ergebnis.ergebnis(), ergebnis.format());
					if (vermerkt && ergebnis instanceof Leseergebnis.Gelesen gelesen) {
						kontoauszuege.speichern(lesedatei.dateiId(), gelesen.auszug());
					}
				});
				protokollieren(auftrag, lesedatei, ergebnis);
				return true;
			}
			catch (ZeitbegrenztesLesen.LesenUnterbrochenException e) {
				// Das Backend fährt herunter; der Versuch an der Datei ist gezählt wie bei einem Absturz.
				return false;
			}
			catch (RuntimeException e) {
				log.warn("Lesen im Kontoimport {} gescheitert.", auftrag.kontoimportId(), e);
				leseauftraege.fehlversuchVermerken(auftrag.kontoimportId());
				return false;
			}
		});
	}

	/**
	 * Eine ausgelassene Datei mit Grund und Meldung. {@code NICHT_LESBAR} als Warnung: Das Format ist erkannt, der
	 * Leser kommt mit der Datei aber nicht zurecht; oft ist das eine Lücke im Leser, die sich beheben lässt. Die
	 * übrigen Gründe liegen an der Datei (Passwort, andere Bank, anderes Konto …).
	 */
	private static void protokollieren(Leseauftrag auftrag, Lesedatei datei, Leseergebnis ergebnis) {
		if (!(ergebnis instanceof Leseergebnis.Ausgelassen ausgelassen)) {
			log.debug("Datei {} des Kontoimports {} gelesen.", datei.dateiId(), auftrag.kontoimportId());
			return;
		}
		Level level = ausgelassen.ergebnis() == Dateiergebnis.NICHT_LESBAR ? Level.WARN : Level.INFO;
		log.atLevel(level).log("Datei {} des Kontoimports {} ausgelassen ({}, Format {}): {}", datei.dateiId(),
				auftrag.kontoimportId(), ausgelassen.ergebnis(),
				ausgelassen.format() == null ? "unbekannt" : ausgelassen.format(), ausgelassen.meldung());
	}

}
