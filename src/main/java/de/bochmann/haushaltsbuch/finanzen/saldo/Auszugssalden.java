package de.bochmann.haushaltsbuch.finanzen.saldo;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Die Salden eines Kontoauszugs bei der Übernahme eines Imports ({@link Kontosalden#auszuegeUebernehmen}), so wie die
 * Vorschau sie berechnet hat.
 *
 * @param kontoauszug ID des {@code kontoauszug}
 * @param von erster Tag; der Anfangssaldo gilt am Tag davor
 * @param bis letzter Tag, an dem der Endsaldo gilt
 * @param endsaldoEingegeben ob der Nutzer den Endsaldo eingegeben hat (KS-3, KS-13)
 */
public record Auszugssalden(UUID kontoauszug, LocalDate von, LocalDate bis, @Nullable BigDecimal anfangssaldo,
		@Nullable BigDecimal endsaldo, boolean endsaldoEingegeben) {

	public Auszugssalden {
		Objects.requireNonNull(kontoauszug, "kontoauszug");
		Objects.requireNonNull(von, "von");
		Objects.requireNonNull(bis, "bis");
		if (endsaldoEingegeben && endsaldo == null) {
			throw new IllegalArgumentException("An entered closing balance needs an amount.");
		}
	}

}
