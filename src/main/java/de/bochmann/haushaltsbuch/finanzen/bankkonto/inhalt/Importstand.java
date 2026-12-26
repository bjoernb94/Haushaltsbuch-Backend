package de.bochmann.haushaltsbuch.finanzen.bankkonto.inhalt;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Die Kontoimporte eines Bankkontos ({@link Importabfrage}).
 *
 * @param offenerImport der noch nicht übernommene Import, höchstens einer je Konto (LE-5)
 * @param importe Importe jeder Art, auch der offene
 */
public record Importstand(@Nullable OffenerImport offenerImport, long importe) {

	/** Ein Konto ohne Importe. */
	public static final Importstand LEER = new Importstand(null, 0);

	/** Der offene Import mit seinem Zustand, z.&nbsp;B. für den Hinweis im Konto (KO-10). */
	public record OffenerImport(UUID id, Importzustand zustand) {
	}

}
