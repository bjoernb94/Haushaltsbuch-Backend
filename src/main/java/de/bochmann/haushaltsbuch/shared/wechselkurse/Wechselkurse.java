package de.bochmann.haushaltsbuch.shared.wechselkurse;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Wechselkurse auf Basis der Euro-Referenzkurse der EZB, für alle Module (ADR 0031). Die Kurse werden nicht
 * gespeichert, sondern bei Bedarf geladen und im Cache gehalten:
 * <ul>
 *   <li><b>Einheit Monat:</b> Ein Eintrag im Cache ({@link Monatskurse}, Schlüssel {@link YearMonth}) hält einen
 *   Monat für alle Währungen. Eine Abfrage lädt die fehlenden Monate ihres Zeitraums, aufeinanderfolgende in einer
 *   Anfrage, dazu den Monat davor (für den letzten Kurs vor dem ersten Tag). Monate nach dem laufenden werden nie
 *   geladen, für Tage in der Zukunft gilt der neueste Kurs.</li>
 *   <li><b>Ablauf:</b> Ein Eintrag ist aktuell, wenn er nach der letzten Veröffentlichung geladen wurde, die Kurse
 *   für seinen Monat bringt ({@link Veroeffentlichung}). Abgeschlossene Monate sind damit endgültig, der laufende
 *   wird nach jeder Veröffentlichung neu geladen. Fehlt darin der erwartete Tag (EZB spät, TARGET-Feiertag), wird er
 *   noch genutzt, aber höchstens alle {@code erneutVersuchen} neu geladen, bis der Tag vorbei ist.</li>
 *   <li><b>Fehler:</b> Ist die EZB nicht erreichbar, bleiben die Einträge im Cache und werden auch veraltet genutzt;
 *   was fehlt, ergibt keinen Kurs. Danach gilt {@code pauseNachFehler} lang nur der Cache, damit nicht jede Abfrage
 *   auf den Timeout wartet. Leere Ergebnisse werden nicht gespeichert.</li>
 * </ul>
 * Geladen wird unter einer Sperre, so lösen gleichzeitige Abfragen derselben Monate nur eine Anfrage aus.
 */
public class Wechselkurse {

	/** Die EZB führt Kurse ab dem 4. Januar 1999. */
	static final YearMonth ERSTER_MONAT = YearMonth.of(1999, 1);

	private static final Logger log = LoggerFactory.getLogger(Wechselkurse.class);

	private static final String EURO = Waehrung.EUR.name();

	private final Kursquelle quelle;

	private final Cache cache;

	private final Clock clock;

	private final Veroeffentlichung veroeffentlichung;

	private final Duration erneutVersuchen;

	private final Duration pauseNachFehler;

	private final ReentrantLock ladeSperre = new ReentrantLock();

	private volatile Instant pauseBis = Instant.MIN;

	private volatile Stand stand = new Stand(null, null, null);

	/**
	 * Für den Health-Indikator.
	 *
	 * @param letzterErfolg wann zuletzt Kurse geladen wurden
	 * @param letzterFehler wann das Laden zuletzt scheiterte
	 * @param neuesterKurs der neueste Tag, für den seit dem Start Kurse geladen wurden
	 */
	record Stand(@Nullable Instant letzterErfolg, @Nullable Instant letzterFehler, @Nullable LocalDate neuesterKurs) {
	}

	Wechselkurse(Kursquelle quelle, Cache cache, Clock clock, Veroeffentlichung veroeffentlichung,
			Duration erneutVersuchen, Duration pauseNachFehler) {
		this.quelle = quelle;
		this.cache = cache;
		this.clock = clock;
		this.veroeffentlichung = veroeffentlichung;
		this.erneutVersuchen = erneutVersuchen;
		this.pauseNachFehler = pauseNachFehler;
	}

	/**
	 * Der Kurs am Tag oder, wenn es an ihm keinen gibt, der letzte davor (für Tage in der Zukunft der neueste).
	 *
	 * @return leer, wenn kein Kurs verfügbar ist (EZB nicht erreichbar und nichts im Cache)
	 */
	public Optional<Kurs> kurs(Waehrung quelle, Waehrung ziel, LocalDate datum) {
		return kurs(quelle.name(), ziel.name(), datum);
	}

	/**
	 * Die Kurse für einen Zeitraum, mit einer Abfrage geladen; {@link Kursreihe#am(LocalDate)} gilt wie
	 * {@link #kurs(Waehrung, Waehrung, LocalDate)}.
	 *
	 * @throws IllegalArgumentException wenn {@code bis} vor {@code von} liegt
	 */
	public Kursreihe kurse(Waehrung quelle, Waehrung ziel, LocalDate von, LocalDate bis) {
		return kurse(quelle.name(), ziel.name(), von, bis);
	}

	/** Mit ISO-Codes, solange das Enum {@link Waehrung} nur EUR kennt (#30); für Tests. */
	Optional<Kurs> kurs(String quelle, String ziel, LocalDate datum) {
		return kurse(quelle, ziel, datum, datum).am(datum);
	}

	Kursreihe kurse(String quelle, String ziel, LocalDate von, LocalDate bis) {
		if (bis.isBefore(von)) {
			throw new IllegalArgumentException("Range end " + bis + " before start " + von);
		}
		if (quelle.equals(ziel)) {
			return Kursreihe.gleicheWaehrung(von, bis);
		}
		List<Monatskurse> monate = monate(von, bis);
		return Kursreihe.ueberEuro(von, bis, reihe(monate, quelle), reihe(monate, ziel));
	}

	Stand stand() {
		return stand;
	}

	private static @Nullable NavigableMap<LocalDate, BigDecimal> reihe(List<Monatskurse> monate, String code) {
		if (EURO.equals(code)) {
			return null;
		}
		var reihe = new TreeMap<LocalDate, BigDecimal>();
		monate.forEach(monat -> reihe.putAll(monat.kurse().getOrDefault(code, new TreeMap<>())));
		return reihe;
	}

	/** Die Monate, deren Kurse für den Zeitraum gelten können, aus dem Cache oder neu geladen. */
	private List<Monatskurse> monate(LocalDate von, LocalDate bis) {
		LocalDateTime jetzt = LocalDateTime.now(clock);
		YearMonth laufend = YearMonth.from(jetzt);
		YearMonth erster = frueherer(YearMonth.from(von), laufend).minusMonths(1);
		if (erster.isBefore(ERSTER_MONAT)) {
			erster = ERSTER_MONAT;
		}
		YearMonth letzter = frueherer(YearMonth.from(bis), laufend);

		var monate = new TreeMap<YearMonth, Monatskurse>();
		var fehlend = new ArrayList<YearMonth>();
		for (YearMonth monat = erster; !monat.isAfter(letzter); monat = monat.plusMonths(1)) {
			Monatskurse eintrag = cache.get(monat, Monatskurse.class);
			if (eintrag != null && aktuell(eintrag, jetzt)) {
				monate.put(monat, eintrag);
			}
			else {
				fehlend.add(monat);
			}
		}
		if (!fehlend.isEmpty()) {
			monate.putAll(laden(fehlend));
		}
		return List.copyOf(monate.values());
	}

	private boolean aktuell(Monatskurse eintrag, LocalDateTime jetzt) {
		Optional<LocalDateTime> erwartet = veroeffentlichung.letzte(eintrag.monat(), jetzt);
		if (erwartet.isEmpty()) {
			return true;
		}
		LocalDateTime geladen = LocalDateTime.ofInstant(eintrag.geladenAm(), clock.getZone());
		if (geladen.isBefore(erwartet.get())) {
			return false;
		}
		LocalDate tag = erwartet.get().toLocalDate();
		// Fehlt der Tag noch nach seinem Ende, war es ein Feiertag.
		if (eintrag.enthaelt(tag) || geladen.toLocalDate().isAfter(tag)) {
			return true;
		}
		return jetzt.isBefore(geladen.plus(erneutVersuchen));
	}

	/** Lädt unter der Sperre; was inzwischen ein anderer Aufruf geladen hat, kommt aus dem Cache. */
	private Map<YearMonth, Monatskurse> laden(List<YearMonth> fehlend) {
		ladeSperre.lock();
		try {
			LocalDateTime jetzt = LocalDateTime.now(clock);
			var monate = new HashMap<YearMonth, Monatskurse>();
			var nochFehlend = new ArrayList<YearMonth>();
			for (YearMonth monat : fehlend) {
				Monatskurse eintrag = cache.get(monat, Monatskurse.class);
				if (eintrag != null && aktuell(eintrag, jetzt)) {
					monate.put(monat, eintrag);
				}
				else {
					nochFehlend.add(monat);
				}
			}
			for (List<YearMonth> folge : folgen(nochFehlend)) {
				if (clock.instant().isBefore(pauseBis)) {
					monate.putAll(veraltete(folge));
					continue;
				}
				try {
					monate.putAll(ausQuelle(folge));
				}
				catch (RuntimeException e) {
					fehlgeschlagen(folge, e);
					monate.putAll(veraltete(folge));
				}
			}
			return monate;
		}
		finally {
			ladeSperre.unlock();
		}
	}

	private Map<YearMonth, Monatskurse> ausQuelle(List<YearMonth> folge) {
		var kurse = quelle.laden(folge.getFirst().atDay(1), folge.getLast().atEndOfMonth());
		Instant geladenAm = clock.instant();
		var monate = new HashMap<YearMonth, Monatskurse>();
		for (YearMonth monat : folge) {
			var imMonat = new HashMap<String, NavigableMap<LocalDate, BigDecimal>>();
			kurse.forEach((code, reihe) -> {
				var tage = new TreeMap<>(reihe.subMap(monat.atDay(1), true, monat.atEndOfMonth(), true));
				if (!tage.isEmpty()) {
					imMonat.put(code, tage);
				}
			});
			var eintrag = new Monatskurse(monat, imMonat, geladenAm);
			cache.put(monat, eintrag);
			monate.put(monat, eintrag);
		}
		LocalDate neuester = monate.values().stream()
				.flatMap(eintrag -> eintrag.neuesterTag().stream())
				.reduce(stand.neuesterKurs(), Wechselkurse::spaeterer, Wechselkurse::spaeterer);
		stand = new Stand(geladenAm, stand.letzterFehler(), neuester);
		return monate;
	}

	private void fehlgeschlagen(List<YearMonth> folge, RuntimeException e) {
		Instant jetzt = clock.instant();
		pauseBis = jetzt.plus(pauseNachFehler);
		stand = new Stand(stand.letzterErfolg(), jetzt, stand.neuesterKurs());
		log.warn("Wechselkurse der EZB für {} bis {} nicht abrufbar, {} lang gilt nur der Cache: {}",
				folge.getFirst(), folge.getLast(), pauseNachFehler, e.toString());
	}

	private Map<YearMonth, Monatskurse> veraltete(List<YearMonth> folge) {
		var monate = new HashMap<YearMonth, Monatskurse>();
		for (YearMonth monat : folge) {
			Monatskurse eintrag = cache.get(monat, Monatskurse.class);
			if (eintrag != null) {
				monate.put(monat, eintrag);
			}
		}
		return monate;
	}

	/** Zerlegt aufsteigende Monate in Folgen ohne Lücke, je eine Anfrage. */
	private static List<List<YearMonth>> folgen(List<YearMonth> monate) {
		var folgen = new ArrayList<List<YearMonth>>();
		for (YearMonth monat : monate) {
			if (folgen.isEmpty() || !folgen.getLast().getLast().plusMonths(1).equals(monat)) {
				folgen.add(new ArrayList<>());
			}
			folgen.getLast().add(monat);
		}
		return folgen;
	}

	private static YearMonth frueherer(YearMonth a, YearMonth b) {
		return a.isBefore(b) ? a : b;
	}

	private static @Nullable LocalDate spaeterer(@Nullable LocalDate a, @Nullable LocalDate b) {
		if (a == null) {
			return b;
		}
		return b == null || a.isAfter(b) ? a : b;
	}

}
