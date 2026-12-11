package de.bochmann.haushaltsbuch.shared.wechselkurse;

import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCache;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Heute ist, wenn nicht anders gestellt, Mittwoch, 9.&nbsp;Dezember 2026, 12 Uhr: Die Kurse des Tages kommen erst um
 * 16 Uhr, der neueste ist vom Dienstag.
 */
class WechselkurseTests {

	private final VerstellbareUhr uhr = new VerstellbareUhr("2026-12-09T12:00");

	private final KursquelleAttrappe ezb = new KursquelleAttrappe()
			.kurs("USD", "2026-10-30", "1.04")
			.kurs("USD", "2026-11-30", "1.06")
			.kurs("USD", "2026-12-04", "1.08")
			.kurs("USD", "2026-12-08", "1.10")
			.kurs("GBP", "2026-12-04", "0.86")
			.kurs("GBP", "2026-12-08", "0.88");

	private Wechselkurse wechselkurse;

	@BeforeEach
	void setUp() {
		wechselkurse = new Wechselkurse(ezb, new ConcurrentMapCache("test"), uhr,
				new Veroeffentlichung(LocalTime.of(16, 0)), Duration.ofMinutes(30), Duration.ofMinutes(5));
	}

	private Optional<Kurs> kurs(String quelle, String ziel, String tag) {
		return wechselkurse.kurs(Waehrung.valueOf(quelle), Waehrung.valueOf(ziel), LocalDate.parse(tag));
	}

	private static Kurs kurs(String tag, String wert) {
		return new Kurs(LocalDate.parse(tag), new BigDecimal(wert));
	}

	@Nested
	class Umrechnung {

		@Test
		void euroInFremdwaehrungIstDerReferenzkurs() {
			assertThat(kurs("EUR", "USD", "2026-12-08")).contains(kurs("2026-12-08", "1.10"));
		}

		@Test
		void fremdwaehrungInEuroIstDerKehrwert() {
			assertThat(kurs("USD", "EUR", "2026-12-08"))
					.contains(new Kurs(LocalDate.parse("2026-12-08"),
							BigDecimal.ONE.divide(new BigDecimal("1.10"), Kursreihe.GENAUIGKEIT)));
		}

		@Test
		void kreuzkursLaeuftUeberEuro() {
			assertThat(kurs("USD", "GBP", "2026-12-08"))
					.contains(new Kurs(LocalDate.parse("2026-12-08"),
							new BigDecimal("0.88").divide(new BigDecimal("1.10"), Kursreihe.GENAUIGKEIT)));
		}

		@Test
		void kreuzkursNenntDenAelterenTag() {
			ezb.kurs("USD", "2026-12-07", "1.09");

			assertThat(kurs("USD", "GBP", "2026-12-07")).get().extracting(Kurs::datum)
					.isEqualTo(LocalDate.parse("2026-12-04"));
		}

		@Test
		void gleicheWaehrungOhneAbfrage() {
			assertThat(wechselkurse.kurs(Waehrung.EUR, Waehrung.EUR, LocalDate.parse("2026-12-08")))
					.contains(kurs("2026-12-08", "1"));
			assertThat(ezb.anfragen).isEmpty();
		}

		@Test
		void rechnetUngerundetUm() {
			assertThat(kurs("2026-12-08", "1.10").umgerechnet(new BigDecimal("10.05")))
					.isEqualByComparingTo("11.055");
		}

	}

	@Nested
	class LetzterKursDavor {

		@Test
		void amWochenendeGiltFreitag() {
			assertThat(kurs("EUR", "USD", "2026-12-06")).contains(kurs("2026-12-04", "1.08"));
		}

		@Test
		void amMonatsanfangGiltDerVormonat() {
			assertThat(kurs("EUR", "USD", "2026-11-01")).contains(kurs("2026-10-30", "1.04"));
			assertThat(ezb.anfragen).containsExactly("2026-10-01..2026-11-30");
		}

		@Test
		void inDerZukunftGiltDerNeuesteOhneKuenftigeMonate() {
			assertThat(kurs("EUR", "USD", "2027-03-01")).contains(kurs("2026-12-08", "1.10"));
			assertThat(ezb.anfragen).containsExactly("2026-11-01..2026-12-31");
		}

		@Test
		void ohneKursImVormonatLeer() {
			assertThat(kurs("EUR", "USD", "2026-10-15")).isEmpty();
		}

		/** Die Quelle führt für CHF keine Kurse. */
		@Test
		void waehrungOhneKurseLeer() {
			assertThat(kurs("EUR", "CHF", "2026-12-08")).isEmpty();
			assertThat(kurs("CHF", "USD", "2026-12-08")).isEmpty();
		}

		@Test
		void vorDenKursenDerEzbLeerOhneAbfrage() {
			assertThat(kurs("EUR", "USD", "1998-06-01")).isEmpty();
			assertThat(ezb.anfragen).isEmpty();
		}

		@Test
		void ersterMonatDerEzbOhneVormonat() {
			wechselkurse.kurs(Waehrung.EUR, Waehrung.USD, LocalDate.parse("1999-01-15"));

			assertThat(ezb.anfragen).containsExactly("1999-01-01..1999-01-31");
		}

	}

	@Nested
	class Zeitraum {

		@Test
		void ladenEinJahrInEinerAnfrage() {
			Kursreihe reihe = wechselkurse.kurse(Waehrung.EUR, Waehrung.USD, LocalDate.parse("2026-01-01"),
					LocalDate.parse("2026-12-31"));

			assertThat(ezb.anfragen).containsExactly("2025-12-01..2026-12-31");
			assertThat(reihe.am(LocalDate.parse("2026-11-15"))).contains(kurs("2026-10-30", "1.04"));
			assertThat(reihe.am(LocalDate.parse("2026-12-31"))).contains(kurs("2026-12-08", "1.10"));
		}

		@Test
		void laedtNurFehlendeMonate() {
			kurs("EUR", "USD", "2026-11-15");
			ezb.anfragen.clear();

			wechselkurse.kurse(Waehrung.EUR, Waehrung.USD, LocalDate.parse("2026-08-01"), LocalDate.parse("2026-11-30"));

			assertThat(ezb.anfragen).containsExactly("2026-07-01..2026-09-30");
		}

		@Test
		void tagAusserhalbDesZeitraumsIstEinFehler() {
			Kursreihe reihe = wechselkurse.kurse(Waehrung.EUR, Waehrung.USD, LocalDate.parse("2026-12-01"),
					LocalDate.parse("2026-12-08"));

			assertThatThrownBy(() -> reihe.am(LocalDate.parse("2026-12-09")))
					.isInstanceOf(IllegalArgumentException.class);
		}

		@Test
		void endeVorAnfangIstEinFehler() {
			assertThatThrownBy(() -> wechselkurse.kurse(Waehrung.EUR, Waehrung.USD, LocalDate.parse("2026-12-08"),
					LocalDate.parse("2026-12-01")))
					.isInstanceOf(IllegalArgumentException.class);
		}

	}

	@Nested
	class Cache {

		@Test
		void abgeschlossenerMonatWirdNichtErneutGeladen() {
			kurs("EUR", "USD", "2026-11-15");
			uhr.stellen("2026-12-20T18:00");
			kurs("EUR", "USD", "2026-11-20");

			assertThat(ezb.anfragen).containsExactly("2026-10-01..2026-11-30");
		}

		@Test
		void monatDerImLaufGeladenWurdeWirdNachSeinemEndeNeuGeladen() {
			kurs("EUR", "USD", "2026-12-08");
			ezb.anfragen.clear();
			uhr.stellen("2027-01-05T12:00");

			kurs("EUR", "USD", "2026-12-15");

			assertThat(ezb.anfragen).containsExactly("2026-12-01..2026-12-31");
		}

		@Test
		void laufenderMonatGiltBisZurNaechstenVeroeffentlichung() {
			kurs("EUR", "USD", "2026-12-09");
			uhr.stellen("2026-12-09T15:59");
			kurs("EUR", "USD", "2026-12-09");
			assertThat(ezb.anfragen).hasSize(1);

			ezb.kurs("USD", "2026-12-09", "1.11");
			uhr.stellen("2026-12-09T16:00");

			assertThat(kurs("EUR", "USD", "2026-12-09")).contains(kurs("2026-12-09", "1.11"));
			assertThat(ezb.anfragen).containsExactly("2026-11-01..2026-12-31", "2026-12-01..2026-12-31");

			uhr.stellen("2026-12-10T15:00");
			kurs("EUR", "USD", "2026-12-09");
			assertThat(ezb.anfragen).hasSize(2);
		}

		@Test
		void fehlenderTagWirdNachDerWartezeitErneutVersucht() {
			uhr.stellen("2026-12-09T16:00");
			assertThat(kurs("EUR", "USD", "2026-12-09")).contains(kurs("2026-12-08", "1.10"));

			uhr.stellen("2026-12-09T16:29");
			kurs("EUR", "USD", "2026-12-09");
			assertThat(ezb.anfragen).hasSize(1);

			ezb.kurs("USD", "2026-12-09", "1.11");
			uhr.stellen("2026-12-09T16:30");
			assertThat(kurs("EUR", "USD", "2026-12-09")).contains(kurs("2026-12-09", "1.11"));
			assertThat(ezb.anfragen).hasSize(2);
		}

		@Test
		void fehlenderTagIstNachSeinemEndeEinFeiertag() {
			uhr.stellen("2026-12-09T16:00");
			kurs("EUR", "USD", "2026-12-09");
			uhr.stellen("2026-12-10T09:00");
			kurs("EUR", "USD", "2026-12-09");
			assertThat(ezb.anfragen).hasSize(2);

			uhr.stellen("2026-12-10T15:00");
			kurs("EUR", "USD", "2026-12-09");
			assertThat(ezb.anfragen).hasSize(2);
		}

	}

	@Nested
	class Fehler {

		@Test
		void ohneCacheLeerUndDannEinePauseLang() {
			ezb.faellt = true;
			assertThat(kurs("EUR", "USD", "2026-12-08")).isEmpty();

			ezb.faellt = false;
			uhr.stellen("2026-12-09T12:04");
			assertThat(kurs("EUR", "USD", "2026-12-08")).isEmpty();
			assertThat(ezb.anfragen).hasSize(1);

			uhr.stellen("2026-12-09T12:05");
			assertThat(kurs("EUR", "USD", "2026-12-08")).contains(kurs("2026-12-08", "1.10"));
			assertThat(ezb.anfragen).hasSize(2);
		}

		@Test
		void veralteterCacheWirdWeiterGenutzt() {
			kurs("EUR", "USD", "2026-12-08");
			ezb.faellt = true;
			uhr.stellen("2026-12-09T16:00");

			assertThat(kurs("EUR", "USD", "2026-12-09")).contains(kurs("2026-12-08", "1.10"));
			assertThat(ezb.anfragen).hasSize(2);
		}

		@Test
		void ohneKursFuerEinzelneMonateRestTrotzdem() {
			kurs("EUR", "USD", "2026-12-08");
			ezb.faellt = true;

			Kursreihe reihe = wechselkurse.kurse(Waehrung.EUR, Waehrung.USD, LocalDate.parse("2026-06-01"),
					LocalDate.parse("2026-12-08"));

			assertThat(reihe.am(LocalDate.parse("2026-06-15"))).isEmpty();
			assertThat(reihe.am(LocalDate.parse("2026-12-08"))).contains(kurs("2026-12-08", "1.10"));
		}

	}

}
