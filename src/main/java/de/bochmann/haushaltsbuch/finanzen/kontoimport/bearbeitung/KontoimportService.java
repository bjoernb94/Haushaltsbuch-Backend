package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.bank.Banken;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.buchung.Bestandsbuchung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsauswertung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsruecknahme;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiinhalt;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.DateiinhaltRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Einzelauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoimport;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDateiRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportException;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontostandbestaetigung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.NichtGefundenAuswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Vorschaueingaben;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontoimportAntwort;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontoimportDateiAntwort;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontoimportVorschau;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontoimportUebernahmeAntwort;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontoimportVorschauAntwort;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht.KontostandfrageAntwort;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Kontostandfrageart;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Uebernahmeplan;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.Kontoauszuege;
import de.bochmann.haushaltsbuch.shared.dezimal.Dezimalzahlen;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import de.bochmann.haushaltsbuch.shared.fehler.UngueltigeEingabeException;
import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import de.bochmann.haushaltsbuch.shared.geld.Nachkommastellen;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Kontoimporte anlegen, Dateien hochladen und entfernen, das Lesen starten, Entscheidungen der Vorschau speichern, den
 * Import übernehmen oder verwerfen und einen übernommenen löschen (IM, LE, PR, IL); abrufen: {@code ansicht.KontoimportAnsicht}, Vorschau:
 * {@code ansicht.KontoimportVorschau}. Zugriff
 * wie beim Buchen ({@code finanzen.bankkonto.Bankkonten#bearbeitbares}): nur wer das Konto bearbeiten darf, sonst 403
 * {@code NUR_FUER_INHABER}; ein Konto, das der Nutzer nicht sieht, ergibt wie ein fremder Import 404. Jede Änderung
 * sperrt die Zeile des Imports, damit Nutzer und Job nacheinander ändern. Gelesen wird im Hintergrund
 * ({@code finanzen.kontoimport.lesen}).
 */
@Service
class KontoimportService {

	private final Bankkonten bankkonten;

	private final KontoimportRepository repository;

	private final KontoimportDateiRepository dateien;

	private final DateiinhaltRepository inhalte;

	private final KontoimportVorschau vorschau;

	private final Kontoauszuege kontoauszuege;

	private final Importuebernahme importuebernahme;

	private final Buchungsruecknahme ruecknahme;

	private final Buchungsauswertung buchungsauswertung;

	private final Clock clock;

	private final TransactionTemplate transaktion;

	KontoimportService(Bankkonten bankkonten, KontoimportRepository repository, KontoimportDateiRepository dateien,
			DateiinhaltRepository inhalte, KontoimportVorschau vorschau, Kontoauszuege kontoauszuege,
			Importuebernahme importuebernahme, Buchungsruecknahme ruecknahme,
			Buchungsauswertung buchungsauswertung, Clock clock, PlatformTransactionManager transaktionen) {
		this.bankkonten = bankkonten;
		this.repository = repository;
		this.dateien = dateien;
		this.inhalte = inhalte;
		this.vorschau = vorschau;
		this.kontoauszuege = kontoauszuege;
		this.importuebernahme = importuebernahme;
		this.ruecknahme = ruecknahme;
		this.buchungsauswertung = buchungsauswertung;
		this.clock = clock;
		this.transaktion = new TransactionTemplate(transaktionen);
	}

	/**
	 * Legt einen leeren Import an. Die Zeile des Kontos bleibt gesperrt, damit zwei gleichzeitige Anfragen nicht zwei
	 * offene Importe anlegen (LE-5).
	 *
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht
	 * @throws NurFuerInhaberException bei einem sichtbaren eigenen Konto eines anderen Mitglieds
	 * @throws KontoimportException {@code BANK_NICHT_LESBAR} (IM-11) oder {@code IMPORT_OFFEN} (LE-5)
	 */
	@Transactional
	KontoimportAntwort anlegen(UUID bankkontoId, UUID nutzerId) {
		Kontobezug konto = bankkonten.zumBuchen(bankkontoId, nutzerId);
		if (Banken.lesbareFormate(konto.bank()).isEmpty()) {
			throw KontoimportException.bankNichtLesbar(konto.id());
		}
		if (repository.existsOffenen(konto.id())) {
			throw KontoimportException.importOffen(konto.id());
		}
		Kontoimport kontoimport = repository.save(new Kontoimport(konto.id(), clock.instant()));
		return KontoimportAntwort.aus(kontoimport, List.of());
	}

	/**
	 * Fügt eine Datei hinzu; nach dem Lesen oder einem Fehler geht der Import zurück zu {@code HOCHLADEN}
	 * ({@link Kontoimport#dateienAendern}). Den Inhalt prüft erst der Job. Die Grenze je Haushalt prüft es unter der
	 * Sperre dieses Imports; zwei gleichzeitige Uploads in verschiedene Importe können sie um eine Datei überschreiten.
	 *
	 * @param name wie vom Browser geschickt, bereinigt mit {@link Dateinamen}
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR}, Fehler aus {@link Dateigrenzen#pruefen} oder
	 *         {@code ANFRAGE_UNGUELTIG} ohne Dateinamen
	 */
	@Transactional
	KontoimportDateiAntwort dateiHinzufuegen(UUID id, String name, long groesse, Inhalt inhalt, UUID nutzerId) {
		Kontoimport kontoimport = gesperrt(id, nutzerId);
		kontoimport.dateienAendern(clock.instant());
		Dateigrenzen.pruefen(id, groesse, dateien.sumGroesse(id), dateien.sumGroesseOffener());
		String bereinigt = Dateinamen.bereinigt(name);
		if (bereinigt == null) {
			throw KontoimportException.ohneDateinamen(id);
		}
		byte[] bytes = inhalt.lesen();
		// Die Größe kommt vom Client; maßgeblich ist, was angekommen ist.
		Dateigrenzen.pruefen(id, bytes.length, dateien.sumGroesse(id), dateien.sumGroesseOffener());
		KontoimportDatei datei = dateien.save(new KontoimportDatei(id, bereinigt, bytes.length, pruefsumme(bytes)));
		inhalte.save(new Dateiinhalt(datei.getId(), bytes));
		return KontoimportDateiAntwort.aus(datei);
	}

	/** Der Inhalt einer hochgeladenen Datei, erst gelesen, wenn der Zustand passt. */
	@FunctionalInterface
	interface Inhalt {

		byte[] lesen();

	}

	/**
	 * Entfernt eine Datei mit Inhalt und Auszug, wie {@link #dateiHinzufuegen} auch nach dem Lesen.
	 *
	 * @throws NichtGefundenException auch für eine Datei eines anderen Imports
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR}
	 */
	@Transactional
	void dateiEntfernen(UUID id, UUID dateiId, UUID nutzerId) {
		Kontoimport kontoimport = gesperrt(id, nutzerId);
		KontoimportDatei datei = dateien.findByIdAndKontoimportId(dateiId, id)
				.orElseThrow(() -> new NichtGefundenException("File %s not found.".formatted(dateiId)));
		kontoimport.dateienAendern(clock.instant());
		dateien.delete(datei);
	}

	/**
	 * Startet das Lesen im Hintergrund, auch erneut nach einem Fehler; Dateien mit Ergebnis werden nicht noch einmal
	 * gelesen. Läuft es schon, ändert sich nichts.
	 *
	 * @throws KontoimportException {@code IMPORT_OHNE_DATEIEN} oder {@code IMPORT_NICHT_AENDERBAR}
	 */
	@Transactional
	KontoimportAntwort lesen(UUID id, UUID nutzerId) {
		Kontoimport kontoimport = gesperrt(id, nutzerId);
		var vorhandene = dateien.findByKontoimport(id);
		if (vorhandene.isEmpty()) {
			throw KontoimportException.ohneDateien(id);
		}
		kontoimport.lesenStarten(nutzerId, clock.instant());
		repository.flush();
		return KontoimportAntwort.aus(kontoimport, vorhandene);
	}

	/**
	 * Speichert die Eingaben aus der Vorschau und liefert die neu berechnete; am Konto ändert sich nichts. Was eine
	 * Eingabe bewirkt, entscheidet die Vorschau ({@code vorschau.Vorschauberechnung}). Eingaben zu Dateien, die nicht
	 * zum Import gehören, zählen nicht, ebenso Positionen, die es im Auszug der Datei nicht gibt, und Buchungen, die
	 * keine Buchungen von Hand des Kontos sind; gespeichert werden sie nicht. Gibt es eine Datei oder Buchung doppelt,
	 * gilt die letzte.
	 *
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}
	 * @throws UngueltigeEingabeException {@code Nachkommastellen} am Betrag, wenn die Währung weniger hat
	 */
	@Transactional
	KontoimportVorschauAntwort entscheiden(UUID id, KontoimportEntscheidungen entscheidungen, UUID nutzerId) {
		Kontoimport kontoimport = repository.findGesperrt(id).orElseThrow(() -> nichtGefunden(id));
		Kontobezug konto = bankkonten.bearbeitbares(kontoimport.getBankkontoId(), nutzerId);
		entscheidungenSetzen(kontoimport, konto, entscheidungen);
		repository.flush();
		return vorschau.berechnen(kontoimport, konto);
	}

	/**
	 * Übernimmt den Import (PR-7, PR-12) in zwei Transaktionen. Die erste speichert die mitgeschickten Entscheidungen
	 * wie {@link #entscheiden}; sie bleiben gespeichert, auch wenn die Übernahme danach abgelehnt wird, damit die neu
	 * berechnete Vorschau sie zeigt. Die zweite sperrt Import und Konto erneut, prüft Zustand, Buchungsstand und
	 * Vorschau und speichert mit {@link Importuebernahme}, was sie berechnet ({@code vorschau.Uebernahmeplan}). Die
	 * Zeile des Kontos bleibt darin gesperrt, damit zwei Übernahmen und Buchungen nacheinander laufen. Jede Exception
	 * in der zweiten rollt sie ganz zurück und lässt Konto und Import unverändert. Bucht jemand zwischen den beiden,
	 * fällt das am Buchungsstand auf.
	 * <p>
	 * Bringt der Import weder neue noch zusammengeführte Buchungen, vervollständigt er nur Angaben der Bank an
	 * vorhandenen (#413): Keiner seiner Auszüge zählt, und er wird danach gelöscht, statt unter den Importen zu
	 * stehen.
	 *
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}, {@code VORSCHAU_VERALTET}
	 *         bei einem anderen Buchungsstand, {@code KEINE_NEUEN_BUCHUNGEN}, wenn er weder Buchungen bringt noch
	 *         vervollständigt (PR-14)
	 * @throws UngueltigeEingabeException wie bei {@link #entscheiden} und bei offener Kontostand-Frage
	 */
	KontoimportUebernahmeAntwort uebernehmen(UUID id, KontoimportUebernahme anfrage, UUID nutzerId) {
		transaktion.executeWithoutResult(status -> {
			Kontoimport kontoimport = repository.findGesperrt(id).orElseThrow(() -> nichtGefunden(id));
			Kontobezug konto = bankkonten.bearbeitbares(kontoimport.getBankkontoId(), nutzerId);
			entscheidungenSetzen(kontoimport, konto, anfrage.entscheidungen());
		});
		return Objects.requireNonNull(transaktion.execute(status -> uebernahmeSpeichern(id, anfrage.buchungsstand(),
				nutzerId)));
	}

	/** Der zweite Schritt von {@link #uebernehmen}, in einer Transaktion des Aufrufers. */
	private KontoimportUebernahmeAntwort uebernahmeSpeichern(UUID id, long buchungsstand, UUID nutzerId) {
		Kontoimport kontoimport = repository.findGesperrt(id).orElseThrow(() -> nichtGefunden(id));
		Kontobezug konto = bankkonten.zumBuchen(kontoimport.getBankkontoId(), nutzerId);
		kontoimport.vorschauPruefen();
		if (konto.buchungsstand() != buchungsstand) {
			throw KontoimportException.vorschauVeraltet(id);
		}
		KontoimportVorschau.Uebernahme uebernahme = vorschau.fuerUebernahme(kontoimport, konto);
		kontostandPruefen(id, uebernahme.vorschau().kontostand());
		Uebernahmeplan plan = uebernahme.plan();
		boolean bringtBuchungen = plan.bringtBuchungen();
		if (!bringtBuchungen && plan.vervollstaendigungen().isEmpty()) {
			throw KontoimportException.keineNeuenBuchungen(id);
		}
		importuebernahme.speichern(konto.id(), plan, uebernahme.dateien());
		if (bringtBuchungen) {
			kontoimport.uebernehmen(clock.instant());
		}
		else {
			// Nur vervollständigt: Keine Buchung kennt seine Auszüge, die Datenbank löscht den Rest per Kaskade.
			repository.flush();
			repository.delete(kontoimport);
		}
		bankkonten.buchungsstandErhoehen(konto.id());
		return new KontoimportUebernahmeAntwort(bringtBuchungen ? kontoimport.getId() : null, konto.id(),
				plan.neue().size(), plan.vervollstaendigungen().size(), uebernahme.ausgelassen(),
				plan.ausgelassen().size());
	}

	/**
	 * Die Frage nach dem Kontostand muss beantwortet sein, wo sie Pflicht ist (KS-3, KS-14): sonst ein Feldfehler wie
	 * bei einer Pflichtangabe. „Nein“ braucht immer einen Betrag.
	 */
	private static void kontostandPruefen(UUID id, @Nullable KontostandfrageAntwort frage) {
		if (frage == null) {
			return;
		}
		List<Verstoss> verstoesse = new ArrayList<>();
		if (frage.art() == Kontostandfrageart.FRAGE) {
			if (frage.betrag() == null) {
				verstoesse.add(new Verstoss("kontostandBetrag", "NotNull"));
			}
		}
		else if (frage.antwort() == Kontostandbestaetigung.NEIN && frage.betrag() == null) {
			verstoesse.add(new Verstoss("kontostandBetrag", "NotNull"));
		}
		else if (frage.antwortPflicht() && frage.antwort() == null) {
			verstoesse.add(new Verstoss("kontostandAntwort", "NotNull"));
		}
		if (!verstoesse.isEmpty()) {
			throw new UngueltigeEingabeException(verstoesse, "Balance question of import %s is open.".formatted(id));
		}
	}

	/**
	 * Ersetzt die gespeicherten Eingaben der Vorschau; der Aufrufer hat den Import gesperrt und das Konto geprüft. Was
	 * es im Import nicht gibt, fällt still weg wie bei {@link #entscheiden}, damit niemand die Tabellen füllt.
	 *
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}
	 * @throws UngueltigeEingabeException {@code Nachkommastellen} am Betrag, wenn die Währung weniger hat
	 */
	private void entscheidungenSetzen(Kontoimport kontoimport, Kontobezug konto,
			KontoimportEntscheidungen entscheidungen) {
		UUID id = kontoimport.getId();
		kontoimport.vorschauPruefen();
		BigDecimal betrag = Dezimalzahlen.wert(entscheidungen.kontostandBetrag());
		List<Verstoss> verstoesse = new ArrayList<>();
		Nachkommastellen.pruefe("kontostandBetrag", betrag, konto.waehrung(), verstoesse);
		if (!verstoesse.isEmpty()) {
			throw new UngueltigeEingabeException(verstoesse, "Balance for import %s has too many decimals."
					.formatted(id));
		}
		List<UUID> dateienDesImports = dateien.findByKontoimport(id).stream()
				.map(KontoimportDatei::getId)
				.toList();
		Map<UUID, Integer> zeilenJeDatei = new HashMap<>();
		dateienDesImports.forEach(dateiId -> zeilenJeDatei.put(dateiId, 0));
		kontoauszuege.zuDateien(dateienDesImports).forEach((dateiId, auszug) -> zeilenJeDatei.put(dateiId,
				auszug.zeilen().size()));
		Map<UUID, Dateiauswahl> dateiauswahl = new HashMap<>();
		List<Einzelauswahl> einzeln = new ArrayList<>();
		for (KontoimportDateiEntscheidung datei : liste(entscheidungen.dateien())) {
			Integer zeilen = zeilenJeDatei.get(datei.dateiId());
			if (zeilen == null) {
				continue;
			}
			einzeln.removeIf(auswahl -> auswahl.dateiId().equals(datei.dateiId()));
			dateiauswahl.remove(datei.dateiId());
			if (datei.auswahl() != null) {
				dateiauswahl.put(datei.dateiId(), datei.auswahl());
			}
			liste(datei.einzeln()).stream()
					.filter(dublette -> dublette.position() < zeilen)
					.forEach(dublette -> einzeln.add(new Einzelauswahl(datei.dateiId(), dublette.position(),
							dublette.auswahl())));
		}
		Map<UUID, NichtGefundenAuswahl> nichtGefunden = new HashMap<>();
		List<KontoimportNichtGefundenEntscheidung> buchungen = liste(entscheidungen.nichtGefunden());
		if (!buchungen.isEmpty()) {
			Set<UUID> vonHand = buchungsauswertung.grundlage(konto.id()).buchungen().stream()
					.filter(buchung -> buchung.herkunft() == Buchungsherkunft.VON_HAND)
					.map(Bestandsbuchung::id)
					.collect(Collectors.toSet());
			buchungen.stream()
					.filter(buchung -> vonHand.contains(buchung.buchungId()))
					.forEach(buchung -> nichtGefunden.put(buchung.buchungId(), buchung.auswahl()));
		}
		kontoimport.entscheiden(new Vorschaueingaben(entscheidungen.kontostandAntwort(), betrag, dateiauswahl, einzeln,
				nichtGefunden), clock.instant());
	}

	private static <T> List<T> liste(@Nullable List<T> liste) {
		return liste == null ? List.of() : liste;
	}

	/**
	 * Verwirft einen offenen Import mit allen Dateien und Auszügen (LE-3), auch während gelesen wird: Der Job findet
	 * ihn dann nicht mehr. Einen übernommenen löscht es als Ganzes (IL-3 bis IL-7): Was seine Übernahme an Buchungen
	 * und Salden gespeichert hat, nimmt {@code finanzen.buchung.Buchungsruecknahme} zurück, dann gehen Dateien und
	 * Auszüge mit dem Import. Die Zeile des Kontos bleibt dabei gesperrt, wie bei der Übernahme, und der
	 * Buchungsstand steigt, damit die Vorschau eines offenen Imports am Konto veraltet (PR-12).
	 */
	@Transactional
	void verwerfen(UUID id, UUID nutzerId) {
		Kontoimport kontoimport = gesperrt(id, nutzerId);
		if (!kontoimport.isUebernommen()) {
			repository.delete(kontoimport);
			return;
		}
		Kontobezug konto = bankkonten.zumBuchen(kontoimport.getBankkontoId(), nutzerId);
		ruecknahme.zuruecknehmen(konto.id(), kontoauszuege.idsZuImport(kontoimport.getId()));
		// Buchungen und Salden zuerst, die Datenbank löscht den Rest per Kaskade.
		repository.flush();
		repository.delete(kontoimport);
		bankkonten.buchungsstandErhoehen(konto.id());
	}

	private Kontoimport gesperrt(UUID id, UUID nutzerId) {
		Kontoimport kontoimport = repository.findGesperrt(id).orElseThrow(() -> nichtGefunden(id));
		bankkonten.bearbeitbares(kontoimport.getBankkontoId(), nutzerId);
		return kontoimport;
	}

	private static NichtGefundenException nichtGefunden(UUID id) {
		return new NichtGefundenException("Import %s not found.".formatted(id));
	}

	private static String pruefsumme(byte[] inhalt) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(inhalt));
		}
		catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 is missing in this JVM.", e);
		}
	}

}
