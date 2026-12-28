package de.bochmann.haushaltsbuch.finanzen.bankkonto.kennzahlen;

import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import de.bochmann.haushaltsbuch.shared.wechselkurse.Kurs;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/**
 * Beträge der Bankkonten in die Haushaltswährung, alle mit dem heutigen Kurs, auch die Veränderung im Monat (ADR
 * 0033, #327). Merkt sich für den Hinweis an den Summen, ob umgerechnet wurde, ob ein Konto fehlte und den Tag des
 * neuesten verwendeten Kurses. Eine Instanz je Anfrage.
 */
public final class Umrechnung {

	/** Der heutige Kurs in die Haushaltswährung; ohne Spring, damit Tests ihn festlegen können. */
	@FunctionalInterface
	public interface Kurse {

		/** @return leer, wenn es keinen gibt (EZB nicht erreichbar und nichts im Cache) */
		Optional<Kurs> heute(Waehrung waehrung);

	}

	private final Waehrung ziel;

	private final Kurse kurse;

	private boolean umgerechnet;

	private boolean unvollstaendig;

	private @Nullable LocalDate kursVom;

	public Umrechnung(Waehrung ziel, Kurse kurse) {
		this.ziel = ziel;
		this.kurse = kurse;
	}

	public Waehrung ziel() {
		return ziel;
	}

	/**
	 * Ein einzelner Betrag zur Anzeige neben dem Original (FÜ-6); zählt nicht für die Kennzeichen der Summen.
	 *
	 * @return {@code null} in der Haushaltswährung oder ohne Kurs
	 */
	public @Nullable Betrag einzeln(Waehrung waehrung, BigDecimal betrag) {
		if (waehrung == ziel) {
			return null;
		}
		return ungerundet(waehrung, betrag).map(wert -> new Betrag(wert, ziel).gerundet()).orElse(null);
	}

	/**
	 * Wie {@link #einzeln}, ungerundet und in der Haushaltswährung der Betrag selbst, etwa zum Vergleichen; zählt nicht
	 * für die Kennzeichen der Summen.
	 *
	 * @return leer ohne Kurs
	 */
	public Optional<BigDecimal> ungerundet(Waehrung waehrung, BigDecimal betrag) {
		if (waehrung == ziel) {
			return Optional.of(betrag);
		}
		return kurse.heute(waehrung).map(kurs -> kurs.umgerechnet(betrag));
	}

	/**
	 * Der Betrag in der Haushaltswährung, ungerundet, für eine Summe: Ohne Kurs fehlt er in ihr, und die Summe ist
	 * {@link #unvollstaendig()}.
	 */
	public Optional<BigDecimal> fuerSumme(Waehrung waehrung, BigDecimal betrag) {
		if (waehrung == ziel) {
			return Optional.of(betrag);
		}
		Optional<Kurs> kurs = kurse.heute(waehrung);
		if (kurs.isEmpty()) {
			unvollstaendig = true;
			return Optional.empty();
		}
		umgerechnet = true;
		if (kursVom == null || kurs.get().datum().isAfter(kursVom)) {
			kursVom = kurs.get().datum();
		}
		return Optional.of(kurs.get().umgerechnet(betrag));
	}

	/**
	 * Summe in der Haushaltswährung, erst die Summe gerundet (ADR 0011); ohne Einträge {@code 0}.
	 *
	 * @param betrag je Eintrag Währung und Betrag
	 */
	public <T> Betrag summe(List<? extends T> eintraege, Function<? super T, Waehrung> waehrung,
			Function<? super T, BigDecimal> betrag) {
		BigDecimal summe = Geld.NULL;
		for (T eintrag : eintraege) {
			summe = summe.add(fuerSumme(waehrung.apply(eintrag), betrag.apply(eintrag)).orElse(Geld.NULL));
		}
		return new Betrag(summe, ziel).gerundet();
	}

	/** Ob eine Summe einen umgerechneten Betrag enthält. */
	public boolean umgerechnet() {
		return umgerechnet;
	}

	/** Ob in einer Summe ein Betrag fehlt, weil es keinen Kurs gab. */
	public boolean unvollstaendig() {
		return unvollstaendig;
	}

	/** Tag des neuesten Kurses, mit dem für eine Summe umgerechnet wurde; {@code null} ohne. */
	public @Nullable LocalDate kursVom() {
		return kursVom;
	}

}
