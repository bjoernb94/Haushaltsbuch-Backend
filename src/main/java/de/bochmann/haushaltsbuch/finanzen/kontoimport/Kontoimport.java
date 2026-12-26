package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Ein Kontoimport: Dateien eines Bankkontos, die hochgeladen, im Hintergrund gelesen und nach der Prüfung übernommen
 * werden. Zustände und Übergänge: {@code docs/api/finanzen.md}, Abschnitt „Kontoimport“. Die Dateien sind eigene
 * Entities ({@link KontoimportDatei}), weil Nutzer und Job sie einzeln ändern.
 * <p>
 * Geändert wird nur mit gesperrter Zeile ({@link KontoimportRepository#findGesperrt}); die {@code version} liefert
 * die Antwort deshalb nicht aus, der Job änderte sie ohnehin laufend.
 */
@Entity
@Table(name = "kontoimport")
public class Kontoimport extends FachEntity {

	/** Pause nach dem ersten, zweiten … gescheiterten Versuch des Jobs (ADR 0041). */
	static final List<Duration> PAUSEN = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5));

	static final int VERSUCHE = PAUSEN.size() + 1;

	/** So lange bleibt ein offener Import ohne Änderung, dann löscht ihn {@link KontoimportVerfall}. */
	static final Duration FRIST = Duration.ofDays(7);

	@Column(name = "bankkonto_id", nullable = false, updatable = false)
	private UUID bankkontoId;

	@Enumerated(EnumType.STRING)
	@Column(name = "zustand", nullable = false, length = 40)
	private Importzustand zustand;

	@Column(name = "gestartet_von")
	private UUID gestartetVon;

	@Column(name = "fehlversuche", nullable = false)
	private int fehlversuche;

	@Column(name = "naechster_versuch_am")
	private Instant naechsterVersuchAm;

	@Column(name = "letzte_aenderung_am", nullable = false)
	private Instant letzteAenderungAm;

	protected Kontoimport() {
	}

	public Kontoimport(UUID bankkontoId, Instant jetzt) {
		this.bankkontoId = bankkontoId;
		this.zustand = Importzustand.HOCHLADEN;
		this.letzteAenderungAm = jetzt;
	}

	/**
	 * Vor dem Hinzufügen oder Entfernen einer Datei: Nach dem Lesen oder einem Fehler geht es zurück zu
	 * {@code HOCHLADEN}; die Datei des anderen Kontos lässt sich so entfernen und Neues ergänzen.
	 *
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR}, solange gelesen wird und nach der Übernahme
	 */
	public void dateienAendern(Instant jetzt) {
		if (zustand == Importzustand.LESEN || zustand == Importzustand.UEBERNOMMEN) {
			throw KontoimportException.nichtAenderbar(getId(), zustand);
		}
		zustand = Importzustand.HOCHLADEN;
		letzteAenderungAm = jetzt;
	}

	/**
	 * Startet das Lesen, auch erneut nach einem Fehler; läuft es schon, bleibt alles, wie es ist. Der Job liest mit dem
	 * Zugriff des Nutzers, der startet.
	 *
	 * @return ob das Lesen jetzt beginnt
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} in {@code PRUEFEN} und nach der Übernahme
	 */
	public boolean lesenStarten(UUID nutzerId, Instant jetzt) {
		if (zustand == Importzustand.LESEN) {
			return false;
		}
		if (zustand == Importzustand.PRUEFEN || zustand == Importzustand.UEBERNOMMEN) {
			throw KontoimportException.nichtAenderbar(getId(), zustand);
		}
		zustand = Importzustand.LESEN;
		gestartetVon = nutzerId;
		fehlversuche = 0;
		naechsterVersuchAm = jetzt;
		letzteAenderungAm = jetzt;
		return true;
	}

	/** @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} nach der Übernahme */
	public void verwerfenPruefen() {
		if (zustand == Importzustand.UEBERNOMMEN) {
			throw KontoimportException.nichtAenderbar(getId(), zustand);
		}
	}

	/** Ob der Job jetzt lesen darf. */
	boolean faellig(Instant jetzt) {
		return zustand == Importzustand.LESEN && (naechsterVersuchAm == null || !naechsterVersuchAm.isAfter(jetzt));
	}

	/** Eine Datei wurde gelesen oder ausgelassen: Die Fehlversuche zählen neu. */
	void dateiGelesen() {
		fehlversuche = 0;
	}

	/**
	 * Alle Dateien haben ein Ergebnis. Gehört eine einem anderen Konto, geht der Import zurück zu {@code HOCHLADEN}
	 * (LE-4), sonst wartet er auf die Prüfung.
	 */
	void lesenAbschliessen(boolean dateiEinesAnderenKontos, Instant jetzt) {
		zustand = dateiEinesAnderenKontos ? Importzustand.HOCHLADEN : Importzustand.PRUEFEN;
		naechsterVersuchAm = null;
		letzteAenderungAm = jetzt;
	}

	/**
	 * Ein Versuch des Jobs ist gescheitert, nicht an einer Datei; nach {@link #VERSUCHE} ist der Import
	 * fehlgeschlagen.
	 */
	void fehlversuchVermerken(Instant jetzt) {
		fehlversuche++;
		if (fehlversuche >= VERSUCHE) {
			zustand = Importzustand.FEHLGESCHLAGEN;
			naechsterVersuchAm = null;
			letzteAenderungAm = jetzt;
		}
		else {
			naechsterVersuchAm = jetzt.plus(PAUSEN.get(fehlversuche - 1));
		}
	}

	public UUID getBankkontoId() {
		return bankkontoId;
	}

	public Importzustand getZustand() {
		return zustand;
	}

	@Nullable UUID getGestartetVon() {
		return gestartetVon;
	}

	int getFehlversuche() {
		return fehlversuche;
	}

	Instant getLetzteAenderungAm() {
		return letzteAenderungAm;
	}

}
