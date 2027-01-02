package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Ausgleich;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import de.bochmann.haushaltsbuch.finanzen.berechnung.KontostandAm;
import de.bochmann.haushaltsbuch.finanzen.berechnung.Kontowerte;
import de.bochmann.haushaltsbuch.finanzen.saldo.Kontosalden;
import de.bochmann.haushaltsbuch.finanzen.saldo.Salden;
import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Nimmt beim Löschen eines Imports zurück, was seine Übernahme an Buchungen und Salden eines Kontos gespeichert hat
 * (IL-4 bis IL-7, ADR 0053): Buchungen, die in keinem anderen Auszug stehen, sind gelöscht; zusammengeführte Buchungen
 * von Hand stehen wieder mit ihren Angaben von Hand da; die Salden seiner Auszüge sind gelöscht. Bleibt ein Konto mit
 * Buchungen, aber ohne Auszug und ohne Kontostand vor der ersten Buchung, wird der Kontostand vor der ersten
 * verbliebenen Buchung zu diesem (BE-6), damit sich der Kontostand nur um die gelöschten Buchungen ändert.
 * <p>
 * Die Vorschau ({@link #berechnen}) und das Löschen ({@link #zuruecknehmen}) rechnen mit demselben Plan. Läuft in der
 * Transaktion des Aufrufers, der den Zugriff geprüft hat; wer löscht, hat das Konto gesperrt und erhöht danach den
 * Buchungsstand.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Buchungsruecknahme {

	private final BuchungRepository buchungen;

	private final Kontosalden salden;

	Buchungsruecknahme(BuchungRepository buchungen, Kontosalden salden) {
		this.buchungen = buchungen;
		this.salden = salden;
	}

	/**
	 * Was das Löschen bewirken würde, ohne etwas zu ändern.
	 *
	 * @param bankkontoId ein Konto des aktuellen Haushalts, das der Nutzer bearbeiten darf
	 * @param kontoauszugIds die übernommenen Auszüge des Imports
	 */
	public Ruecknahme berechnen(UUID bankkontoId, Set<UUID> kontoauszugIds) {
		return plan(bankkontoId, kontoauszugIds).ruecknahme();
	}

	/**
	 * Nimmt die Übernahme zurück; die Auszüge selbst löscht der Aufrufer danach.
	 *
	 * @param bankkontoId wie bei {@link #berechnen}, mit gesperrter Zeile
	 * @param kontoauszugIds wie bei {@link #berechnen}
	 */
	public Ruecknahme zuruecknehmen(UUID bankkontoId, Set<UUID> kontoauszugIds) {
		Plan plan = plan(bankkontoId, kontoauszugIds);
		for (Buchung buchung : plan.betroffene()) {
			if (plan.loeschen().contains(buchung.getId())) {
				buchungen.delete(buchung);
			}
			else {
				buchung.auszuegeEntfernen(kontoauszugIds);
			}
		}
		salden.auszuegeEntfernen(bankkontoId, kontoauszugIds);
		if (plan.kontostandVorErsterBuchungEntfernen()) {
			salden.vorErsterBuchungEntfernen(bankkontoId);
		}
		KontostandAm neu = plan.kontostandVorErsterBuchung();
		if (neu != null) {
			salden.vorErsterBuchungEingeben(bankkontoId, neu.datum(), neu.betrag());
		}
		return plan.ruecknahme();
	}

	private Plan plan(UUID bankkontoId, Set<UUID> kontoauszugIds) {
		List<Buchung> betroffene = kontoauszugIds.isEmpty() ? List.of()
				: buchungen.findInAuszuegen(bankkontoId, kontoauszugIds);
		Set<UUID> loeschen = new HashSet<>();
		int kategorienVonHand = 0;
		Map<UUID, Buchungszeile> vonHand = new HashMap<>();
		for (Buchung buchung : betroffene) {
			if (!kontoauszugIds.containsAll(buchung.getKontoauszuege())) {
				continue;
			}
			if (buchung.isZusammengefuehrt()) {
				vonHand.put(buchung.getId(), new Buchungszeile(buchung.getId(), bankkontoId,
						buchung.getUrspruenglichesDatum(), buchung.getBetrag(), Buchungsherkunft.VON_HAND));
			}
			else {
				loeschen.add(buchung.getId());
				if (buchung.getKategorieHerkunft() == Kategorieherkunft.VON_HAND) {
					kategorienVonHand++;
				}
			}
		}
		List<Buchungszeile> vorher = buchungen.findZeilen(List.of(bankkontoId));
		List<Buchungszeile> nachher = vorher.stream()
				.filter(zeile -> !loeschen.contains(zeile.id()))
				.map(zeile -> vonHand.getOrDefault(zeile.id(), zeile))
				.toList();
		Kontowerte werteVorher = Buchungsauswertung.werte(vorher, salden.salden(bankkontoId));
		Salden saldenNachher = salden.saldenOhne(bankkontoId, kontoauszugIds);
		boolean bekanntenEntfernen = false;
		KontostandAm neuerBekannter = null;
		if (nachher.isEmpty()) {
			bekanntenEntfernen = saldenNachher.bekannterKontostand() != null;
			saldenNachher = saldenNachher.ohneBekanntenKontostand();
		}
		else if (saldenNachher.auszuege().isEmpty() && saldenNachher.bekannterKontostand() == null
				&& werteVorher.kontostand() != null) {
			neuerBekannter = kontostandAmEnde(tagVorErsterBuchung(nachher), werteVorher.kontostand(), vorher,
					werteVorher.ausgleiche());
			saldenNachher = new Salden(List.of(), neuerBekannter, neuerBekannter);
		}
		BigDecimal kontostandNachher = Buchungsauswertung.werte(nachher, saldenNachher).kontostand();
		return new Plan(betroffene, loeschen, bekanntenEntfernen, neuerBekannter, new Ruecknahme(loeschen.size(),
				vonHand.size(), kategorienVonHand, werteVorher.kontostand(), kontostandNachher));
	}

	private static LocalDate tagVorErsterBuchung(List<Buchungszeile> zeilen) {
		return zeilen.stream().map(Buchungszeile::datum).min(Comparator.naturalOrder()).orElseThrow().minusDays(1);
	}

	/** Der Kontostand am Ende von {@code tag}, wie das Konto ihn vor dem Löschen berechnet. */
	private static KontostandAm kontostandAmEnde(LocalDate tag, BigDecimal kontostand, List<Buchungszeile> zeilen,
			List<Ausgleich> ausgleiche) {
		BigDecimal danach = zeilen.stream()
				.filter(zeile -> zeile.datum().isAfter(tag))
				.map(Buchungszeile::betrag)
				.reduce(Geld.NULL, BigDecimal::add)
				.add(ausgleiche.stream()
						.filter(ausgleich -> ausgleich.datum().isAfter(tag))
						.map(Ausgleich::betrag)
						.reduce(Geld.NULL, BigDecimal::add));
		return new KontostandAm(tag, Geld.normiert(kontostand.subtract(danach)));
	}

	/**
	 * Was das Löschen eines Imports an den Buchungen und am Kontostand ändert.
	 *
	 * @param geloeschte Buchungen, die in keinem anderen Auszug stehen
	 * @param vonHand zusammengeführte Buchungen von Hand, die wieder mit ihren Angaben von Hand dastehen (IL-4); sie
	 *        behalten ihre Kategorie
	 * @param kategorienVonHand davon {@code geloeschte} mit einer Kategorie von Hand, die mit ihnen verloren geht (AN-18)
	 * @param kontostandVorher {@code null} ohne Kontostand
	 * @param kontostandNachher {@code null}, wenn das Konto danach keinen Kontostand hat
	 */
	public record Ruecknahme(int geloeschte, int vonHand, int kategorienVonHand,
			@Nullable BigDecimal kontostandVorher, @Nullable BigDecimal kontostandNachher) {
	}

	/**
	 * @param betroffene alle Buchungen in den Auszügen, auch die, die in einem weiteren stehen und bleiben (IL-5)
	 * @param loeschen davon die IDs der Buchungen, die gelöscht werden
	 */
	private record Plan(List<Buchung> betroffene, Set<UUID> loeschen, boolean kontostandVorErsterBuchungEntfernen,
			@Nullable KontostandAm kontostandVorErsterBuchung, Ruecknahme ruecknahme) {
	}

}
