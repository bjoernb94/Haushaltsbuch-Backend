package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * Der Inhalt einer {@link KontoimportDatei}, in einer eigenen Tabelle, damit Liste und Fortschritt ihn nicht laden.
 * Gelesen wird er nur vom Job; nach der Übernahme oder dem Verwerfen ist er weg.
 */
@Entity
@Table(name = "kontoimport_dateiinhalt")
public class Dateiinhalt extends FachEntity {

	@Column(name = "kontoimport_datei_id", nullable = false, updatable = false)
	private UUID dateiId;

	@Column(name = "inhalt", nullable = false, updatable = false)
	private byte[] inhalt;

	protected Dateiinhalt() {
	}

	public Dateiinhalt(UUID dateiId, byte[] inhalt) {
		this.dateiId = dateiId;
		this.inhalt = inhalt;
	}

	byte[] getInhalt() {
		return inhalt;
	}

}
