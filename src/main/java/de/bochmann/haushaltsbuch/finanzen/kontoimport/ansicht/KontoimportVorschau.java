package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Bankkonten;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.bankkonto.NurFuerInhaberException;
import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsauswertung;
import de.bochmann.haushaltsbuch.finanzen.buchung.Kontogrundlage;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiergebnis;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Einzelauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoimport;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDateiRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportException;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.GelesenerAuszug;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.Kontoauszuege;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Uebernahmeplan;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschauberechnung;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschaudatei;
import de.bochmann.haushaltsbuch.shared.fehler.NichtGefundenException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.IntStream;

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
	 * Die einzelnen Dubletten einer Datei, für die SPA beim Aufklappen; gerechnet wie die ganze Vorschau.
	 *
	 * @throws NichtGefundenException auch für eine Datei eines anderen Imports
	 * @throws NurFuerInhaberException bei einem sichtbaren eigenen Konto eines anderen Mitglieds
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}
	 */
	@Transactional(readOnly = true)
	KontoimportDublettenAntwort dublettenAbrufen(UUID id, UUID dateiId, UUID nutzerId) {
		Kontoimport kontoimport = repository.findById(id)
				.orElseThrow(() -> new NichtGefundenException("Import %s not found.".formatted(id)));
		Kontobezug konto = bankkonten.bearbeitbares(kontoimport.getBankkontoId(), nutzerId);
		Berechnet berechnet = rechnen(kontoimport, konto);
		int stelle = IntStream.range(0, berechnet.dateien().size())
				.filter(index -> berechnet.dateien().get(index).getId().equals(dateiId))
				.findFirst()
				.orElseThrow(() -> new NichtGefundenException("File %s not found.".formatted(dateiId)));
		return KontoimportDublettenAntwort.aus(stelle, berechnet.dateien(), berechnet.vorschau().dubletten(),
				konto.waehrung());
	}

	/**
	 * Für einen Import, dessen Zugriff der Aufrufer geprüft hat, in dessen Transaktion.
	 *
	 * @param konto das Konto des Imports
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public KontoimportVorschauAntwort berechnen(Kontoimport kontoimport, Kontobezug konto) {
		Berechnet berechnet = rechnen(kontoimport, konto);
		return KontoimportVorschauAntwort.aus(kontoimport, konto, berechnet.dateien(), berechnet.vorschau());
	}

	/**
	 * Für die Übernahme: die Vorschau, wie die SPA sie bekäme, und was die Übernahme speichert, aus derselben Rechnung;
	 * in der Transaktion des Aufrufers, der den Zugriff geprüft hat.
	 *
	 * @param konto das Konto des Imports
	 * @throws KontoimportException {@code IMPORT_NICHT_AENDERBAR} außer in {@code PRUEFEN}
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public Uebernahme fuerUebernahme(Kontoimport kontoimport, Kontobezug konto) {
		Berechnet berechnet = rechnen(kontoimport, konto);
		Vorschau vorschau = berechnet.vorschau();
		return new Uebernahme(berechnet.dateien(), KontoimportVorschauAntwort.aus(kontoimport, konto,
				berechnet.dateien(), vorschau), berechnet.plan(), vorschau.dateienGesamt() - vorschau.dateienGelesen());
	}

	/**
	 * @param dateien in der Reihenfolge, mit der gerechnet wurde; die Stellen im Plan zählen in dieser Liste
	 * @param ausgelassen Dateien, die nicht gelesen wurden (PR-2)
	 */
	public record Uebernahme(List<KontoimportDatei> dateien, KontoimportVorschauAntwort vorschau, Uebernahmeplan plan,
			int ausgelassen) {

		public Uebernahme {
			dateien = List.copyOf(dateien);
		}

	}

	/** @param dateien in der Reihenfolge, mit der die Vorschau gerechnet hat */
	private record Berechnet(List<KontoimportDatei> dateien, Vorschau vorschau, Uebernahmeplan plan) {
	}

	private Berechnet rechnen(Kontoimport kontoimport, Kontobezug konto) {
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
		Vorschauberechnung.Berechnung berechnung = Vorschauberechnung.mitPlan(grundlage.buchungen(),
				grundlage.salden().auszuege(), grundlage.salden().bekannterKontostand(), vorschaudateien,
				eingaben(kontoimport, alle));
		return new Berechnet(alle, berechnung.vorschau(), berechnung.plan());
	}

	/** Die gespeicherten Eingaben mit der Stelle der Datei statt ihrer ID. */
	private static Vorschauberechnung.Eingaben eingaben(Kontoimport kontoimport, List<KontoimportDatei> dateien) {
		Map<UUID, Dateiauswahl> dateiauswahl = kontoimport.getDateiauswahl();
		List<Einzelauswahl> einzelauswahl = kontoimport.getEinzelauswahl();
		List<Vorschauberechnung.Dateieingabe> jeDatei = new ArrayList<>();
		for (int stelle = 0; stelle < dateien.size(); stelle++) {
			UUID id = dateien.get(stelle).getId();
			List<Vorschau.Einzeln> einzeln = einzelauswahl.stream()
					.filter(auswahl -> auswahl.dateiId().equals(id))
					.map(auswahl -> new Vorschau.Einzeln(auswahl.position(), auswahl.auswahl()))
					.toList();
			if (dateiauswahl.containsKey(id) || !einzeln.isEmpty()) {
				jeDatei.add(new Vorschauberechnung.Dateieingabe(stelle, dateiauswahl.get(id), einzeln));
			}
		}
		return new Vorschauberechnung.Eingaben(kontoimport.getKontostandAntwort(), kontoimport.getKontostandBetrag(),
				jeDatei, kontoimport.getNichtGefunden().entrySet().stream()
				.map(eintrag -> new Vorschauberechnung.NichtGefundenEingabe(eintrag.getKey(), eintrag.getValue()))
				.toList());
	}

	/** Eine gelesene Datei hat immer einen Auszug; er wird mit ihr gespeichert ({@code lesen.Lesevorgang}). */
	private static Vorschaudatei vorschaudatei(KontoimportDatei datei, @Nullable GelesenerAuszug auszug) {
		Dateiergebnis ergebnis = Objects.requireNonNull(datei.getErgebnis(), "In PRUEFEN every file has a result.");
		if (!ergebnis.gelesen()) {
			return Vorschaudatei.ausgelassen(datei.getName(), datei.getFormat(), ergebnis);
		}
		return Vorschaudatei.gelesen(datei.getName(), datei.getFormat(), Objects.requireNonNull(auszug,
				"A read file has a statement."));
	}

}
