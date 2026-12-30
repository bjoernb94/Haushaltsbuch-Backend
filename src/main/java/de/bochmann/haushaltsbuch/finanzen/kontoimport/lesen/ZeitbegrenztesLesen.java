package de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Leseauftraege.Lesedatei;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Liest eine Datei in einem eigenen Thread mit Zeitlimit ({@code haushaltsbuch.kontoimport.lese-zeitlimit}), damit eine
 * präparierte oder sehr große Datei den Job nicht aufhält. Läuft das Zeitlimit ab, ist die Datei zu umfangreich.
 * <p>
 * PDFBox reagiert nicht auf Interrupts; ein abgebrochener Thread kann also weiterlaufen. Dann bekommt die nächste Datei
 * einen neuen Thread. Hängen {@value #HAENGEND_HOECHSTENS} abgelöste Threads, liest der Job nicht weiter, bis einer
 * endet ({@link #bereit()}). So belegen präparierte Dateien nicht beliebig viele Threads und nicht beliebig viel
 * Speicher.
 */
@Component
class ZeitbegrenztesLesen {

	private static final Logger log = LoggerFactory.getLogger(ZeitbegrenztesLesen.class);

	/** Die Arbeit des Lesers aus der Bibliothek; in Tests ein eigener. */
	@FunctionalInterface
	interface Leser {

		Leseergebnis lesen(String name, byte[] inhalt, Kontobezug konto);

	}

	static final int HAENGEND_HOECHSTENS = 2;

	/** So lange darf der Thread nach dem Interrupt brauchen, um zu enden, bevor er als hängend gilt. */
	private static final Duration ENDE_ABWARTEN = Duration.ofSeconds(1);

	private final Duration zeitlimit;

	private final Leser leser;

	private ExecutorService thread = neuerThread();

	/** Threads, die nach Ablauf des Zeitlimits ersetzt wurden und noch laufen können. */
	private final List<ExecutorService> abgeloeste = new ArrayList<>();

	@Autowired
	ZeitbegrenztesLesen(@Value("${haushaltsbuch.kontoimport.lese-zeitlimit}") Duration zeitlimit) {
		this(zeitlimit, Auszugleser::lesen);
	}

	ZeitbegrenztesLesen(Duration zeitlimit, Leser leser) {
		this.zeitlimit = zeitlimit;
		this.leser = leser;
	}

	/** Ob eine Datei gelesen werden kann; nein, solange {@value #HAENGEND_HOECHSTENS} abgelöste Threads laufen. */
	synchronized boolean bereit() {
		if (abgeloeste.removeIf(ExecutorService::isTerminated)) {
			log.info("Ein abgelöster Lese-Thread des Kontoimports ist beendet, {} laufen noch.", abgeloeste.size());
		}
		return abgeloeste.size() < HAENGEND_HOECHSTENS;
	}

	/**
	 * @throws LesenUnterbrochenException wenn der aufrufende Thread unterbrochen wird (Herunterfahren)
	 */
	synchronized Leseergebnis lesen(Lesedatei datei) {
		Future<Leseergebnis> ergebnis = thread.submit(() -> leser.lesen(datei.name(), datei.inhalt(), datei.konto()));
		try {
			return ergebnis.get(zeitlimit.toMillis(), TimeUnit.MILLISECONDS);
		}
		catch (TimeoutException e) {
			ergebnis.cancel(true);
			abloesen();
			log.warn("Lesen der Datei {} nach {} abgebrochen; sie gilt als zu umfangreich.", datei.dateiId(),
					zeitlimit);
			return new Leseergebnis.Ausgelassen(Dateiergebnis.ZU_UMFANGREICH, null,
					"Lesen nach %s abgebrochen.".formatted(zeitlimit));
		}
		catch (ExecutionException e) {
			if (e.getCause() instanceof RuntimeException ursache) {
				throw ursache;
			}
			throw new IllegalStateException("Reading file %s failed.".formatted(datei.dateiId()), e.getCause());
		}
		catch (InterruptedException e) {
			ergebnis.cancel(true);
			Thread.currentThread().interrupt();
			throw new LesenUnterbrochenException();
		}
	}

	/** Beendet sich der Thread nach dem Interrupt nicht gleich, liest die nächste Datei in einem neuen. */
	private void abloesen() {
		thread.shutdownNow();
		try {
			if (thread.awaitTermination(ENDE_ABWARTEN.toMillis(), TimeUnit.MILLISECONDS)) {
				thread = neuerThread();
				return;
			}
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		log.warn("Der Lese-Thread des Kontoimports reagiert nicht und wird ersetzt.");
		abgeloeste.add(thread);
		thread = neuerThread();
	}

	@PreDestroy
	synchronized void beenden() {
		thread.shutdownNow();
		abgeloeste.forEach(ExecutorService::shutdownNow);
	}

	/** Daemon, damit ein hängender Thread das Herunterfahren nicht aufhält. */
	private static ExecutorService neuerThread() {
		return Executors.newSingleThreadExecutor(Thread.ofPlatform().name("kontoimport-lesen").daemon().factory());
	}

	/** Das Lesen wurde unterbrochen, weil das Backend herunterfährt; weder die Datei noch der Import ist schuld. */
	static final class LesenUnterbrochenException extends RuntimeException {

		LesenUnterbrochenException() {
			super("Reading was interrupted.", null, false, false);
		}

	}

}
