package de.bochmann.haushaltsbuch.nutzer.konto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/**
 * Nutzer der Anwendung. Die ID wird nicht generiert, sondern von Keycloak übernommen. Gebuchte
 * Komponenten gehören nicht dem Nutzer, sondern seinem Haushalt (Modul {@code haushalt}).
 * <p>
 * Implementiert {@link Persistable}, damit {@code save} einen neuen Nutzer per {@code persist}
 * anlegt statt per {@code merge}: Eine bereits vergebene ID führt so zu einem Fehler, statt
 * einen bestehenden Nutzer still zu überschreiben.
 * <p>
 * {@code public}, damit {@code nutzer.registrierung} Nutzer anlegen kann; für andere Module bleibt der Typ intern
 * (Unterpaket, nicht Teil der Modul-API).
 */
@Entity
@Table(name = "nutzer")
public class Nutzer implements Persistable<UUID> {

	@Id
	private UUID id;

	@Column(name = "angelegt_am", nullable = false)
	private Instant angelegtAm;

	@Transient
	private boolean neu = true;

	protected Nutzer() {
	}

	public Nutzer(UUID id, Instant angelegtAm) {
		this.id = id;
		this.angelegtAm = angelegtAm;
	}

	@Override
	public UUID getId() {
		return id;
	}

	public Instant getAngelegtAm() {
		return angelegtAm;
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
