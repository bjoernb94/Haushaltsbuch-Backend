package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.bank.Dateiformat;
import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Eine hochgeladene Datei eines {@link Kontoimport}s, ohne ihren Inhalt ({@link Dateiinhalt}): Name, Größe und, sobald
 * gelesen, Format und Ergebnis. Der Name ist der des Nutzers ({@code bearbeitung.Dateinamen}); er bestimmt nicht das
 * Format.
 */
@Entity
@Table(name = "kontoimport_datei")
public class KontoimportDatei extends FachEntity {

	/** Höchstens so viele Zeichen hat ein Dateiname. */
	public static final int NAME = 255;

	/** Nach so vielen begonnenen Versuchen, bei denen das Backend abgestürzt ist, gilt die Datei als zu umfangreich. */
	static final int LESEVERSUCHE = 2;

	@Column(name = "kontoimport_id", nullable = false, updatable = false)
	private UUID kontoimportId;

	@Column(name = "name", nullable = false, length = NAME, updatable = false)
	private String name;

	@Column(name = "groesse", nullable = false, updatable = false)
	private long groesse;

	@Column(name = "pruefsumme", nullable = false, length = 64, updatable = false)
	private String pruefsumme;

	@Enumerated(EnumType.STRING)
	@Column(name = "format", length = 40)
	private Dateiformat format;

	@Enumerated(EnumType.STRING)
	@Column(name = "ergebnis", length = 40)
	private Dateiergebnis ergebnis;

	@Column(name = "leseversuche", nullable = false)
	private int leseversuche;

	protected KontoimportDatei() {
	}

	public KontoimportDatei(UUID kontoimportId, String name, long groesse, String pruefsumme) {
		this.kontoimportId = kontoimportId;
		this.name = name;
		this.groesse = groesse;
		this.pruefsumme = pruefsumme;
	}

	/**
	 * Zählt den Versuch, bevor gelesen wird. Ist das Backend dabei schon {@link #LESEVERSUCHE}-mal abgestürzt, wird
	 * nicht mehr gelesen: Die Datei gilt als {@link Dateiergebnis#ZU_UMFANGREICH}, und der Import läuft weiter.
	 *
	 * @return ob gelesen werden soll
	 */
	boolean lesenBeginnen() {
		if (leseversuche >= LESEVERSUCHE) {
			ergebnisSetzen(Dateiergebnis.ZU_UMFANGREICH, format);
			return false;
		}
		leseversuche++;
		return true;
	}

	void ergebnisSetzen(Dateiergebnis ergebnis, @Nullable Dateiformat format) {
		this.ergebnis = ergebnis;
		this.format = format;
	}

	UUID getKontoimportId() {
		return kontoimportId;
	}

	public String getName() {
		return name;
	}

	public long getGroesse() {
		return groesse;
	}

	String getPruefsumme() {
		return pruefsumme;
	}

	public @Nullable Dateiformat getFormat() {
		return format;
	}

	/** {@code null}, solange die Datei nicht gelesen ist. */
	public @Nullable Dateiergebnis getErgebnis() {
		return ergebnis;
	}

	int getLeseversuche() {
		return leseversuche;
	}

}
