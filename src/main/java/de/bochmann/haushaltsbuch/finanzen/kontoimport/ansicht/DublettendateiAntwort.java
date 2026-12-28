package de.bochmann.haushaltsbuch.finanzen.kontoimport.ansicht;

import de.bochmann.haushaltsbuch.finanzen.kontoimport.Dateiauswahl;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.KontoimportDatei;
import de.bochmann.haushaltsbuch.finanzen.kontoimport.vorschau.Vorschau;

import java.util.List;
import java.util.UUID;

/**
 * Eine Datei mit Dubletten unter „Mögliche Dubletten“, ohne die einzelnen ({@link KontoimportDublettenAntwort}).
 * Bedeutung der Felder: {@code docs/api/finanzen.md}, Abschnitt „Dubletten“.
 */
public record DublettendateiAntwort(
		UUID id,
		String name,
		int buchungen,
		int dubletten,
		Dateiauswahl auswahl,
		boolean nurDubletten,
		boolean einzelnGewaehlt,
		List<DubletteneinzelauswahlAntwort> einzeln) {

	public DublettendateiAntwort {
		einzeln = List.copyOf(einzeln);
	}

	static DublettendateiAntwort aus(Vorschau.Dateidubletten dubletten, KontoimportDatei datei) {
		return new DublettendateiAntwort(datei.getId(), datei.getName(), dubletten.buchungen(), dubletten.dubletten(),
				dubletten.auswahl(), dubletten.nurDubletten(), dubletten.einzelnGewaehlt(), dubletten.einzeln().stream()
				.map(einzeln -> new DubletteneinzelauswahlAntwort(einzeln.position(), einzeln.auswahl()))
				.toList());
	}

}
