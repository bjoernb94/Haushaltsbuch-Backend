package de.bochmann.haushaltsbuch.finanzen.kontoimport.auszug;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Zeitraum und Salden eines Auszugs ohne seine Buchungen ({@link KontoauszugRepository#findSalden}). */
record Auszugssalden(String datei, LocalDate von, LocalDate bis, @Nullable BigDecimal anfangssaldo,
		@Nullable BigDecimal endsaldo) {
}
