package de.bochmann.haushaltsbuch.shared.fachdaten;

import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Aggregat nur für {@link AggregatregelnTests}: Zeitraum mit Einträgen, die darin liegen müssen. Tabellen aus der
 * Test-Migration {@code V1002__test_regel_entity.sql}.
 */
@Entity
@Table(name = "test_regel_entity")
class RegelTestdaten extends FachEntity {

	@Column(name = "text", nullable = false)
	String text;

	@Column(name = "von", nullable = false)
	LocalDate von;

	@Column(name = "bis", nullable = false)
	LocalDate bis;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "test_regel_entity_eintrag", joinColumns = @JoinColumn(name = "regel_entity_id"))
	List<Eintrag> eintraege = new ArrayList<>();

	protected RegelTestdaten() {
	}

	RegelTestdaten(String text, LocalDate von, LocalDate bis, LocalDate... eintraege) {
		this.text = text;
		this.von = von;
		this.bis = bis;
		for (LocalDate datum : eintraege) {
			this.eintraege.add(new Eintrag(datum));
		}
	}

	/** Steht sonst in einer Spring-freien Regelklasse des Moduls. */
	@Override
	protected List<Verstoss> regelverstoesse() {
		var verstoesse = new ArrayList<Verstoss>();
		if (bis.isBefore(von)) {
			verstoesse.add(new Verstoss("bis", "NichtVorVon", Map.of("von", von)));
		}
		for (int i = 0; i < eintraege.size(); i++) {
			LocalDate datum = eintraege.get(i).datum();
			if (datum.isBefore(von) || datum.isAfter(bis)) {
				verstoesse.add(new Verstoss(Verstoss.pfad("eintraege", i, "datum"), "ImZeitraum"));
			}
		}
		return verstoesse;
	}

	@Embeddable
	record Eintrag(@Column(name = "datum", nullable = false) LocalDate datum) {
	}

}
