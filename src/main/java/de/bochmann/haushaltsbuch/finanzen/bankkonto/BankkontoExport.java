package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.export.Beschreibung;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.export.Exportquelle;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Die Bankkonten für den Datenexport, nur die, die der Nutzer sehen darf ({@link SichtbareBankkonten}): Private Konten
 * anderer Mitglieder gehören nicht in seinen Export. Statt der Keycloak-ID des Inhabers steht da, wem das Konto
 * gehört.
 */
@Component
class BankkontoExport implements Exportquelle {

	/** Wem ein Konto gehört, aus Sicht dessen, der exportiert. */
	enum Inhaber {

		DU,

		GEMEINSAM,

		ANDERES_MITGLIED

	}

	private static final Beschreibung BESCHREIBUNG = new Beschreibung(
			"deine Bankkonten und die, die du im Haushalt siehst; inhaber: DU, GEMEINSAM oder ANDERES_MITGLIED",
			"your bank accounts and those you can see in the household; inhaber (owner): DU (you), GEMEINSAM (shared)"
					+ " or ANDERES_MITGLIED (another member)");

	private final SichtbareBankkonten sichtbare;

	BankkontoExport(SichtbareBankkonten sichtbare) {
		this.sichtbare = sichtbare;
	}

	@Override
	public List<Exportdatei> dateien(UUID haushaltId, UUID nutzerId) {
		List<List<Object>> zeilen = sichtbare.alle(nutzerId).stream()
				.sorted(Comparator.comparing(Bankkonto::getAngelegtAm).thenComparing(Bankkonto::getId))
				.map(bankkonto -> zeile(bankkonto, nutzerId))
				.toList();
		return List.of(new Exportdatei("bankkonten", BESCHREIBUNG,
				List.of("id", "bank_schluessel", "bank", "name", "kontotyp", "waehrung", "iban", "zinssatz", "inhaber",
						"sichtbar_fuer_haushalt", "angelegt_am", "geaendert_am"),
				zeilen));
	}

	private static List<Object> zeile(Bankkonto bankkonto, UUID nutzerId) {
		var bank = bankkonto.bank();
		return Arrays.asList(bankkonto.getId(), bank.schluessel(), bank.name(), bankkonto.getName(),
				bankkonto.getKontotyp(), bankkonto.getWaehrung(), bankkonto.getIban(), bankkonto.getZinssatz(),
				inhaber(bankkonto, nutzerId), bankkonto.isSichtbarFuerHaushalt(), bankkonto.getAngelegtAm(),
				bankkonto.getGeaendertAm());
	}

	private static Inhaber inhaber(Bankkonto bankkonto, UUID nutzerId) {
		if (bankkonto.getInhaber() == null) {
			return Inhaber.GEMEINSAM;
		}
		return bankkonto.getInhaber().equals(nutzerId) ? Inhaber.DU : Inhaber.ANDERES_MITGLIED;
	}

}
