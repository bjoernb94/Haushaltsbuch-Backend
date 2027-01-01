package de.bochmann.haushaltsbuch.kategorien;

import de.bochmann.haushaltsbuch.haushalt.HaushaltAngelegt;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Gibt jedem neuen Haushalt eine eigene Kopie der Standardkategorien ({@link KategorieSchluessel}), mit eigenen IDs.
 * Synchron in der Transaktion des Anlegens (ADR 0028): Scheitert es, gibt es auch den Haushalt nicht.
 * <p>
 * Per JDBC mit ausdrücklicher {@code haushalt_id}, nicht über {@link Kategorie}: Die Session dieser Transaktion wurde
 * geöffnet, als es den Haushalt noch nicht gab, ihr {@code @TenantId} ist also nicht der neue Haushalt.
 * {@code angelegt_von} bleibt leer, die Kategorien legt die Anwendung an, nicht der Nutzer.
 */
@Component
class KatalogAnlage {

	private final JdbcClient jdbc;

	private final Clock clock;

	KatalogAnlage(JdbcClient jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@EventListener
	void haushaltAngelegt(HaushaltAngelegt ereignis) {
		Timestamp jetzt = Timestamp.from(Instant.now(clock));
		for (KategorieSchluessel schluessel : KategorieSchluessel.values()) {
			jdbc.sql("""
							INSERT INTO kategorie (id, haushalt_id, version, angelegt_am, geaendert_am, schluessel, art,
							    fuer_buchungen, fuer_vertraege, farbe, ausgeblendet)
							VALUES (?, ?, 0, ?, ?, ?, ?, ?, ?, ?, false)""")
					.params(UUID.randomUUID(), ereignis.haushaltId(), jetzt, jetzt, schluessel.name(),
							schluessel.art().name(), schluessel.fuerBuchungen(), schluessel.fuerVertraege(),
							schluessel.farbe().name())
					.update();
		}
	}

}
