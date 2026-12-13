package de.bochmann.haushaltsbuch.shared.fachdaten;

import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import org.hibernate.annotations.TenantId;

import java.util.List;
import java.util.UUID;

/**
 * Basisklasse für Fach-Entities (Verträge, Buchungen …): ID, Version und Audit-Spalten aus
 * {@link VersionierteEntity}, dazu der Haushalt und die Aggregatregeln.
 * <p>
 * Die Tabelle braucht die Spalten von {@link VersionierteEntity} und zusätzlich
 * <pre>
 * haushalt_id   UUID        NOT NULL,  -- mit Index
 * </pre>
 * <p>
 * <b>Haushalt:</b> {@code haushalt_id} ist die Hibernate-{@link TenantId}. Hibernate filtert jede
 * Abfrage (JPQL, Criteria, {@code findById}) auf den Haushalt aus dem {@link HaushaltKontext} und
 * setzt die Spalte beim Anlegen selbst. Native SQL-Abfragen filtert Hibernate nicht; dort
 * {@code haushalt_id} selbst einschränken.
 * <p>
 * <b>Aggregatregeln</b> (ADR 0024): Vor jedem Schreiben prüft {@link #regelnPruefen()} die Regeln aus
 * {@link #regelverstoesse()}, gleich welcher Code speichert.
 */
@MappedSuperclass
public abstract class FachEntity extends VersionierteEntity {

	@TenantId
	@Column(name = "haushalt_id", nullable = false, updatable = false)
	private UUID haushaltId;

	public UUID getHaushaltId() {
		return haushaltId;
	}

	/** Ohne Haushalt (z.&nbsp;B. Job ohne {@link HaushaltKontext#fuer}) darf nichts gespeichert werden. */
	@PostPersist
	void haushaltPruefen() {
		if (haushaltId == null || HaushaltKontext.KEIN_HAUSHALT.equals(haushaltId)) {
			throw new IllegalStateException("%s cannot be saved without a household (HaushaltKontext)."
					.formatted(getClass().getSimpleName()));
		}
	}

	/**
	 * Die Regeln über mehrere Felder des Aggregats, auch über seine Listen (ADR 0024); ohne Regeln keine Verstöße.
	 * Unterklassen rufen hier ihre Spring-freie Regelklasse auf (z.&nbsp;B. {@code Vertragsregeln}).
	 * <p>
	 * Regeln hängen nur von den Daten ab, nie von „heute“, und brauchen keine Datenbank (das prüft der Service). Sie
	 * melden alle Verstöße auf einmal, mit Pfaden im Aggregat ({@link Verstoss#pfad}); weicht die Anfrage davon ab
	 * (andere Reihenfolge, Einträge, die nicht aus der Anfrage stammen), übersetzt der Service sie.
	 */
	protected List<Verstoss> regelverstoesse() {
		return List.of();
	}

	/**
	 * Vor jedem Schreiben: beim Anlegen schon bei {@code save}, beim Ändern erst beim Flush, auch wenn sich nur eine
	 * {@code @ElementCollection} geändert hat (dann erhöht Hibernate die Version). Ein ungültiges Aggregat wird nicht
	 * gespeichert, die Transaktion rollt zurück.
	 * <p>
	 * Unterklassen rufen sie auch selbst auf, bevor sie aus ihren Angaben etwas ableiten (z.&nbsp;B. fällige Stufen
	 * beim Vertrag), damit die Berechnung nie mit ungültigen Angaben rechnet.
	 *
	 * @throws UngueltigeEingabeException mit allen Verstößen (400 {@code VALIDIERUNG})
	 */
	@PrePersist
	@PreUpdate
	protected final void regelnPruefen() {
		var verstoesse = regelverstoesse();
		if (!verstoesse.isEmpty()) {
			// Nur Pfade und Codes, keine Werte: Die Meldung landet womöglich im Log.
			throw new UngueltigeEingabeException(verstoesse, "%s %s violates its rules: %s".formatted(
					getClass().getSimpleName(), getId(),
					verstoesse.stream().map(verstoss -> verstoss.feld() + " " + verstoss.code()).toList()));
		}
	}

}
