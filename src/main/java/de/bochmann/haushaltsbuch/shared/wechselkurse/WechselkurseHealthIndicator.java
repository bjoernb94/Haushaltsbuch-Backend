package de.bochmann.haushaltsbuch.shared.wechselkurse;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * Health-Indikator {@code ezb}: Stand der Wechselkurse für die Health-Gruppe {@code wechselkurse} (Anzeige unter
 * Einstellungen in der SPA), bewusst nicht in {@code systemstatus}: Ohne EZB funktioniert alles außer der Umrechnung.
 * Fragt die EZB nie selbst ab, sondern meldet das Ergebnis der letzten Abfrage:
 * <ul>
 *   <li>{@code UNKNOWN}: seit dem Start noch nichts abgerufen (die Kurse werden erst bei Bedarf geladen),</li>
 *   <li>{@code UP}: der letzte Abruf hat geklappt,</li>
 *   <li>{@code DOWN}: der letzte Abruf ist gescheitert; vorhandene Kurse werden weiter genutzt.</li>
 * </ul>
 * Details, soweit bekannt: {@code letzterErfolg}, {@code letzterFehler} (Zeitstempel) und {@code neuesterKurs}
 * (Tag des neuesten geladenen Kurses).
 */
class WechselkurseHealthIndicator implements HealthIndicator {

	private final Wechselkurse wechselkurse;

	WechselkurseHealthIndicator(Wechselkurse wechselkurse) {
		this.wechselkurse = wechselkurse;
	}

	@Override
	public Health health() {
		Wechselkurse.Stand stand = wechselkurse.stand();
		Health.Builder health;
		if (stand.letzterFehler() == null) {
			health = stand.letzterErfolg() == null ? Health.unknown() : Health.up();
		}
		else {
			health = stand.letzterErfolg() == null || stand.letzterFehler().isAfter(stand.letzterErfolg())
					? Health.down() : Health.up();
		}
		if (stand.letzterErfolg() != null) {
			health.withDetail("letzterErfolg", stand.letzterErfolg().toString());
		}
		if (stand.letzterFehler() != null) {
			health.withDetail("letzterFehler", stand.letzterFehler().toString());
		}
		if (stand.neuesterKurs() != null) {
			health.withDetail("neuesterKurs", stand.neuesterKurs().toString());
		}
		return health.build();
	}

}
