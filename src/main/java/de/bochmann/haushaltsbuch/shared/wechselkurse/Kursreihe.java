package de.bochmann.haushaltsbuch.shared.wechselkurse;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;

/**
 * Die Kurse von einer Währung in eine andere für einen Zeitraum, z.&nbsp;B. für die Abbuchungen eines Jahres. Fragt
 * {@link #am(LocalDate)} nach einem Tag ohne Kurs (Wochenende, Feiertag, Zukunft), gilt der letzte Kurs davor; der
 * Aufrufer muss davon nichts wissen.
 */
public final class Kursreihe {

	/** Genauigkeit der Division bei Kreuzkursen; gerundet wird erst der umgerechnete Betrag (ADR 0011). */
	static final MathContext GENAUIGKEIT = MathContext.DECIMAL64;

	private final LocalDate von;

	private final LocalDate bis;

	/** Einheiten der Quellwährung je Euro, nach Tag; {@code null} bei EUR. */
	private final @Nullable NavigableMap<LocalDate, BigDecimal> quelle;

	/** Einheiten der Zielwährung je Euro, nach Tag; {@code null} bei EUR. */
	private final @Nullable NavigableMap<LocalDate, BigDecimal> ziel;

	private final boolean gleicheWaehrung;

	private Kursreihe(LocalDate von, LocalDate bis, @Nullable NavigableMap<LocalDate, BigDecimal> quelle,
			@Nullable NavigableMap<LocalDate, BigDecimal> ziel, boolean gleicheWaehrung) {
		this.von = von;
		this.bis = bis;
		this.quelle = quelle;
		this.ziel = ziel;
		this.gleicheWaehrung = gleicheWaehrung;
	}

	/**
	 * @param quelle Euro-Referenzkurse der Quellwährung nach Tag, {@code null} bei EUR; muss auch die Kurse vor
	 *        {@code von} enthalten, die für den ersten Tag gelten können
	 * @param ziel dasselbe für die Zielwährung
	 */
	static Kursreihe ueberEuro(LocalDate von, LocalDate bis, @Nullable NavigableMap<LocalDate, BigDecimal> quelle,
			@Nullable NavigableMap<LocalDate, BigDecimal> ziel) {
		return new Kursreihe(von, bis, quelle, ziel, false);
	}

	/** Quelle und Ziel sind dieselbe Währung: Kurs 1 an jedem Tag, ohne Abfrage. */
	static Kursreihe gleicheWaehrung(LocalDate von, LocalDate bis) {
		return new Kursreihe(von, bis, null, null, true);
	}

	/**
	 * Der Kurs am Tag oder, wenn es an ihm keinen gibt, der letzte davor; leer, wenn keiner verfügbar ist (die EZB
	 * nicht erreichbar war und nichts im Cache liegt, oder sie für die Währung keinen Kurs führt).
	 *
	 * @throws IllegalArgumentException wenn der Tag außerhalb des abgefragten Zeitraums liegt
	 */
	public Optional<Kurs> am(LocalDate datum) {
		if (datum.isBefore(von) || datum.isAfter(bis)) {
			throw new IllegalArgumentException("Date " + datum + " outside of the queried range " + von + " – " + bis);
		}
		if (gleicheWaehrung) {
			return Optional.of(new Kurs(datum, BigDecimal.ONE));
		}
		if (quelle == null) {
			return letzter(ziel, datum).map(z -> new Kurs(z.getKey(), z.getValue()));
		}
		var q = letzter(quelle, datum);
		if (q.isEmpty()) {
			return Optional.empty();
		}
		if (ziel == null) {
			return Optional.of(new Kurs(q.get().getKey(), BigDecimal.ONE.divide(q.get().getValue(), GENAUIGKEIT)));
		}
		return letzter(ziel, datum).map(z -> new Kurs(
				aelteres(q.get().getKey(), z.getKey()),
				z.getValue().divide(q.get().getValue(), GENAUIGKEIT)));
	}

	private static Optional<Map.Entry<LocalDate, BigDecimal>> letzter(
			@Nullable NavigableMap<LocalDate, BigDecimal> kurse, LocalDate datum) {
		return kurse == null ? Optional.empty() : Optional.ofNullable(kurse.floorEntry(datum));
	}

	private static LocalDate aelteres(LocalDate a, LocalDate b) {
		return a.isBefore(b) ? a : b;
	}

}
