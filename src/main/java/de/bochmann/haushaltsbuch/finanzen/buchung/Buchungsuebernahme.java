package de.bochmann.haushaltsbuch.finanzen.buchung;

import de.bochmann.haushaltsbuch.finanzen.berechnung.Buchungsherkunft;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Speichert bei der Übernahme eines Imports, was die Vorschau berechnet hat ({@link Importbuchungen}): neue Buchungen,
 * Zusammenführungen, Zuordnungen zu Auszügen, gelöschte Buchungen von Hand und die Salden der Auszüge. Ein
 * eingegebener Saldo, den ein Saldo aus einem Auszug am selben Tag oder später ersetzt, fällt weg (KS-12). Läuft in der
 * Transaktion des Aufrufers, der das Konto gesperrt hat und danach den Buchungsstand erhöht.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class Buchungsuebernahme {

	private final BuchungRepository buchungen;

	private final SaldoRepository salden;

	Buchungsuebernahme(BuchungRepository buchungen, SaldoRepository salden) {
		this.buchungen = buchungen;
		this.salden = salden;
	}

	/**
	 * @param bankkontoId ein Konto des aktuellen Haushalts, das der Nutzer bearbeiten darf, mit gesperrter Zeile
	 * @throws IllegalStateException wenn eine Buchung fehlt oder nicht passt: Dann hat sich das Konto seit der Vorschau
	 *         geändert, was der gesperrte Buchungsstand ausschließt
	 */
	public void uebernehmen(UUID bankkontoId, Importbuchungen importbuchungen) {
		Set<UUID> ids = Stream.of(importbuchungen.loeschen().stream(),
						importbuchungen.zusammenfuehrungen().stream().map(Importbuchungen.Zusammenfuehrung::buchung),
						importbuchungen.zuordnungen().stream().map(Importbuchungen.Zuordnung::buchung))
				.flatMap(Function.identity())
				.collect(Collectors.toSet());
		Map<UUID, Buchung> bestand = ids.isEmpty() ? Map.of()
				: buchungen.findByBankkontoIdAndIdIn(bankkontoId, ids).stream()
						.collect(Collectors.toMap(Buchung::getId, Function.identity()));
		for (UUID id : importbuchungen.loeschen()) {
			Buchung buchung = buchung(bestand, id);
			if (buchung.getHerkunft() != Buchungsherkunft.VON_HAND) {
				throw new IllegalStateException("Booking %s is from a statement.".formatted(id));
			}
			buchungen.delete(buchung);
		}
		importbuchungen.zusammenfuehrungen().forEach(zusammenfuehrung -> buchung(bestand, zusammenfuehrung.buchung())
				.zusammenfuehren(zusammenfuehrung.ausAuszug(), zusammenfuehrung.kontoauszug()));
		importbuchungen.zuordnungen().forEach(zuordnung -> buchung(bestand, zuordnung.buchung())
				.kontoauszugHinzufuegen(zuordnung.kontoauszug()));
		for (Importbuchungen.Neu neu : importbuchungen.neue()) {
			List<UUID> auszuege = neu.kontoauszuege().stream().sorted().toList();
			Buchung buchung = Buchung.ausAuszug(bankkontoId, neu.buchung(), auszuege.getFirst());
			auszuege.forEach(buchung::kontoauszugHinzufuegen);
			buchungen.save(buchung);
		}
		for (Importbuchungen.Auszugssalden auszug : importbuchungen.auszuege()) {
			if (auszug.anfangssaldo() != null) {
				salden.save(Saldo.ausAuszug(bankkontoId, auszug.kontoauszug(), Saldoart.ANFANGSSALDO,
						auszug.von().minusDays(1), auszug.anfangssaldo(), Saldoquelle.AUSZUG));
			}
			if (auszug.endsaldo() != null) {
				salden.save(Saldo.ausAuszug(bankkontoId, auszug.kontoauszug(), Saldoart.ENDSALDO, auszug.bis(),
						auszug.endsaldo(), auszug.endsaldoEingegeben() ? Saldoquelle.EINGABE : Saldoquelle.AUSZUG));
			}
		}
		ersetzteEingabenLoeschen(bankkontoId);
	}

	/** KS-12: Ein Saldo aus einem Auszug ersetzt jeden eingegebenen am selben Tag oder davor. */
	private void ersetzteEingabenLoeschen(UUID bankkontoId) {
		List<Saldo> alle = salden.findByBankkontoId(bankkontoId);
		Optional<LocalDate> letzterAusAuszug = alle.stream()
				.filter(saldo -> !saldo.isEingegeben())
				.map(Saldo::getDatum)
				.max(LocalDate::compareTo);
		if (letzterAusAuszug.isEmpty()) {
			return;
		}
		Set<Saldo> ersetzt = new HashSet<>();
		alle.stream()
				.filter(Saldo::isEingegeben)
				.filter(saldo -> !saldo.getDatum().isAfter(letzterAusAuszug.get()))
				.forEach(ersetzt::add);
		ersetzt.forEach(salden::delete);
	}

	private static Buchung buchung(Map<UUID, Buchung> bestand, UUID id) {
		Buchung buchung = bestand.get(id);
		if (buchung == null) {
			throw new IllegalStateException("Booking %s is missing.".formatted(id));
		}
		return buchung;
	}

}
