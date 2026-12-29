package de.bochmann.haushaltsbuch.finanzen.kontoimport;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt.Importzustand;
import de.bochmann.haushaltsbuch.shared.fachdaten.FachEntity;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

	@Column(name = "uebernommen_am")
	private Instant uebernommenAm;

	@Enumerated(EnumType.STRING)
	@Column(name = "kontostand_antwort", length = 40)
	private Kontostandbestaetigung kontostandAntwort;

	@Column(name = "kontostand_betrag", precision = 19, scale = Geld.NACHKOMMASTELLEN)
	private BigDecimal kontostandBetrag;

	@ElementCollection
	@CollectionTable(name = "kontoimport_dateiauswahl", joinColumns = @JoinColumn(name = "kontoimport_id"))
	@MapKeyColumn(name = "kontoimport_datei_id")
	@Enumerated(EnumType.STRING)
	@Column(name = "auswahl", nullable = false, length = 40)
	private Map<UUID, Dateiauswahl> dateiauswahl = new HashMap<>();

	@ElementCollection
	@CollectionTable(name = "kontoimport_einzelauswahl", joinColumns = @JoinColumn(name = "kontoimport_id"))
	private Set<Einzelauswahl> einzelauswahl = new HashSet<>();

	@ElementCollection
	@CollectionTable(name = "kontoimport_nicht_gefunden", joinColumns = @JoinColumn(name = "kontoimport_id"))
	@MapKeyColumn(name = "buchung_id")
	@Enumerated(EnumType.STRING)
	@Column(name = "auswahl", nullable = false, length = 40)
	private Map<UUID, NichtGefundenAuswahl> nichtGefunden = new HashMap<>();

	protected Kontoimport() {
	}

	public Kontoimport(UUID bankkontoId, Instant jetzt) {
		this.bankkontoId = bankkontoId;
		this.zustand = Importzustand.HOCHLADEN;
		this.letzteAenderungAm = jetzt;
	}

	/**
	 * Vor dem Hinzufügen oder Entfernen einer Datei: Nach dem Lesen oder einem Fehler geht es zurück zu
	 * {@code HOCHLADEN}; die Datei des anderen Kontos lässt sich so entfernen und Neues ergänzen. Die Antwort zum
	 * Kontostand geht verloren, weil Tag und Betrag der Frage von den Dateien abhängen; die Auswahl bei Dubletten und
	 * nicht gefundenen Buchungen bleibt für die Dateien und Buchungen, die es noch gibt.
	 *
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR}, solange gelesen wird und nach der Übernahme
	 */
	public void dateienAendern(Instant jetzt) {
		if (zustand == Importzustand.LESEN || zustand == Importzustand.UEBERNOMMEN) {
			throw KontoimportException.nichtAenderbar(getId(), zustand);
		}
		zustand = Importzustand.HOCHLADEN;
		letzteAenderungAm = jetzt;
		kontostandAntwort = null;
		kontostandBetrag = null;
	}

	/**
	 * Speichert die Eingaben aus der Vorschau, damit sie beim Verlassen der Seite erhalten bleiben; ersetzt die
	 * bisherigen. Ob und wie sie zählen, entscheidet die Vorschau. Gibt es eine einzelne Dublette doppelt, gilt die
	 * letzte.
	 *
	 * @param eingaben nur zu Dateien dieses Imports; das prüft der Aufrufer
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}
	 */
	public void entscheiden(Vorschaueingaben eingaben, Instant jetzt) {
		vorschauPruefen();
		kontostandAntwort = eingaben.kontostandAntwort();
		kontostandBetrag = eingaben.kontostandBetrag() == null ? null : Geld.normiert(eingaben.kontostandBetrag());
		dateiauswahl.clear();
		dateiauswahl.putAll(eingaben.dateien());
		Map<String, Einzelauswahl> jeStelle = new LinkedHashMap<>();
		eingaben.einzeln().forEach(auswahl -> jeStelle.put(auswahl.dateiId() + "/" + auswahl.position(), auswahl));
		einzelauswahl.clear();
		einzelauswahl.addAll(jeStelle.values());
		nichtGefunden.clear();
		nichtGefunden.putAll(eingaben.nichtGefunden());
		letzteAenderungAm = jetzt;
	}

	/** @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}: Erst dann gibt es eine */
	public void vorschauPruefen() {
		if (zustand != Importzustand.PRUEFEN) {
			throw KontoimportException.nichtAenderbar(getId(), zustand);
		}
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

	/**
	 * Die Buchungen sind gespeichert (PR-7): Der Import ändert sich nicht mehr, die Entscheidungen fallen weg.
	 *
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}
	 */
	public void uebernehmen(Instant jetzt) {
		vorschauPruefen();
		zustand = Importzustand.UEBERNOMMEN;
		letzteAenderungAm = jetzt;
		uebernommenAm = jetzt;
		kontostandAntwort = null;
		kontostandBetrag = null;
		dateiauswahl.clear();
		einzelauswahl.clear();
		nichtGefunden.clear();
	}

	/**
	 * Vor der Vorschau beim Löschen: Nur einen übernommenen Import gibt es im Konto (IL-3); einen offenen verwirft
	 * man.
	 *
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} vor der Übernahme
	 */
	public void loeschenPruefen() {
		if (!isUebernommen()) {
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

	/** {@code null} vor der Übernahme. */
	public @Nullable Instant getUebernommenAm() {
		return uebernommenAm;
	}

	public boolean isUebernommen() {
		return zustand == Importzustand.UEBERNOMMEN;
	}

	public @Nullable Kontostandbestaetigung getKontostandAntwort() {
		return kontostandAntwort;
	}

	public @Nullable BigDecimal getKontostandBetrag() {
		return kontostandBetrag;
	}

	/** Je Datei die Auswahl für alle ihre Dubletten. */
	public Map<UUID, Dateiauswahl> getDateiauswahl() {
		return Map.copyOf(dateiauswahl);
	}

	/** Nach Datei und Stelle sortiert. */
	public List<Einzelauswahl> getEinzelauswahl() {
		return einzelauswahl.stream()
				.sorted(Comparator.comparing(Einzelauswahl::dateiId).thenComparingInt(Einzelauswahl::position))
				.toList();
	}

	/** Je Buchung von Hand, die in den Auszügen fehlt, die Auswahl. */
	public Map<UUID, NichtGefundenAuswahl> getNichtGefunden() {
		return Map.copyOf(nichtGefunden);
	}

}
