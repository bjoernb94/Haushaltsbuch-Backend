package de.bochmann.haushaltsbuch.haushalt;

import java.util.UUID;

/**
 * Ein Haushalt wurde angelegt. Fachmodule richten darauf ein, was jeder Haushalt von Anfang an hat (z.&nbsp;B. den
 * Kategorienkatalog).
 * <p>
 * Wird synchron in der Transaktion des Anlegens veröffentlicht (ADR 0028). Die Session dieser Transaktion kennt den
 * neuen Haushalt noch nicht als {@code @TenantId}: Listener schreiben deshalb mit ausdrücklicher {@code haushalt_id}
 * (JDBC), nicht über eine {@code FachEntity}.
 *
 * @param haushaltId der neue Haushalt
 */
public record HaushaltAngelegt(UUID haushaltId) {

}
