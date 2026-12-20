package de.bochmann.haushaltsbuch.nutzer.export;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Auftrag für den Datenexport eines Nutzers (ADR 0041), höchstens einer je Nutzer. Er übersteht Neustarts; die
 * E-Mail-Adresse steht bewusst nicht hier. Mit dem Nutzer löscht ihn die Datenbank (Kaskade).
 * <p>
 * Ohne {@code @Version}: Geändert wird nur mit gesperrter Zeile ({@link DatenexportService}).
 */
@Entity
@Table(name = "nutzer_datenexport")
class Datenexport {

	/** Pause nach dem ersten, zweiten … Versuch. */
	static final List<Duration> PAUSEN = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5));

	static final int VERSUCHE = PAUSEN.size() + 1;

	/** So lange nach dem Versand gibt es keinen neuen Export. */
	static final Duration SPERRE = Duration.ofHours(24);

	@Id
	@Column(name = "nutzer_id")
	private UUID nutzerId;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 40)
	private Exportstatus status;

	@Column(name = "angefordert_am", nullable = false)
	private Instant angefordertAm;

	/** Begonnene Versuche, auch abgestürzte. */
	@Column(name = "versuche", nullable = false)
	private int versuche;

	@Column(name = "naechster_versuch_am", nullable = false)
	private Instant naechsterVersuchAm;

	@Column(name = "versendet_am")
	private Instant versendetAm;

	protected Datenexport() {
	}

	Datenexport(UUID nutzerId, Instant jetzt) {
		this.nutzerId = nutzerId;
		beauftragen(jetzt);
	}

	/**
	 * Ein offener Export bleibt, wie er ist; sonst beginnt ein neuer.
	 *
	 * @throws ExportZuFruehException wenn der letzte vor weniger als {@link #SPERRE} verschickt wurde
	 */
	void anfordern(Instant jetzt) {
		if (status == Exportstatus.OFFEN) {
			return;
		}
		Instant erneutMoeglichAb = erneutMoeglichAb();
		if (erneutMoeglichAb != null && jetzt.isBefore(erneutMoeglichAb)) {
			throw new ExportZuFruehException();
		}
		beauftragen(jetzt);
	}

	/** Ende der {@link #SPERRE}, auch wenn es schon vorbei ist; {@code null}, wenn der letzte Export nicht verschickt ist. */
	@Nullable Instant erneutMoeglichAb() {
		return status == Exportstatus.VERSENDET && versendetAm != null ? versendetAm.plus(SPERRE) : null;
	}

	private void beauftragen(Instant jetzt) {
		this.status = Exportstatus.OFFEN;
		this.angefordertAm = jetzt;
		this.versuche = 0;
		this.naechsterVersuchAm = jetzt;
		this.versendetAm = null;
	}

	/**
	 * Zählt den Versuch schon vor der Arbeit: Stürzt das Backend dabei ab, folgt der nächste nach der Pause, und ein
	 * Export, an dem es immer abstürzt, endet trotzdem.
	 *
	 * @return ob der Versuch beginnen darf; sonst ist der Auftrag nicht (mehr) fällig oder jetzt fehlgeschlagen
	 */
	boolean versuchBeginnen(Instant jetzt) {
		if (status != Exportstatus.OFFEN || naechsterVersuchAm.isAfter(jetzt)) {
			return false;
		}
		if (versuche >= VERSUCHE) {
			status = Exportstatus.FEHLGESCHLAGEN;
			return false;
		}
		versuche++;
		pausieren(jetzt);
		return true;
	}

	void versandVermerken(Instant jetzt) {
		status = Exportstatus.VERSENDET;
		versendetAm = jetzt;
	}

	void fehlversuchVermerken(Instant jetzt) {
		if (versuche >= VERSUCHE) {
			status = Exportstatus.FEHLGESCHLAGEN;
		}
		else {
			pausieren(jetzt);
		}
	}

	private void pausieren(Instant jetzt) {
		naechsterVersuchAm = jetzt.plus(PAUSEN.get(Math.min(versuche, PAUSEN.size()) - 1));
	}

	UUID getNutzerId() {
		return nutzerId;
	}

	Exportstatus getStatus() {
		return status;
	}

	Instant getAngefordertAm() {
		return angefordertAm;
	}

	int getVersuche() {
		return versuche;
	}

	@Nullable Instant getVersendetAm() {
		return versendetAm;
	}

}
