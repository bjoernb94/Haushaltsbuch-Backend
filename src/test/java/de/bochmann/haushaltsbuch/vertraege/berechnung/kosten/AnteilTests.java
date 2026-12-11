package de.bochmann.haushaltsbuch.vertraege.berechnung.kosten;

import de.bochmann.haushaltsbuch.shared.geld.Geld;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static de.bochmann.haushaltsbuch.shared.geld.GeldTestwerte.geld;
import static org.assertj.core.api.Assertions.assertThat;

class AnteilTests {

	@Test
	void ohneAngabeGanz() {
		assertThat(Anteil.aus(null)).isEqualTo(Anteil.GANZ);
		assertThat(Anteil.GANZ.geteilt()).isFalse();
		assertThat(Anteil.aus(new BigDecimal("100.0")).geteilt()).isFalse();
		assertThat(Anteil.aus(new BigDecimal("99.9")).geteilt()).isTrue();
	}

	@Test
	void rechnetUngerundet() {
		assertThat(Anteil.aus(new BigDecimal("33.3")).von(geld("10.01"))).isEqualByComparingTo("3.33333");
		assertThat(Anteil.aus(new BigDecimal("50")).von(geld("10.01"))).isEqualByComparingTo("5.005");
		assertThat(Geld.gerundet(Anteil.GANZ.von(geld("10.01")), 2)).isEqualTo(geld("10.01"));
	}

}
