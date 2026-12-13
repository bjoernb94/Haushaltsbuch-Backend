package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.fachdaten.VersionierteEntity;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Haushalt, dem die Fachdaten gehören. Mitglieder werden nur über ihre Keycloak-ID
 * (Claim {@code sub}) referenziert, ohne Fremdschlüssel auf das Modul {@code nutzer}.
 * <p>
 * Version und Audit-Spalten aus {@link VersionierteEntity}, aber keine {@code FachEntity}: Der Haushalt ist
 * selbst der Tenant. Die Version gilt für den ganzen Haushalt; Hibernate erhöht sie auch, wenn sich
 * nur Mitglieder oder Komponenten ändern.
 */
@Entity
@Table(name = "haushalt")
class Haushalt extends VersionierteEntity {

	/** Reserviert für mehrere Mitglieder (#15); bisher nie gesetzt und nicht ausgeliefert. */
	@Column(name = "name", length = 100)
	private String name;

	/**
	 * Vorbelegung neuer Fachobjekte und Zielwährung der Summen über sie (ADR 0030); ändert keine bestehenden Daten.
	 * Gewählt beim Einrichten des Haushalts (Schritt 2 der Registrierung), änderbar in den Einstellungen.
	 */
	@Enumerated(EnumType.STRING)
	@Column(name = "waehrung", nullable = false, length = 40)
	private Waehrung waehrung;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "haushalt_mitglied", joinColumns = @JoinColumn(name = "haushalt_id"))
	@Column(name = "nutzer_id", nullable = false)
	private Set<UUID> mitglieder = new HashSet<>();

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "haushalt_komponente", joinColumns = @JoinColumn(name = "haushalt_id"))
	@Column(name = "komponente", nullable = false)
	@Enumerated(EnumType.STRING)
	private Set<Komponente> komponenten = EnumSet.noneOf(Komponente.class);

	protected Haushalt() {
	}

	/** Neuer Haushalt mit dem gründenden Nutzer als einzigem Mitglied. */
	Haushalt(UUID gruenderId, Waehrung waehrung, Set<Komponente> komponenten) {
		this.mitglieder.add(gruenderId);
		this.komponenten = EnumSet.copyOf(komponenten);
		this.waehrung = waehrung;
	}

	String getName() {
		return name;
	}

	Waehrung getWaehrung() {
		return waehrung;
	}

	Set<UUID> getMitglieder() {
		return Set.copyOf(mitglieder);
	}

	Set<Komponente> getKomponenten() {
		return Set.copyOf(komponenten);
	}

	/**
	 * Ersetzt die gebuchten Komponenten. Dieselbe Auswahl lässt den Haushalt unverändert, damit die
	 * Version nicht ohne Änderung steigt (Hibernate hielte die geleerte und neu gefüllte Collection
	 * für geändert).
	 */
	void komponentenSetzen(Set<Komponente> neu) {
		if (neu.isEmpty()) {
			throw new IllegalArgumentException("A household needs at least one component.");
		}
		if (!komponenten.equals(neu)) {
			komponenten.clear();
			komponenten.addAll(neu);
		}
	}

	/**
	 * Setzt die Währung des Haushalts. Bestehende Fachobjekte behalten ihre Währung (ADR 0030); Summen folgen der neuen,
	 * weil sie beim Lesen berechnet werden. Dieselbe Währung ändert nichts, auch nicht die Version.
	 */
	void waehrungSetzen(Waehrung neu) {
		this.waehrung = neu;
	}

	/**
	 * Entfernt das Mitglied, z.&nbsp;B. weil es sein Konto löscht.
	 *
	 * @return ob danach noch Mitglieder übrig sind
	 */
	boolean mitgliedEntfernen(UUID nutzerId) {
		mitglieder.remove(nutzerId);
		return !mitglieder.isEmpty();
	}

}
