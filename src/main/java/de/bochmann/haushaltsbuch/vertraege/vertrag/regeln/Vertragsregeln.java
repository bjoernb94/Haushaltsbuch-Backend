package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Unterbrechung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preis;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Die Aggregatregeln des Vertrags (ADR 0024): Regeln über mehrere Felder, auch über Preise, Einmalkosten und
 * Unterbrechungen. Der Vertrag prüft sie vor jedem Speichern ({@code Vertrag#regelverstoesse}), die Vorschau mit
 * denselben Regeln ({@link Regeldaten#entwurf}). Spring-frei, ohne „heute“ und ohne Datenbank; Vorbedingungen einer
 * Aktion (z.&nbsp;B. der Wiederaufnahme) prüft die Aktion selbst ({@link Wiederaufnahmeregeln}).
 * <p>
 * Liefert alle Verstöße, mit Pfaden in den übergebenen Listen (z.&nbsp;B. {@code preise[2].gueltigAb}); Codes und
 * Parameter stehen in {@code docs/api/vertraege.md}. Fehlende Werte sind hier kein Verstoß (das prüfen die Feldregeln der
 * Anfrage), eine Regel ohne die Werte, die sie braucht, prüft nichts.
 */
public final class Vertragsregeln {

	private Vertragsregeln() {
	}

	/**
	 * Die Angaben, die die Regeln prüfen.
	 *
	 * @param vertragsende letzter Tag des Vertrags ({@code Vertragsdaten#vertragsende}); leer, wenn er nicht endet
	 * @param preise in der Reihenfolge, auf die sich die Pfade beziehen; {@code null} für eine unvollständige Zeile
	 *        (nur in der Vorschau), die keine Regel prüft
	 * @param einmalkosten wie {@code preise}; nur ihre Beträge zählen
	 * @param unterbrechungen wie {@code preise}, in beliebiger Reihenfolge
	 * @param entwurf {@code true} in der Vorschau: Das Formular ist womöglich halb ausgefüllt, daher entfällt
	 *        {@code PassenderWert} (ein noch fehlender Wert der Preissteigerung ist dort kein Fehler)
	 */
	public record Regeldaten(
			@Nullable LocalDate beginn,
			@Nullable LocalDate laufzeitende,
			@Nullable LocalDate gekuendigtZum,
			@Nullable LocalDate vertragsende,
			List<@Nullable Preis> preise,
			@Nullable Steigerungsangabe preissteigerung,
			List<? extends @Nullable Einmalkostenangabe> einmalkosten,
			List<@Nullable Unterbrechung> unterbrechungen,
			boolean entwurf) {
	}

	/** Alle Verstöße, leer, wenn alles passt. */
	public static List<Verstoss> pruefe(Regeldaten daten) {
		var verstoesse = new ArrayList<Verstoss>();
		laufzeitendeNachBeginn(daten, verstoesse);
		preiseAbBeginn(daten, verstoesse);
		preiseBisVertragsende(daten, verstoesse);
		gueltigAbEindeutig(daten, verstoesse);
		gleicheWaehrung(daten, verstoesse);
		passenderWert(daten, verstoesse);
		unterbrechungen(daten, verstoesse);
		return List.copyOf(verstoesse);
	}

	/** {@code LaufzeitendeNachBeginn}: Das Laufzeitende liegt nicht vor dem Beginn. */
	private static void laufzeitendeNachBeginn(Regeldaten daten, List<Verstoss> verstoesse) {
		if (daten.beginn() != null && daten.laufzeitende() != null && daten.laufzeitende().isBefore(daten.beginn())) {
			verstoesse.add(new Verstoss("laufzeitende", "LaufzeitendeNachBeginn", Map.of("beginn", daten.beginn())));
		}
	}

	/**
	 * {@code PreisNichtVorBeginn}: Kein Preis gilt ab einem Tag vor dem Beginn, auch nicht, wenn der Beginn später
	 * nach hinten rückt. {@code ErsterPreisAbBeginn}: Der früheste gilt ab dem Beginn, nicht später (bei gleichem
	 * Datum hängt der Verstoß am ersten).
	 */
	private static void preiseAbBeginn(Regeldaten daten, List<Verstoss> verstoesse) {
		LocalDate beginn = daten.beginn();
		if (beginn == null) {
			return;
		}
		var parameter = Map.<String, Object>of("beginn", beginn);
		int frueheste = -1;
		for (int i = 0; i < daten.preise().size(); i++) {
			var preis = daten.preise().get(i);
			if (preis == null) {
				continue;
			}
			if (preis.gueltigAb().isBefore(beginn)) {
				verstoesse.add(new Verstoss(Verstoss.pfad("preise", i, "gueltigAb"), "PreisNichtVorBeginn", parameter));
			}
			if (frueheste < 0 || preis.gueltigAb().isBefore(daten.preise().get(frueheste).gueltigAb())) {
				frueheste = i;
			}
		}
		if (frueheste >= 0 && daten.preise().get(frueheste).gueltigAb().isAfter(beginn)) {
			verstoesse.add(new Verstoss(Verstoss.pfad("preise", frueheste, "gueltigAb"), "ErsterPreisAbBeginn",
					parameter));
		}
	}

	/**
	 * {@code PreisNichtNachVertragsende}: Kein Preis gilt erst nach dem letzten Vertragstag, er würde nie gezahlt; am
	 * letzten Tag gilt er noch. Ein stornierter Vertrag (Ende vor dem Beginn) behält seinen Preis ab dem Beginn.
	 * Parameter {@code vertragsende}.
	 */
	private static void preiseBisVertragsende(Regeldaten daten, List<Verstoss> verstoesse) {
		LocalDate ende = daten.vertragsende();
		if (ende == null) {
			return;
		}
		LocalDate erlaubtBis = daten.beginn() != null && daten.beginn().isAfter(ende) ? daten.beginn() : ende;
		var parameter = Map.<String, Object>of("vertragsende", ende);
		for (int i = 0; i < daten.preise().size(); i++) {
			var preis = daten.preise().get(i);
			if (preis != null && preis.gueltigAb().isAfter(erlaubtBis)) {
				verstoesse.add(new Verstoss(Verstoss.pfad("preise", i, "gueltigAb"), "PreisNichtNachVertragsende",
						parameter));
			}
		}
	}

	/** {@code GueltigAbEindeutig}: Kein {@code gueltigAb} doppelt; jede Wiederholung ist ein Verstoß. */
	private static void gueltigAbEindeutig(Regeldaten daten, List<Verstoss> verstoesse) {
		Set<LocalDate> gesehen = new HashSet<>();
		for (int i = 0; i < daten.preise().size(); i++) {
			var preis = daten.preise().get(i);
			if (preis != null && !gesehen.add(preis.gueltigAb())) {
				verstoesse.add(new Verstoss(Verstoss.pfad("preise", i, "gueltigAb"), "GueltigAbEindeutig"));
			}
		}
	}

	/**
	 * {@code GleicheWaehrung}: Alle Beträge in der Währung des frühesten Preises (in der Vorschau wie beim Speichern,
	 * gleich in welcher Reihenfolge die Liste steht), ohne Preis (nur in der Vorschau) in der der ersten Einmalkosten;
	 * eine Währung am Vertrag selbst kommt mit #30. Parameter {@code waehrung} ist die erwartete.
	 */
	private static void gleicheWaehrung(Regeldaten daten, List<Verstoss> verstoesse) {
		Currency waehrung = daten.preise().stream().filter(Objects::nonNull).min(Comparator.comparing(Preis::gueltigAb))
				.map(Preis::betrag).map(Betrag::waehrung)
				.orElseGet(() -> daten.einmalkosten().stream().filter(Objects::nonNull).map(Einmalkostenangabe::betrag)
						.filter(betrag -> betrag != null && betrag.waehrung() != null).map(Betrag::waehrung)
						.findFirst().orElse(null));
		if (waehrung == null) {
			return;
		}
		var parameter = Map.<String, Object>of("waehrung", waehrung.getCurrencyCode());
		for (int i = 0; i < daten.preise().size(); i++) {
			var preis = daten.preise().get(i);
			if (preis != null && abweichend(preis.betrag(), waehrung)) {
				verstoesse.add(new Verstoss(Verstoss.pfad("preise", i, "betrag.waehrung"), "GleicheWaehrung", parameter));
			}
		}
		if (daten.preissteigerung() != null && abweichend(daten.preissteigerung().betrag(), waehrung)) {
			verstoesse.add(new Verstoss("preissteigerung.betrag.waehrung", "GleicheWaehrung", parameter));
		}
		for (int i = 0; i < daten.einmalkosten().size(); i++) {
			var eintrag = daten.einmalkosten().get(i);
			if (eintrag != null && abweichend(eintrag.betrag(), waehrung)) {
				verstoesse.add(new Verstoss(Verstoss.pfad("einmalkosten", i, "betrag.waehrung"), "GleicheWaehrung",
						parameter));
			}
		}
	}

	private static boolean abweichend(@Nullable Betrag betrag, Currency waehrung) {
		return betrag != null && betrag.waehrung() != null && !betrag.waehrung().equals(waehrung);
	}

	/**
	 * {@code PassenderWert}: Zur {@code art} der Preissteigerung passt genau ein Wert, bei {@code PROZENT}
	 * {@code prozent}, bei {@code BETRAG} {@code betrag}; ein fehlender oder unpassender Wert ist ein Verstoß an
	 * diesem Feld. Nicht im {@link Regeldaten#entwurf Entwurf}.
	 */
	private static void passenderWert(Regeldaten daten, List<Verstoss> verstoesse) {
		var steigerung = daten.preissteigerung();
		if (daten.entwurf() || steigerung == null || steigerung.art() == null) {
			return;
		}
		boolean prozent = steigerung.art() == Steigerungsart.PROZENT;
		if (prozent != (steigerung.prozent() != null)) {
			verstoesse.add(new Verstoss("preissteigerung.prozent", "PassenderWert"));
		}
		if (prozent == (steigerung.betrag() != null)) {
			verstoesse.add(new Verstoss("preissteigerung.betrag", "PassenderWert"));
		}
	}

	/**
	 * Die Regeln zu den Unterbrechungen (ADR 0023); ohne Unterbrechungen gilt keine.
	 * <ul>
	 *   <li>{@code UnterbrechungenGetrennt}: {@code bis} nicht vor {@code von}, keine Überschneidung, zwischen zweien
	 *   läuft der Vertrag mindestens einen Tag; der Verstoß hängt an der ersten, die nicht passt.</li>
	 *   <li>{@code BeginnVorUnterbrechung}: Der Beginn liegt vor der ersten Unterbrechung (Parameter {@code von}).</li>
	 *   <li>{@code KuendigungNachUnterbrechung}: Gekündigt frühestens zum Tag der letzten Wiederaufnahme
	 *   (Parameter {@code wiederAb}).</li>
	 *   <li>{@code LaufzeitendeNachAktuellemBeginn}: Das Laufzeitende liegt nicht vor dem Tag der letzten
	 *   Wiederaufnahme (Parameter {@code wiederAb}).</li>
	 * </ul>
	 */
	private static void unterbrechungen(Regeldaten daten, List<Verstoss> verstoesse) {
		var reihenfolge = IntStream.range(0, daten.unterbrechungen().size())
				.filter(i -> daten.unterbrechungen().get(i) != null).boxed()
				.sorted(Comparator.comparing(i -> daten.unterbrechungen().get(i).von()))
				.toList();
		if (reihenfolge.isEmpty()) {
			return;
		}
		List<Unterbrechung> sortiert = reihenfolge.stream().map(daten.unterbrechungen()::get).toList();
		for (int i = 0; i < sortiert.size(); i++) {
			var unterbrechung = sortiert.get(i);
			if (unterbrechung.bis().isBefore(unterbrechung.von())
					|| (i > 0 && !unterbrechung.von().isAfter(sortiert.get(i - 1).wiederAb()))) {
				verstoesse.add(new Verstoss(Verstoss.pfad("unterbrechungen", reihenfolge.get(i), "von"),
						"UnterbrechungenGetrennt"));
				break;
			}
		}
		LocalDate von = sortiert.getFirst().von();
		if (daten.beginn() != null && !daten.beginn().isBefore(von)) {
			verstoesse.add(new Verstoss("beginn", "BeginnVorUnterbrechung", Map.of("von", von)));
		}
		LocalDate wiederAb = sortiert.getLast().wiederAb();
		if (daten.gekuendigtZum() != null && daten.gekuendigtZum().isBefore(wiederAb)) {
			verstoesse.add(new Verstoss("gekuendigtZum", "KuendigungNachUnterbrechung", Map.of("wiederAb", wiederAb)));
		}
		if (daten.laufzeitende() != null && daten.laufzeitende().isBefore(wiederAb)) {
			verstoesse.add(new Verstoss("laufzeitende", "LaufzeitendeNachAktuellemBeginn", Map.of("wiederAb", wiederAb)));
		}
	}

}
