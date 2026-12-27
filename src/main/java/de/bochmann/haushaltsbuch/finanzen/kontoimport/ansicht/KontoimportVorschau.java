package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsauswertung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Kontogrundlage;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoimport;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDateiRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportException;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.GelesenerAuszug;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.Kontoauszuege;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Die Vorschau eines gelesenen Imports ({@link Vorschauberechnung}) mit den gespeicherten Entscheidungen; ändert nichts
 * am Konto. Zugriff wie beim Abrufen des Imports ({@link KontoimportAnsicht}). Die Entscheidungen speichert
 * {@code bearbeitung.KontoimportService}.
 */
@Service
public class KontoimportVorschau {

	private final Bankkonten bankkonten;

	private final KontoimportRepository repository;

	private final KontoimportDateiRepository dateien;

	private final Kontoauszuege kontoauszuege;

	private final Buchungsauswertung buchungsauswertung;

	KontoimportVorschau(Bankkonten bankkonten, KontoimportRepository repository, KontoimportDateiRepository dateien,
			Kontoauszuege kontoauszuege, Buchungsauswertung buchungsauswertung) {
		this.bankkonten = bankkonten;
		this.repository = repository;
		this.dateien = dateien;
		this.kontoauszuege = kontoauszuege;
		this.buchungsauswertung = buchungsauswertung;
	}

	/**
	 * @throws NichtGefundenException wenn der Nutzer das Konto nicht sieht, auch für einen unbekannten Import
	 * @throws NurFuerInhaberException bei einem sichtbaren eigenen Konto eines anderen Mitglieds
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}
	 */
	@Transactional(readOnly = true)
	KontoimportVorschauAntwort abrufen(UUID id, UUID nutzerId) {
		Kontoimport kontoimport = repository.findById(id)
				.orElseThrow(() -> new NichtGefundenException("Import %s not found.".formatted(id)));
		return berechnen(kontoimport, bankkonten.bearbeitbares(kontoimport.getBankkontoId(), nutzerId));
	}

	/**
	 * Für einen Import, dessen Zugriff der Aufrufer geprüft hat, in dessen Transaktion.
	 *
	 * @param konto das Konto des Imports
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public KontoimportVorschauAntwort berechnen(Kontoimport kontoimport, Kontobezug konto) {
		kontoimport.vorschauPruefen();
		List<KontoimportDatei> alle = dateien.findByKontoimport(kontoimport.getId());
		Map<UUID, GelesenerAuszug> auszuege = kontoauszuege.zuDateien(alle.stream()
				.filter(datei -> datei.getErgebnis() == Dateiergebnis.GELESEN)
				.map(KontoimportDatei::getId)
				.toList());
		List<Vorschaudatei> vorschaudateien = alle.stream()
				.map(datei -> vorschaudatei(datei, auszuege.get(datei.getId())))
				.toList();
		Kontogrundlage grundlage = buchungsauswertung.grundlage(konto.id());
		Vorschau vorschau = Vorschauberechnung.berechnen(grundlage.buchungen(),
				kontoauszuege.uebernommene(konto.id()), grundlage.bekannterKontostand(), vorschaudateien,
				kontoimport.getKontostandAntwort(), kontoimport.getKontostandBetrag());
		return KontoimportVorschauAntwort.aus(kontoimport, konto, alle, vorschau);
	}

	/** Eine gelesene Datei hat immer einen Auszug; er wird mit ihr gespeichert ({@code lesen.Lesevorgang}). */
	private static Vorschaudatei vorschaudatei(KontoimportDatei datei, @Nullable GelesenerAuszug auszug) {
		Dateiergebnis ergebnis = Objects.requireNonNull(datei.getErgebnis(), "In PRUEFEN every file has a result.");
		if (!ergebnis.gelesen()) {
			return Vorschaudatei.ausgelassen(datei.getName(), ergebnis);
		}
		return Vorschaudatei.gelesen(datei.getName(), Objects.requireNonNull(auszug,
				"A read file has a statement."));
	}

}
