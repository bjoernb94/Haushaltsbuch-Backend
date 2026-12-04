package de.bochmann.haushaltsbuch.shared.fehler;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * Ein Verstoß gegen eine Regel, in der Antwort ein Eintrag in {@code felder} (Schema {@code Feldfehler}). Gleich, ob
 * ihn Bean Validation, eine Prüfung im Service oder eine Aggregatregel ({@code FachEntity#regelverstoesse}) meldet.
 *
 * @param feld Pfad des Feldes wie in der Anfrage, z.&nbsp;B. {@code laufzeitende} oder {@code preise[2].gueltigAb};
 *        {@code null} bei Regeln ohne Feld
 * @param code Name der Regel in PascalCase, z.&nbsp;B. {@code NotNull} oder {@code LaufzeitendeNachBeginn}
 * @param parameter Werte, die die SPA für ihren Text braucht (Grenze, Datum …), nach Namen sortiert
 */
public record Verstoss(@Nullable String feld, String code, Map<String, Object> parameter) {

	public Verstoss {
		parameter = Collections.unmodifiableMap(new TreeMap<>(parameter));
	}

	public Verstoss(@Nullable String feld, String code) {
		this(feld, code, Map.of());
	}

	/** Pfad zu einem Feld eines Listeneintrags, z.&nbsp;B. {@code pfad("preise", 2, "gueltigAb")} → {@code preise[2].gueltigAb}. */
	public static String pfad(String liste, int index, String feld) {
		return "%s[%d].%s".formatted(liste, index, feld);
	}

}
