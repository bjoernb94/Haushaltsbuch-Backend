package de.bochmann.haushaltsbuch.finanzen.kontoimport.bearbeitung;

import de.bochmann.haushaltsbuch.finanzen.buchung.Buchungsuebernahme;
import de.bochmann.haushaltsbuch.finanzen.buchung.Importbuchungen;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.DateiinhaltRepository;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug.Kontoauszuege;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Uebernahmeplan;
import de.bochmann.haushaltsbuch.finanzen.saldo.Auszugssalden;
import de.bochmann.haushaltsbuch.finanzen.saldo.Kontosalden;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Speichert den Plan einer Übernahme ({@code vorschau.Uebernahmeplan}): Buchungen über
 * {@code finanzen.buchung.Buchungsuebernahme}, Salden der Auszüge über {@code finanzen.saldo.Kontosalden}. Der Auszug
 * einer Datei, die zählt, wird übernommen, der einer anderen verworfen; die Inhalte aller Dateien werden gelöscht.
 * Prüfen und Sperren ist Sache des Aufrufers ({@link KontoimportService#uebernehmen}); gespeichert wird in seiner
 * Transaktion.
 */
@Component
class Importuebernahme {

	private final Buchungsuebernahme buchungsuebernahme;

	private final Kontosalden salden;

	private final Kontoauszuege kontoauszuege;

	private final DateiinhaltRepository inhalte;

	Importuebernahme(Buchungsuebernahme buchungsuebernahme, Kontosalden salden, Kontoauszuege kontoauszuege,
			DateiinhaltRepository inhalte) {
		this.buchungsuebernahme = buchungsuebernahme;
		this.salden = salden;
		this.kontoauszuege = kontoauszuege;
		this.inhalte = inhalte;
	}

	/**
	 * @param dateien alle Dateien des Imports; die Stellen im Plan zählen in dieser Liste
	 */
	void speichern(UUID bankkontoId, Uebernahmeplan plan, List<KontoimportDatei> dateien) {
		Map<UUID, UUID> auszugJeDatei = kontoauszuege.idsZuDateien(dateien.stream().map(KontoimportDatei::getId)
				.toList());
		Function<Integer, UUID> auszug = stelle -> Objects.requireNonNull(
				auszugJeDatei.get(dateien.get(stelle).getId()), "A read file has a statement.");
		buchungsuebernahme.uebernehmen(bankkontoId, importbuchungen(plan, auszug));
		salden.auszuegeUebernehmen(bankkontoId, auszugssalden(plan, auszug));
		auszuegeAbschliessen(plan, dateien);
	}

	private static Importbuchungen importbuchungen(Uebernahmeplan plan, Function<Integer, UUID> auszug) {
		return new Importbuchungen(
				plan.neue().stream()
						.map(neu -> new Importbuchungen.Neu(neu.buchung(), neu.dateien().stream().map(auszug)
								.collect(Collectors.toSet())))
						.toList(),
				plan.zusammenfuehrungen().stream()
						.map(zusammenfuehrung -> new Importbuchungen.Zusammenfuehrung(zusammenfuehrung.buchung(),
								zusammenfuehrung.ausAuszug(), auszug.apply(zusammenfuehrung.datei())))
						.toList(),
				plan.zuordnungen().stream()
						.map(zuordnung -> new Importbuchungen.Zuordnung(zuordnung.buchung(),
								auszug.apply(zuordnung.datei())))
						.toList(),
				plan.vervollstaendigungen().stream()
						.map(vervollstaendigung -> new Importbuchungen.Vervollstaendigung(vervollstaendigung.buchung(),
								vervollstaendigung.bankangaben()))
						.toList(),
				plan.loeschen());
	}

	/** Je Datei, die zählt, ihre Salden; der eingegebene Endsaldo ersetzt den der Datei. */
	private static List<Auszugssalden> auszugssalden(Uebernahmeplan plan, Function<Integer, UUID> auszug) {
		Uebernahmeplan.EingegebenerEndsaldo eingegeben = plan.eingegebenerEndsaldo();
		return plan.auszuege().stream()
				.map(datei -> {
					boolean mitEingabe = eingegeben != null && eingegeben.datei() == datei.datei();
					return new Auszugssalden(auszug.apply(datei.datei()), datei.zeitraum().von(),
							datei.zeitraum().bis(), datei.anfangssaldo(),
							mitEingabe ? eingegeben.betrag() : datei.endsaldo(), mitEingabe);
				})
				.toList();
	}

	private void auszuegeAbschliessen(Uebernahmeplan plan, List<KontoimportDatei> dateien) {
		Map<Integer, Uebernahmeplan.Auszugsdatei> auszugJeStelle = plan.auszuege().stream()
				.collect(Collectors.toMap(Uebernahmeplan.Auszugsdatei::datei, Function.identity()));
		for (int stelle = 0; stelle < dateien.size(); stelle++) {
			UUID dateiId = dateien.get(stelle).getId();
			Uebernahmeplan.Auszugsdatei datei = auszugJeStelle.get(stelle);
			if (datei == null) {
				kontoauszuege.verwerfen(dateiId);
			}
			else {
				kontoauszuege.uebernehmen(dateiId, datei.zeitraum().von(), datei.zeitraum().bis());
			}
			inhalte.findByDateiId(dateiId).ifPresent(inhalte::delete);
		}
	}

}
