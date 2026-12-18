package de.bochmann.haushaltsbuch.nutzer.konto;

import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/**
 * Nutzer der Anwendung. Die ID wird nicht generiert, sondern von Keycloak übernommen. Gebuchte
 * Komponenten gehören nicht dem Nutzer, sondern seinem Haushalt (Modul {@code haushalt}). Sprache und Format gehören
 * dagegen der Person und stehen nur hier, nicht in Keycloak (ADR 0036).
 * <p>
 * Implementiert {@link Persistable}, damit {@code save} einen neuen Nutzer per {@code persist}
 * anlegt statt per {@code merge}: Eine bereits vergebene ID führt so zu einem Fehler, statt
 * einen bestehenden Nutzer still zu überschreiben. Deshalb auch keine {@code VersionierteEntity} (die generiert die
 * ID); die {@link #version} schützt wie dort vor dem stillen Überschreiben gleichzeitiger Änderungen.
 * <p>
 * {@code public}, damit {@code nutzer.registrierung} Nutzer anlegen kann; für andere Module bleibt der Typ intern
 * (Unterpaket, nicht Teil der Modul-API).
 */
@Entity
@Table(name = "nutzer")
public class Nutzer implements Persistable<UUID> {

	@Id
	private UUID id;

	@Version
	@Column(name = "version", nullable = false)
	private long version;

	@Column(name = "angelegt_am", nullable = false)
	private Instant angelegtAm;

	@Enumerated(EnumType.STRING)
	@Column(name = "sprache", nullable = false, length = 40)
	private Sprache sprache;

	@Enumerated(EnumType.STRING)
	@Column(name = "format", nullable = false, length = 40)
	private Format format;

	@Transient
	private boolean neu = true;

	protected Nutzer() {
	}

	public Nutzer(UUID id, Instant angelegtAm, Sprache sprache, Format format) {
		this.id = id;
		this.angelegtAm = angelegtAm;
		this.sprache = sprache;
		this.format = format;
	}

	@Override
	public UUID getId() {
		return id;
	}

	public long getVersion() {
		return version;
	}

	public Instant getAngelegtAm() {
		return angelegtAm;
	}

	public Sprache getSprache() {
		return sprache;
	}

	public Format getFormat() {
		return format;
	}

	/** Dieselbe Sprache ändert nichts, auch nicht die Version. */
	void spracheSetzen(Sprache neu) {
		this.sprache = neu;
	}

	/** Dasselbe Format ändert nichts, auch nicht die Version. */
	void formatSetzen(Format neu) {
		this.format = neu;
	}

	/**
	 * Prüft die vom Client mitgeschickte Version, wie {@code VersionierteEntity.versionPruefen}.
	 *
	 * @throws KonfliktException wenn der Nutzer inzwischen geändert wurde, z.&nbsp;B. auf einem anderen Gerät (409)
	 */
	void versionPruefen(long erwartet) {
		if (version != erwartet) {
			throw new KonfliktException("Nutzer %s was modified in the meantime (version %d, expected %d)."
					.formatted(id, version, erwartet));
		}
	}

	@Override
	public boolean isNew() {
		return neu;
	}

	@PostLoad
	@PostPersist
	void alsGespeichertMarkieren() {
		neu = false;
	}

}
