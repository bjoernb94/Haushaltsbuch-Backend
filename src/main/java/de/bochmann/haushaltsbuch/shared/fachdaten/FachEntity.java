package de.bochmann.haushaltsbuch.shared.fachdaten;

import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Version;
import org.hibernate.annotations.TenantId;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Basisklasse für Fach-Entities (Verträge, Buchungen …): ID, Haushalt, Version und Audit-Spalten.
 * <p>
 * Spalten, die jede Tabelle einer Fach-Entity dafür braucht:
 * <pre>
 * id           UUID PRIMARY KEY,
 * haushalt_id  UUID        NOT NULL,  -- mit Index
 * version      BIGINT      NOT NULL,
 * angelegt_am  TIMESTAMPTZ NOT NULL,
 * angelegt_von UUID,
 * geaendert_am TIMESTAMPTZ NOT NULL,
 * geaendert_von UUID
 * </pre>
 * Die Audit-Spalten füllt Spring Data ({@link FachdatenConfig}); {@code *_von} ist die Keycloak-ID
 * des angemeldeten Nutzers und leer, wenn ohne Anmeldung gespeichert wird (z.&nbsp;B. Hintergrundjob).
 * Sie werden gespeichert, aber noch nicht ausgeliefert (Issue #42).
 * <p>
 * <b>Haushalt:</b> {@code haushalt_id} ist die Hibernate-{@link TenantId}. Hibernate filtert jede
 * Abfrage (JPQL, Criteria, {@code findById}) auf den Haushalt aus dem {@link HaushaltKontext} und
 * setzt die Spalte beim Anlegen selbst. Native SQL-Abfragen filtert Hibernate nicht; dort
 * {@code haushalt_id} selbst einschränken.
 * <p>
 * {@link #version} schützt vor dem stillen Überschreiben gleichzeitiger Änderungen (optimistic
 * locking): Das DTO liefert die Version aus, {@code PUT} schickt sie zurück, und der Service prüft
 * sie mit {@link #pruefeVersion(long)}, bevor er Felder ändert.
 * <p>
 * <b>Aggregatregeln</b> (ADR 0024): Vor jedem Schreiben prüft {@link #regelnPruefen()} die Regeln aus
 * {@link #regelverstoesse()}, gleich welcher Code speichert.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class FachEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@TenantId
	@Column(name = "haushalt_id", nullable = false, updatable = false)
	private UUID haushaltId;

	@Version
	@Column(name = "version", nullable = false)
	private long version;

	@CreatedDate
	@Column(name = "angelegt_am", nullable = false, updatable = false)
	private Instant angelegtAm;

	@CreatedBy
	@Column(name = "angelegt_von", updatable = false)
	private UUID angelegtVon;

	@LastModifiedDate
	@Column(name = "geaendert_am", nullable = false)
	private Instant geaendertAm;

	@LastModifiedBy
	@Column(name = "geaendert_von")
	private UUID geaendertVon;

	public UUID getId() {
		return id;
	}

	public UUID getHaushaltId() {
		return haushaltId;
	}

	public long getVersion() {
		return version;
	}

	public Instant getAngelegtAm() {
		return angelegtAm;
	}

	public UUID getAngelegtVon() {
		return angelegtVon;
	}

	public Instant getGeaendertAm() {
		return geaendertAm;
	}

	public UUID getGeaendertVon() {
		return geaendertVon;
	}

	/** Ohne Haushalt (z.&nbsp;B. Job ohne {@link HaushaltKontext#fuer}) darf nichts gespeichert werden. */
	@PostPersist
	void pruefeHaushalt() {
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
	 * {@code @ElementCollection} geändert hat (dann erhöht Hibernate die {@link #version}). Ein ungültiges Aggregat
	 * wird nicht gespeichert, die Transaktion rollt zurück.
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
					getClass().getSimpleName(), id,
					verstoesse.stream().map(verstoss -> verstoss.feld() + " " + verstoss.code()).toList()));
		}
	}

	/**
	 * Prüft die vom Client mitgeschickte Version. Hibernate vergleicht beim Speichern nur mit der
	 * gerade geladenen Version, nicht mit der, die der Client gesehen hat; daher diese Prüfung.
	 *
	 * @throws KonfliktException wenn ein anderer den Datensatz inzwischen geändert hat (409)
	 */
	public void pruefeVersion(long erwartet) {
		if (version != erwartet) {
			throw new KonfliktException("%s %s was modified in the meantime (version %d, expected %d)."
					.formatted(getClass().getSimpleName(), id, version, erwartet));
		}
	}

}
