package de.bochmann.haushaltsbuch.finanzen.kontoimport.lesen;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Leseauftraege.Lesedatei;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Lesen mit Zeitlimit, ohne Spring und mit eigenen Lesern: Eine Datei, die zu lange braucht, ist zu umfangreich, und
 * die nächste wird trotzdem gelesen, auch wenn der Thread der ersten hängt.
 */
class ZeitbegrenztesLesenTests {

	private static final Duration ZEITLIMIT = Duration.ofMillis(200);

	private static final Leseergebnis GELESEN = new Leseergebnis.Ausgelassen(Dateiergebnis.UNBEKANNTES_FORMAT,
			Dateiformat.CSV, "Gelesen vom Testleser.");

	/** Gibt hängende Leser am Ende frei, damit keine Threads übrig bleiben. */
	private final AtomicBoolean freigabe = new AtomicBoolean();

	private ZeitbegrenztesLesen lesen;

	@AfterEach
	void freigeben() {
		freigabe.set(true);
		lesen.beenden();
	}

	@Test
	void dateiUeberDemZeitlimitIstZuUmfangreich() {
		lesen = new ZeitbegrenztesLesen(ZEITLIMIT, (name, inhalt, konto) -> {
			if (name.equals("langsam.pdf")) {
				try {
					Thread.sleep(Duration.ofMinutes(1));
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			return GELESEN;
		});

		assertThat(lesen.lesen(datei("langsam.pdf")))
				.isEqualTo(new Leseergebnis.Ausgelassen(Dateiergebnis.ZU_UMFANGREICH, null,
						"Lesen nach PT0.2S abgebrochen."));
		assertThat(lesen.bereit()).isTrue();
		assertThat(lesen.lesen(datei("schnell.csv"))).isEqualTo(GELESEN);
	}

	/** Wie PDFBox: Der Leser reagiert nicht auf den Interrupt. */
	@Test
	void naechsteDateiNebenEinemHaengendenThread() {
		lesen = new ZeitbegrenztesLesen(ZEITLIMIT, (name, inhalt, konto) -> {
			if (name.equals("haengt.pdf")) {
				haengen();
			}
			return GELESEN;
		});

		assertThat(lesen.lesen(datei("haengt.pdf")).ergebnis()).isEqualTo(Dateiergebnis.ZU_UMFANGREICH);

		assertThat(lesen.bereit()).isTrue();
		assertThat(lesen.lesen(datei("schnell.csv"))).isEqualTo(GELESEN);
	}

	@Test
	void wartetBeiZuVielenHaengendenThreads() throws InterruptedException {
		lesen = new ZeitbegrenztesLesen(ZEITLIMIT, (name, inhalt, konto) -> {
			if (name.equals("haengt.pdf")) {
				haengen();
			}
			return GELESEN;
		});
		for (int i = 0; i < ZeitbegrenztesLesen.HAENGEND_HOECHSTENS; i++) {
			assertThat(lesen.lesen(datei("haengt.pdf")).ergebnis()).isEqualTo(Dateiergebnis.ZU_UMFANGREICH);
		}

		assertThat(lesen.bereit()).isFalse();

		freigabe.set(true);
		long bis = System.nanoTime() + Duration.ofSeconds(5).toNanos();
		while (!lesen.bereit() && System.nanoTime() < bis) {
			Thread.sleep(10);
		}
		assertThat(lesen.bereit()).isTrue();
		assertThat(lesen.lesen(datei("schnell.csv"))).isEqualTo(GELESEN);
	}

	@Test
	void fehlerDesLesersKommtAn() {
		lesen = new ZeitbegrenztesLesen(ZEITLIMIT, (name, inhalt, konto) -> {
			throw new IllegalArgumentException("kaputt");
		});

		assertThatThrownBy(() -> lesen.lesen(datei("kaputt.csv")))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("kaputt");
	}

	@Test
	void unterbrochenBeimHerunterfahren() throws InterruptedException {
		var begonnen = new CountDownLatch(1);
		lesen = new ZeitbegrenztesLesen(Duration.ofMinutes(1), (name, inhalt, konto) -> {
			begonnen.countDown();
			haengen();
			return GELESEN;
		});
		var fehler = new Throwable[1];
		Thread job = Thread.ofPlatform().start(() -> {
			try {
				lesen.lesen(datei("haengt.pdf"));
			}
			catch (RuntimeException e) {
				fehler[0] = e;
			}
		});
		assertThat(begonnen.await(5, TimeUnit.SECONDS)).isTrue();

		job.interrupt();
		job.join(Duration.ofSeconds(5));

		assertThat(fehler[0]).isInstanceOf(ZeitbegrenztesLesen.LesenUnterbrochenException.class);
	}

	/** Bis zur Freigabe; ein Interrupt beendet es nicht. */
	private void haengen() {
		while (!freigabe.get()) {
			LockSupport.parkNanos(Duration.ofMillis(5).toNanos());
		}
	}

	private static Lesedatei datei(String name) {
		return new Lesedatei(UUID.randomUUID(), name, new byte[0], null);
	}

}
