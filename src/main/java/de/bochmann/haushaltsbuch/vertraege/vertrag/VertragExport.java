package de.bochmann.haushaltsbuch.vertraege.vertrag;

import de.bochmann.haushaltsbuch.shared.export.Beschreibung;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.export.Exportquelle;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Die Verträge mit Preisen, Einmalkosten und Unterbrechungen für den Datenexport: nur gespeicherte Angaben, keine
 * berechneten Werte.
 */
@Component
class VertragExport implements Exportquelle {

	private final VertragRepository vertragRepository;

	VertragExport(VertragRepository vertragRepository) {
		this.vertragRepository = vertragRepository;
	}

	/** {@code findAll} filtert Hibernate auf den Haushalt. */
	@Override
	public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
		List<Vertrag> vertraege = vertragRepository.findAll().stream()
				.sorted(Comparator.comparing(Vertrag::getAngelegtAm).thenComparing(Vertrag::getId))
				.toList();
		return List.of(vertraege(vertraege), preise(vertraege), einmalkosten(vertraege), unterbrechungen(vertraege));
	}

	private static Exportdatei vertraege(List<Vertrag> vertraege) {
		return new Exportdatei("vertraege", new Beschreibung(
				"deine Verträge; kategorie_id verweist auf kategorien.csv",
				"your contracts; kategorie_id refers to kategorien.csv"),
				List.of("id", "anbieter", "bezeichnung", "kategorie_id", "vertragsnummer", "waehrung", "zahlweise",
						"zahlungsweg", "anteil_prozent", "kuendbar", "beginn", "laufzeitende", "verlaengerung",
						"kuendigungsfrist_monate", "gekuendigt_zum", "preissteigerung_art", "preissteigerung_prozent",
						"preissteigerung_betrag", "preissteigerung_rhythmus", "preissteigerung_naechste_am",
						"preisgarantie_bis", "erinnerung_sonderkuendigung", "notiz", "angelegt_am", "geaendert_am"),
				zeilen(vertraege, vertrag -> Stream.of(vertragszeile(vertrag))));
	}

	private static List<Object> vertragszeile(Vertrag vertrag) {
		VertragPreissteigerung steigerung = vertrag.getPreissteigerung() != null ? vertrag.getPreissteigerung()
				: new VertragPreissteigerung(null, null, null, null, null);
		return Arrays.asList(vertrag.getId(), vertrag.getAnbieter(), vertrag.getBezeichnung(),
				vertrag.getKategorie().getId(), vertrag.getVertragsnummer(), vertrag.getWaehrung(),
				vertrag.getZahlweise(), vertrag.getZahlungsweg(), vertrag.getAnteilProzent(), vertrag.isKuendbar(),
				vertrag.getBeginn(), vertrag.getLaufzeitende(), vertrag.getVerlaengerung(),
				vertrag.getKuendigungsfristMonate(), vertrag.getGekuendigtZum(), steigerung.art(),
				steigerung.prozent(), betrag(vertrag, steigerung.betrag()), steigerung.rhythmus(), steigerung.naechsteAm(),
				vertrag.getPreisgarantieBis(), vertrag.isErinnerungSonderkuendigung(), vertrag.getNotiz(),
				vertrag.getAngelegtAm(), vertrag.getGeaendertAm());
	}

	private static Exportdatei preise(List<Vertrag> vertraege) {
		return new Exportdatei("vertrag_preise", new Beschreibung(
				"Preise der Verträge; automatisch heißt: aus der Preissteigerung entstanden",
				"prices of the contracts; automatisch means: created by the price increase rule"),
				List.of("vertrag_id", "gueltig_ab", "betrag", "waehrung", "automatisch"),
				zeilen(vertraege, vertrag -> vertrag.getPreise().stream()
						.map(preis -> Arrays.<Object>asList(vertrag.getId(), preis.gueltigAb(),
								betrag(vertrag, preis.betrag()),
								vertrag.getWaehrung(), preis.automatisch()))));
	}

	private static Exportdatei einmalkosten(List<Vertrag> vertraege) {
		return new Exportdatei("vertrag_einmalkosten", new Beschreibung(
				"einmalige Kosten der Verträge",
				"one-time costs of the contracts"),
				List.of("vertrag_id", "bezeichnung", "faellig_am", "betrag", "waehrung"),
				zeilen(vertraege, vertrag -> vertrag.getEinmalkosten().stream()
						.map(kosten -> Arrays.<Object>asList(vertrag.getId(), kosten.bezeichnung(),
								kosten.faelligAm(), betrag(vertrag, kosten.betrag()), vertrag.getWaehrung()))));
	}

	private static Exportdatei unterbrechungen(List<Vertrag> vertraege) {
		return new Exportdatei("vertrag_unterbrechungen", new Beschreibung(
				"Zeiten, in denen ein Vertrag unterbrochen war",
				"periods in which a contract was interrupted"),
				List.of("vertrag_id", "von", "bis", "art"),
				zeilen(vertraege, vertrag -> vertrag.getUnterbrechungen().stream()
						.map(unterbrechung -> Arrays.<Object>asList(vertrag.getId(), unterbrechung.von(),
								unterbrechung.bis(), unterbrechung.art()))));
	}

	/** Wie in der API genau mit den Stellen der Währung. */
	private static @Nullable BigDecimal betrag(Vertrag vertrag, @Nullable BigDecimal betrag) {
		return Geld.fuerAusgabe(betrag, vertrag.getWaehrung().nachkommastellen());
	}

	private static List<List<Object>> zeilen(List<Vertrag> vertraege,
			Function<Vertrag, Stream<List<Object>>> zeilenJeVertrag) {
		return vertraege.stream().flatMap(zeilenJeVertrag).toList();
	}

}
