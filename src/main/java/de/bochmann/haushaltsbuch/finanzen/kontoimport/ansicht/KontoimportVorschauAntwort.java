package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.bankkonto.Kontobezug;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.Kontoimport;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Was ein Import am Konto ändern würde. Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt
 * „Import-Vorschau“.
 */
public record KontoimportVorschauAntwort(
		UUID id,
		UUID bankkontoId,
		long buchungsstand,
		int neueBuchungen,
		int schonVorhanden,
		int vervollstaendigteBuchungen,
		@Nullable LocalDate von,
		@Nullable LocalDate bis,
		@Nullable BigDecimal kontostandDanach,
		@Nullable LocalDate stand,
		@Nullable BigDecimal kontostandLautAuszug,
		@Nullable AbweichungVomAuszugAntwort abweichungVomAuszug,
		boolean kontostandBleibt,
		int dateienGelesen,
		int dateienGesamt,
		@Nullable KontostandfrageAntwort kontostand,
		List<AusgelasseneDateiAntwort> ausgelassen,
		List<DublettendateiAntwort> dubletten,
		List<NichtGefundeneBuchungAntwort> nichtGefunden,
		List<ErgaenzteBuchungAntwort> ergaenzt,
		List<DateijahrAntwort> jahre) {

	public KontoimportVorschauAntwort {
		ausgelassen = List.copyOf(ausgelassen);
		dubletten = List.copyOf(dubletten);
		nichtGefunden = List.copyOf(nichtGefunden);
		ergaenzt = List.copyOf(ergaenzt);
		jahre = List.copyOf(jahre);
	}

	/** @param dateien in der Reihenfolge, mit der die Vorschau gerechnet hat */
	static KontoimportVorschauAntwort aus(Kontoimport kontoimport, Kontobezug konto, List<KontoimportDatei> dateien,
			Vorschau vorschau) {
		Waehrung waehrung = konto.waehrung();
		return new KontoimportVorschauAntwort(kontoimport.getId(), konto.id(), konto.buchungsstand(),
				vorschau.neueBuchungen(), vorschau.schonVorhanden(), vorschau.vervollstaendigteBuchungen(),
				vorschau.von(), vorschau.bis(),
				betrag(vorschau.kontostandDanach(), waehrung), vorschau.stand(),
				betrag(vorschau.kontostandLautAuszug(), waehrung),
				vorschau.abweichungVomAuszug() == null ? null
						: AbweichungVomAuszugAntwort.aus(vorschau.abweichungVomAuszug(), waehrung),
				vorschau.kontostandBleibt(), vorschau.dateienGelesen(), vorschau.dateienGesamt(),
				vorschau.kontostand() == null ? null : KontostandfrageAntwort.aus(vorschau.kontostand(), waehrung),
				vorschau.ausgelassen().stream()
						.map(datei -> AusgelasseneDateiAntwort.aus(datei, dateien.get(datei.datei())))
						.toList(),
				vorschau.dubletten().stream()
						.map(datei -> DublettendateiAntwort.aus(datei, dateien.get(datei.datei())))
						.toList(),
				vorschau.nichtGefunden().stream()
						.map(buchung -> NichtGefundeneBuchungAntwort.aus(buchung, waehrung))
						.toList(),
				vorschau.ergaenzt().stream().map(buchung -> ErgaenzteBuchungAntwort.aus(buchung, waehrung)).toList(),
				vorschau.jahre().stream().map(jahr -> DateijahrAntwort.aus(jahr, dateien)).toList());
	}

	static @Nullable BigDecimal betrag(@Nullable BigDecimal wert, Waehrung waehrung) {
		return wert == null ? null : Geld.fuerAusgabe(wert, waehrung.nachkommastellen());
	}

}
