package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

/**
 * Liest den {@link HaushaltStand} per JDBC statt über {@link HaushaltRepository}, weil Hibernate den Haushalt beim
 * Öffnen einer Session erfragt. Merkt sich nichts; das macht {@link HaushaltStandAbfrage}.
 */
@Component
class HaushaltStandLeser {

	private final JdbcClient jdbcClient;

	HaushaltStandLeser(JdbcClient jdbcClient) {
		this.jdbcClient = jdbcClient;
	}

	/**
	 * Haushalt, Währung und Komponenten in einer Abfrage: eine Zeile je Komponente.
	 *
	 * @return leer, wenn der Nutzer keinem Haushalt angehört
	 */
	Optional<HaushaltStand> lesen(UUID nutzerId) {
		var zeilen = jdbcClient.sql("""
						SELECT h.id, h.waehrung, k.komponente
						FROM haushalt_mitglied m
						JOIN haushalt h ON h.id = m.haushalt_id
						LEFT JOIN haushalt_komponente k ON k.haushalt_id = h.id
						WHERE m.nutzer_id = ?""")
				.param(nutzerId)
				.query((rs, nr) -> new Zeile(rs.getObject("id", UUID.class), Waehrung.valueOf(rs.getString("waehrung")),
						Optional.ofNullable(rs.getString("komponente")).map(Komponente::valueOf)))
				.list();
		if (zeilen.isEmpty()) {
			return Optional.empty();
		}
		var komponenten = EnumSet.noneOf(Komponente.class);
		zeilen.forEach(zeile -> zeile.komponente().ifPresent(komponenten::add));
		Zeile erste = zeilen.getFirst();
		return Optional.of(new HaushaltStand(erste.id(), erste.waehrung(), komponenten));
	}

	/** @return die Währung des Haushalts, leer wenn es ihn nicht gibt */
	Optional<Waehrung> waehrungLesen(UUID haushaltId) {
		return jdbcClient.sql("SELECT waehrung FROM haushalt WHERE id = ?")
				.param(haushaltId)
				.query(String.class)
				.optional()
				.map(Waehrung::valueOf);
	}

	private record Zeile(UUID id, Waehrung waehrung, Optional<Komponente> komponente) {

	}

}
