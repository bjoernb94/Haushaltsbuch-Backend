package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.FachmodulTest;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.geld.Betrag;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Verlaengerung;
import de.bochmann.haushaltsbuch.vertraege.berechnung.laufzeit.Zahlweise;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Erhoehungsrhythmus;
import de.bochmann.haushaltsbuch.vertraege.berechnung.preis.Steigerungsart;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static de.bochmann.haushaltsbuch.shared.geld.Betrag.euro;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Jeder Weg, der einen Vertrag speichert, prüft die {@code Vertragsregeln} (ADR 0024): Anlegen, Ändern (auch mit
 * Unterbrechungen), Wiederaufnahme und das Anlegen fälliger Stufen. Die Verstöße hängen an den Feldern der jeweiligen
 * Anfrage ({@link VertragRegelpfade}), gespeichert wird nichts. Die Regeln selbst testet {@code VertragsregelnTests}.
 */
@FachmodulTest
class VertragsregelnSpeichernTests {

	private static final Betrag FRANKEN = new Betrag(new BigDecimal("5.00"), Currency.getInstance("CHF"));

	@Autowired
	private VertragService service;

	@Autowired
	private JdbcClient jdbcClient;

	@Autowired
	private Clock clock;

	private final UUID haushalt = UUID.randomUUID();

	private LocalDate heute;

	/** Ein Monatserster vor zwei Jahren. */
	private LocalDate beginn;

	@BeforeEach
	void tage() {
		heute = LocalDate.now(clock);
		beginn = heute.minusYears(2).withDayOfMonth(1);
	}

	private <T> T imHaushalt(Supplier<T> aufruf) {
		return HaushaltKontext.fuer(haushalt, aufruf::get);
	}

	/** Monatlich, laufend, ohne Laufzeitende. */
	private VertragAnfrage abo(List<VertragPreisAnfrage> preise, List<VertragEinmalkostenAnfrage> einmalkosten,
			VertragPreissteigerungAnfrage steigerung, LocalDate laufzeitende, LocalDate gekuendigtZum) {
		return new VertragAnfrage("Streamingdienst", null, VertragServiceTests.VERSICHERUNG, null, preise,
				Zahlweise.MONATLICH, null, null, einmalkosten, steigerung, null, true, true, beginn, laufzeitende,
				Verlaengerung.ZAHLUNGSINTERVALL, 0, gekuendigtZum, null);
	}

	private VertragAnfrage abo() {
		return abo(VertragServiceTests.preis(beginn, "10.00"), List.of(), null, null, null);
	}

	private static VertragAenderung aenderung(long version, VertragAnfrage a, List<UUID> unterbrechungIds) {
		return new VertragAenderung(version, a.anbieter(), a.bezeichnung(), a.kategorieId(),
				a.vertragsnummer(), a.preise(), a.zahlweise(), a.zahlungsweg(), a.anteilProzent(), a.einmalkosten(),
				a.preissteigerung(), a.preisgarantieBis(), a.erinnerungSonderkuendigung(), a.kuendbar(), a.beginn(),
				a.laufzeitende(), a.verlaengerung(), a.kuendigungsfristMonate(), a.gekuendigtZum(), a.notiz(),
				unterbrechungIds);
	}

	private static List<Verstoss> verstoesse(Runnable aufruf) {
		var fehler = new UngueltigeEingabeException[1];
		assertThatThrownBy(aufruf::run).isInstanceOfSatisfying(UngueltigeEingabeException.class, e -> fehler[0] = e);
		return fehler[0].getVerstoesse();
	}

	/**
	 * Alle Verstöße auf einmal, an der Position in der Anfrage, obwohl der Vertrag die Preise sortiert prüft; bei einer
	 * Wiederholung ist die spätere in der Anfrage der Fehler.
	 */
	@Test
	void anlegen() {
		var preise = List.of(new VertragPreisAnfrage(beginn.plusMonths(6), euro("12.00"), null),
				new VertragPreisAnfrage(beginn.minusMonths(1), euro("9.00"), null),
				new VertragPreisAnfrage(beginn.plusMonths(6), euro("13.00"), null));

		assertThat(verstoesse(() -> imHaushalt(() -> service.anlegen(abo(preise, List.of(), null,
				beginn.minusDays(1), null))))).containsExactly(
						new Verstoss("laufzeitende", "LaufzeitendeNachBeginn", Map.of("beginn", beginn)),
						new Verstoss("preise[1].gueltigAb", "PreisNichtVorBeginn", Map.of("beginn", beginn)),
						new Verstoss("preise[2].gueltigAb", "GueltigAbEindeutig"));
		assertThat(imHaushalt(service::auflisten)).isEmpty();
	}

	/** Die Einmalkosten sortiert der Vertrag nach Fälligkeit; der Verstoß hängt trotzdem an der Zeile der Anfrage. */
	@Test
	void aendern() {
		var vertrag = imHaushalt(() -> service.anlegen(abo()));
		var einmalkosten = List.of(new VertragEinmalkostenAnfrage("Kabel", FRANKEN, beginn.plusMonths(2)),
				new VertragEinmalkostenAnfrage("Router", euro("50.00"), beginn.plusMonths(1)));

		assertThat(verstoesse(() -> imHaushalt(() -> service.aendern(vertrag.id(), aenderung(vertrag.version(),
				abo(VertragServiceTests.preis(beginn, "10.00"), einmalkosten, null, null, null), List.of())))))
				.containsExactly(new Verstoss("einmalkosten[0].betrag.waehrung", "GleicheWaehrung",
						Map.of("waehrung", "EUR")));
		assertThat(imHaushalt(() -> service.abrufen(vertrag.id()))).isEqualTo(vertrag);
	}

	/** Die Angaben müssen zu den Unterbrechungen passen, die die Änderung behält. */
	@Test
	void aendernMitUnterbrechungen() {
		LocalDate ende = heute.withDayOfMonth(1).minusMonths(3).minusDays(1);
		LocalDate wieder = ende.plusDays(1).plusMonths(2);
		var beendet = imHaushalt(() -> service.anlegen(abo(VertragServiceTests.preis(beginn, "10.00"), List.of(), null,
				null, ende)));
		var wiederaufgenommen = imHaushalt(() -> service.wiederaufnehmen(beendet.id(), new VertragWiederaufnahme(
				beendet.version(), wieder, null, Verlaengerung.ZAHLUNGSINTERVALL, 0, null)));
		var ids = List.of(wiederaufgenommen.unterbrechungen().getFirst().id());

		assertThat(verstoesse(() -> imHaushalt(() -> service.aendern(wiederaufgenommen.id(),
				aenderung(wiederaufgenommen.version(), abo(VertragServiceTests.preis(beginn, "10.00"), List.of(), null,
						wieder.minusDays(1), wieder.minusDays(1)), ids))))).containsExactly(
								new Verstoss("gekuendigtZum", "KuendigungNachUnterbrechung", Map.of("wiederAb", wieder)),
								new Verstoss("laufzeitende", "LaufzeitendeNachAktuellemBeginn", Map.of("wiederAb", wieder)));
	}

	/**
	 * Die Anfrage hat keine Preisliste: Ein Verstoß am neuen Preis hängt an {@code betrag}, einer in gespeicherten
	 * Angaben (Altdaten) an keinem Feld.
	 */
	@Test
	void wiederaufnahme() {
		LocalDate ende = heute.withDayOfMonth(1).minusMonths(3).minusDays(1);
		var beendet = imHaushalt(() -> service.anlegen(abo(VertragServiceTests.preis(beginn, "10.00"), List.of(), null,
				null, ende)));

		assertThat(verstoesse(() -> imHaushalt(() -> service.wiederaufnehmen(beendet.id(), new VertragWiederaufnahme(
				beendet.version(), ende.plusDays(1), null, Verlaengerung.ZAHLUNGSINTERVALL, 0, FRANKEN)))))
				.containsExactly(new Verstoss("betrag.waehrung", "GleicheWaehrung", Map.of("waehrung", "EUR")));

		jdbcClient.sql("UPDATE vertrag_preis SET gueltig_ab = :tag WHERE vertrag_id = :id")
				.param("tag", beginn.minusMonths(1)).param("id", beendet.id()).update();
		assertThat(verstoesse(() -> imHaushalt(() -> service.wiederaufnehmen(beendet.id(), new VertragWiederaufnahme(
				beendet.version(), ende.plusDays(1), null, Verlaengerung.ZAHLUNGSINTERVALL, 0, null)))))
				.containsExactly(new Verstoss(null, "PreisNichtVorBeginn", Map.of("beginn", beginn)));
		assertThat(imHaushalt(() -> service.abrufen(beendet.id())).gekuendigtZum()).isEqualTo(ende);
	}

	/**
	 * Ein Speichern, das nur eine fällige Stufe anlegt, prüft die Regeln wie jedes andere: Altdaten, die eine Regel
	 * verletzen, fallen auf, und die Stufe wird nicht gespeichert. Mit korrigierten Angaben entsteht sie.
	 */
	@Test
	void automatischePreise() {
		var steigerung = new VertragPreissteigerungAnfrage(Steigerungsart.BETRAG, null, euro("1.00"),
				Erhoehungsrhythmus.JAEHRLICH, heute.plusMonths(1));
		var vertrag = imHaushalt(() -> service.anlegen(abo(VertragServiceTests.preis(beginn, "10.00"), List.of(),
				steigerung, null, null)));
		assertThat(vertrag.preise()).hasSize(1);
		// Altdaten: Der erste Preis gilt erst nach dem Beginn (eine Regel über zwei Tabellen, die die Datenbank nicht
		// absichert); die Erhöhung ist inzwischen fällig.
		LocalDate termin = heute.minusMonths(1);
		LocalDate spaeter = beginn.plusMonths(1);
		jdbcClient.sql("UPDATE vertrag_preis SET gueltig_ab = :tag WHERE vertrag_id = :id")
				.param("tag", spaeter).param("id", vertrag.id()).update();
		jdbcClient.sql("""
						UPDATE vertrag SET preissteigerung_naechste_am = :termin, preissteigerung_betrachtet_bis = NULL
						WHERE id = :id""")
				.param("termin", termin).param("id", vertrag.id()).update();
		var faellig = new VertragPreissteigerungAnfrage(Steigerungsart.BETRAG, null, euro("1.00"),
				Erhoehungsrhythmus.JAEHRLICH, termin);

		// Unverändert zurückgeschickt, wie die SPA es tut.
		assertThat(verstoesse(() -> imHaushalt(() -> service.aendern(vertrag.id(), aenderung(vertrag.version(),
				abo(VertragServiceTests.preis(spaeter, "10.00"), List.of(), faellig, null, null),
				List.of()))))).containsExactly(
						new Verstoss("preise[0].gueltigAb", "ErsterPreisAbBeginn", Map.of("beginn", beginn)));
		var unveraendert = imHaushalt(() -> service.abrufen(vertrag.id()));
		assertThat(unveraendert.version()).isEqualTo(vertrag.version());
		assertThat(unveraendert.preise()).hasSize(1);

		var korrigiert = imHaushalt(() -> service.aendern(vertrag.id(), aenderung(vertrag.version(),
				abo(VertragServiceTests.preis(beginn, "10.00"), List.of(), faellig, null, null), List.of())));
		assertThat(korrigiert.preise()).extracting(VertragPreisAntwort::gueltigAb, VertragPreisAntwort::automatisch)
				.containsExactly(tuple(beginn, false),
						tuple(termin, true));
	}

}
