package de.bochmann.haushaltsbuch.finanzen.buchung.sammelzuordnung;

import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Ein gemeinsames Zuordnen mehrerer Buchungen eines Kontos (AN-16) mit dem Stand davor, damit es sich rückgängig machen
 * lässt (ADR 0059). Es gibt höchstens eine je Konto, die letzte; die nächste ersetzt sie, das Rückgängigmachen
 * verbraucht sie. Gelöscht wird sie mit dem Konto, eine gelöschte Buchung fällt heraus, beides per Kaskade in der
 * Datenbank.
 */
@Entity
@Table(name = "buchung_sammelzuordnung")
class Sammelzuordnung extends FachEntity {

	@Column(name = "bankkonto_id", nullable = false, updatable = false)
	private UUID bankkontoId;

	/** Was die Zuordnung gesetzt hat; {@code null}, wenn sie die Buchungen offen gemacht hat. */
	@Column(name = "kategorie_id", updatable = false)
	private UUID kategorieId;

	@ElementCollection
	@CollectionTable(name = "buchung_sammelzuordnung_vorher",
			joinColumns = @JoinColumn(name = "buchung_sammelzuordnung_id"))
	private Set<Vorherstand> vorher = new HashSet<>();

	protected Sammelzuordnung() {
		// für JPA
	}

	Sammelzuordnung(UUID bankkontoId, @Nullable UUID kategorieId, Collection<Vorherstand> vorher) {
		this.bankkontoId = Objects.requireNonNull(bankkontoId, "bankkontoId");
		this.kategorieId = kategorieId;
		this.vorher = new HashSet<>(vorher);
	}

	UUID getBankkontoId() {
		return bankkontoId;
	}

	@Nullable UUID getKategorieId() {
		return kategorieId;
	}

	Set<Vorherstand> getVorher() {
		return Set.copyOf(vorher);
	}

}
