package de.bochmann.haushaltsbuch.vertraege.vertrag.regeln;

import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Unterbrechung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Unterbrechungsart;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Erhoehungsrhythmus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Preis;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import de.bochmann.haushaltsbuch.vertraege.vertrag.regeln.Vertragsregeln.Regeldaten;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Map;

import static de.bochmann.haushaltsbuch.shared.geld.Betrag.euro;
import static org.assertj.core.api.Assertions.assertThat;

/** Vertrag ab 01.01.2025, wenn nicht anders angegeben. */
class VertragsregelnTests {

	private static final LocalDate BEGINN = LocalDate.of(2025, 1, 1);

	private static final Betrag FRANKEN = new Betrag(new BigDecimal("10.00"), Currency.getInstance("CHF"));

	/** Unterbrochen im März 2025, wieder ab 01.04.2025. */
	private static final Unterbrechung MAERZ = new Unterbrechung(LocalDate.of(2025, 3, 1), LocalDate.of(2025, 3, 31),
			Unterbrechungsart.KUENDIGUNG);

	private record Steigerung(Steigerungsart art, BigDecimal prozent, Betrag betrag, Erhoehungsrhythmus rhythmus,
			LocalDate naechsteAm) implements Steigerungsangabe {
	}

	private record Kosten(String bezeichnung, Betrag betrag, LocalDate faelligAm) implements Einmalkostenangabe {
	}

	private static Preis preis(String gueltigAb) {
		return new Preis(LocalDate.parse(gueltigAb), euro("10.00"));
	}

	private static Regeldaten preise(Preis... preise) {
		return new Regeldaten(BEGINN, null, null, null, Arrays.asList(preise), null, List.of(), List.of(), false);
	}

	private static Regeldaten mitUnterbrechungen(LocalDate beginn, LocalDate laufzeitende, LocalDate gekuendigtZum,
			Unterbrechung... unterbrechungen) {
		return new Regeldaten(beginn, laufzeitende, gekuendigtZum, null, List.of(new Preis(beginn, euro("10.00"))), null,
				List.of(), Arrays.asList(unterbrechungen), false);
	}

	@Test
	void gueltigeAngabenOhneVerstoss() {
		var daten = new Regeldaten(BEGINN, LocalDate.of(2026, 1, 1), LocalDate.of(2025, 12, 31), LocalDate.of(2025, 12, 31),
				List.of(preis("2025-06-01"), preis("2025-01-01")),
				new Steigerung(Steigerungsart.PROZENT, BigDecimal.TWO, null, Erhoehungsrhythmus.JAEHRLICH, BEGINN),
				List.of(new Kosten("Router", euro("50.00"), BEGINN)), List.of(MAERZ), false);

		assertThat(Vertragsregeln.pruefe(daten)).isEmpty();
	}

	@Test
	void laufzeitendeNachBeginn() {
		var daten = new Regeldaten(BEGINN, BEGINN.minusDays(1), null, null, List.of(preis("2025-01-01")), null, List.of(),
				List.of(), false);

		assertThat(Vertragsregeln.pruefe(daten))
				.containsExactly(new Verstoss("laufzeitende", "LaufzeitendeNachBeginn", Map.of("beginn", BEGINN)));
	}

	/** Jeder Preis vor dem Beginn ist ein Verstoß; der früheste gilt ab dem Beginn, sonst Verstoß an ihm. */
	@Test
	void preiseAbBeginn() {
		assertThat(Vertragsregeln.pruefe(preise(preis("2025-01-01"), preis("2024-12-31"), preis("2024-06-01"))))
				.containsExactly(
						new Verstoss("preise[1].gueltigAb", "PreisNichtVorBeginn", Map.of("beginn", BEGINN)),
						new Verstoss("preise[2].gueltigAb", "PreisNichtVorBeginn", Map.of("beginn", BEGINN)));
		assertThat(Vertragsregeln.pruefe(preise(preis("2025-06-01"), preis("2025-02-01"))))
				.containsExactly(new Verstoss("preise[1].gueltigAb", "ErsterPreisAbBeginn", Map.of("beginn", BEGINN)));
	}

	/** Nach dem letzten Vertragstag gilt kein Preis mehr; am letzten Tag noch. */
	@Test
	void preiseBisVertragsende() {
		var ende = LocalDate.of(2025, 6, 30);
		var daten = new Regeldaten(BEGINN, null, ende, ende,
				List.of(preis("2025-01-01"), preis("2025-06-30"), preis("2025-07-01"), preis("2026-01-01")), null,
				List.of(), List.of(), false);

		assertThat(Vertragsregeln.pruefe(daten)).containsExactly(
				new Verstoss("preise[2].gueltigAb", "PreisNichtNachVertragsende", Map.of("vertragsende", ende)),
				new Verstoss("preise[3].gueltigAb", "PreisNichtNachVertragsende", Map.of("vertragsende", ende)));
	}

	/** Storniert (Ende vor dem Beginn): Der Preis ab dem Beginn bleibt erlaubt, einer danach nicht. */
	@Test
	void stornierterVertragBehaeltSeinenPreis() {
		var ende = BEGINN.minusDays(1);

		assertThat(Vertragsregeln.pruefe(new Regeldaten(BEGINN, null, ende, ende, List.of(preis("2025-01-01")), null,
				List.of(), List.of(), false))).isEmpty();
		assertThat(Vertragsregeln.pruefe(new Regeldaten(BEGINN, null, ende, ende,
				List.of(preis("2025-01-01"), preis("2025-01-02")), null, List.of(), List.of(), false)))
				.containsExactly(new Verstoss("preise[1].gueltigAb", "PreisNichtNachVertragsende",
						Map.of("vertragsende", ende)));
	}

	/** Die Wiederholung ist der Verstoß, auch mehrfach; unvollständige Zeilen ({@code null}) zählen nicht. */
	@Test
	void gueltigAbEindeutig() {
		assertThat(Vertragsregeln.pruefe(preise(preis("2025-01-01"), null, preis("2025-01-01"), preis("2025-01-01"))))
				.containsExactly(new Verstoss("preise[2].gueltigAb", "GueltigAbEindeutig"),
						new Verstoss("preise[3].gueltigAb", "GueltigAbEindeutig"));
	}

	/** Alle Beträge in der Währung des ersten Preises; ohne Preis zählt die der ersten Einmalkosten. */
	@Test
	void gleicheWaehrung() {
		var eur = Map.<String, Object>of("waehrung", "EUR");
		var daten = new Regeldaten(BEGINN, null, null, null,
				List.of(preis("2025-01-01"), new Preis(LocalDate.of(2025, 6, 1), FRANKEN)),
				new Steigerung(Steigerungsart.BETRAG, null, FRANKEN, Erhoehungsrhythmus.JAEHRLICH, BEGINN),
				List.of(new Kosten("Router", euro("50.00"), BEGINN), new Kosten("Kabel", FRANKEN, BEGINN)), List.of(),
				false);

		assertThat(Vertragsregeln.pruefe(daten)).containsExactly(
				new Verstoss("preise[1].betrag.waehrung", "GleicheWaehrung", eur),
				new Verstoss("preissteigerung.betrag.waehrung", "GleicheWaehrung", eur),
				new Verstoss("einmalkosten[1].betrag.waehrung", "GleicheWaehrung", eur));

		var ohnePreis = new Regeldaten(null, null, null, null, List.of(),  null,
				List.of(new Kosten(null, FRANKEN, null), new Kosten("Router", euro("50.00"), null)), List.of(), true);
		assertThat(Vertragsregeln.pruefe(ohnePreis)).containsExactly(
				new Verstoss("einmalkosten[1].betrag.waehrung", "GleicheWaehrung", Map.of("waehrung", "CHF")));
	}

	/** Zur Art passt genau ein Wert; im Entwurf (Vorschau) ist das noch kein Fehler. */
	@Test
	void passenderWert() {
		var steigerung = new Steigerung(Steigerungsart.PROZENT, null, euro("1.00"), Erhoehungsrhythmus.JAEHRLICH, BEGINN);
		var daten = new Regeldaten(BEGINN, null, null, null, List.of(preis("2025-01-01")), steigerung, List.of(), List.of(),
				false);

		assertThat(Vertragsregeln.pruefe(daten)).containsExactly(
				new Verstoss("preissteigerung.prozent", "PassenderWert"),
				new Verstoss("preissteigerung.betrag", "PassenderWert"));
		assertThat(Vertragsregeln.pruefe(new Regeldaten(BEGINN, null, null, null, List.of(preis("2025-01-01")), steigerung,
				List.of(), List.of(), true))).isEmpty();
	}

	@Test
	void passendZuDenUnterbrechungen() {
		assertThat(Vertragsregeln.pruefe(mitUnterbrechungen(BEGINN, LocalDate.of(2025, 4, 1), LocalDate.of(2025, 4, 1),
				MAERZ))).isEmpty();
		// Ohne Unterbrechungen gelten nur die übrigen Regeln.
		assertThat(Vertragsregeln.pruefe(mitUnterbrechungen(LocalDate.of(2025, 6, 1), null, null))).isEmpty();
	}

	@Test
	void verstoesseGegenDieUnterbrechungen() {
		var wiederAb = Map.<String, Object>of("wiederAb", LocalDate.of(2025, 4, 1));

		assertThat(Vertragsregeln.pruefe(mitUnterbrechungen(LocalDate.of(2025, 3, 1), null, null, MAERZ)))
				.containsExactly(new Verstoss("beginn", "BeginnVorUnterbrechung", Map.of("von", MAERZ.von())));
		assertThat(Vertragsregeln.pruefe(mitUnterbrechungen(BEGINN, LocalDate.of(2025, 3, 31), LocalDate.of(2025, 3, 31),
				MAERZ))).containsExactly(
						new Verstoss("gekuendigtZum", "KuendigungNachUnterbrechung", wiederAb),
						new Verstoss("laufzeitende", "LaufzeitendeNachAktuellemBeginn", wiederAb));
	}

	/**
	 * Überschneidet sich, endet vor dem Beginn oder lässt keinen Tag dazwischen: Verstoß an der ersten, die nicht
	 * passt, mit ihrer Position in der Liste (nicht in der sortierten); {@code null} zählt nicht.
	 */
	@Test
	void unterbrechungenGetrennt() {
		var april = new Unterbrechung(LocalDate.of(2025, 4, 1), LocalDate.of(2025, 4, 30), Unterbrechungsart.KUENDIGUNG);
		var mai = new Unterbrechung(LocalDate.of(2025, 5, 2), LocalDate.of(2025, 5, 1), Unterbrechungsart.KUENDIGUNG);

		assertThat(Vertragsregeln.pruefe(mitUnterbrechungen(BEGINN, null, null, null, april, MAERZ)))
				.containsExactly(new Verstoss("unterbrechungen[1].von", "UnterbrechungenGetrennt"));
		assertThat(Vertragsregeln.pruefe(mitUnterbrechungen(BEGINN, null, null, mai, MAERZ)))
				.containsExactly(new Verstoss("unterbrechungen[0].von", "UnterbrechungenGetrennt"));
	}

	/** Ohne die Werte, die eine Regel braucht, prüft sie nichts; das melden die Feldregeln der Anfrage. */
	@Test
	void fehlendeWerteSindKeinVerstoss() {
		var daten = new Regeldaten(null, LocalDate.of(2000, 1, 1), null, null, Arrays.asList(null, preis("1999-01-01")),
				new Steigerung(null, null, null, null, null), List.of(new Kosten(null, null, null)),
				Arrays.asList((Unterbrechung) null), false);

		assertThat(Vertragsregeln.pruefe(daten)).isEmpty();
	}

}
