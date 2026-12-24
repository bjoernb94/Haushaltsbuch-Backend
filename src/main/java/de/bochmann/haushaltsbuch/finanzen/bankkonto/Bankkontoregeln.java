package de.bochmann.haushaltsbuch.finanzen.bankkonto;

import de.bochmann.haushaltsbuch.shared.fehler.Verstoss;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Die Aggregatregeln des Bankkontos (ADR 0024): Regeln über mehrere Felder, Spring-frei, ohne „heute“ und ohne
 * Datenbank. Was den Bankkatalog oder die anderen Konten des Haushalts braucht (Bank bekannt, IBAN passt zur Bank,
 * IBAN frei), prüft {@code BankkontoService}. Codes und Parameter: {@code docs/api/finanzen.md}.
 */
final class Bankkontoregeln {

	static final String GENAU_EINE_BANK = "GenauEineBank";

	static final String KEIN_ZINSSATZ_BEIM_GIROKONTO = "KeinZinssatzBeimGirokonto";

	private Bankkontoregeln() {
	}

	static List<Verstoss> pruefe(@Nullable String bankSchluessel, @Nullable String bankName,
			@Nullable Kontotyp kontotyp, @Nullable BigDecimal zinssatz) {
		List<Verstoss> verstoesse = new ArrayList<>();
		if ((bankSchluessel == null) == (bankName == null)) {
			verstoesse.add(new Verstoss("bankSchluessel", GENAU_EINE_BANK));
		}
		if (kontotyp == Kontotyp.GIROKONTO && zinssatz != null) {
			verstoesse.add(new Verstoss("zinssatz", KEIN_ZINSSATZ_BEIM_GIROKONTO));
		}
		return verstoesse;
	}

}
