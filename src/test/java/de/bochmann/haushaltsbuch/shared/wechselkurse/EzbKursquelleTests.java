package de.bochmann.haushaltsbuch.shared.wechselkurse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EzbKursquelleTests {

	private static final String EXR = "http://ezb.test/service/data/EXR";

	private static final String ANFRAGE = EXR + "/D.USD+GBP+CHF+DKK+SEK+NOK+PLN+CZK+HUF+RON+ISK+TRY.EUR.SP00.A"
			+ "?format=csvdata&detail=dataonly&startPeriod=2025-12-22&endPeriod=2026-01-05";

	private static final MediaType CSV = MediaType.parseMediaType("text/csv");

	/** Gekürzt aus einer echten Antwort. */
	private static final String ANTWORT = """
			KEY,FREQ,CURRENCY,CURRENCY_DENOM,EXR_TYPE,EXR_SUFFIX,TIME_PERIOD,OBS_VALUE
			EXR.D.GBP.EUR.SP00.A,D,GBP,EUR,SP00,A,2025-12-24,0.8729
			EXR.D.GBP.EUR.SP00.A,D,GBP,EUR,SP00,A,2025-12-29,0.8726
			EXR.D.ISK.EUR.SP00.A,D,ISK,EUR,SP00,A,2025-12-24,148
			EXR.D.USD.EUR.SP00.A,D,USD,EUR,SP00,A,2025-12-24,1.1787
			""";

	private MockRestServiceServer server;

	private EzbKursquelle quelle;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl(EXR);
		server = MockRestServiceServer.bindTo(builder).build();
		quelle = new EzbKursquelle(builder.build());
	}

	private void laden() {
		quelle.laden(LocalDate.parse("2025-12-22"), LocalDate.parse("2026-01-05"));
	}

	@Test
	void laedtAlleWaehrungenInEinerAnfrage() {
		server.expect(requestTo(ANFRAGE)).andRespond(withSuccess(ANTWORT, CSV));

		var kurse = quelle.laden(LocalDate.parse("2025-12-22"), LocalDate.parse("2026-01-05"));

		assertThat(kurse).containsOnlyKeys("GBP", "ISK", "USD");
		assertThat(kurse.get("GBP")).containsExactly(
				entry("2025-12-24", "0.8729"), entry("2025-12-29", "0.8726"));
		assertThat(kurse.get("ISK")).containsExactly(entry("2025-12-24", "148"));
		server.verify();
	}

	@Test
	void leereAntwortOhneKurse() {
		server.expect(requestTo(ANFRAGE)).andRespond(withSuccess("", CSV));

		assertThat(quelle.laden(LocalDate.parse("2025-12-22"), LocalDate.parse("2026-01-05"))).isEmpty();
	}

	@Test
	void nichtGefundenOhneKurse() {
		server.expect(requestTo(ANFRAGE)).andRespond(withStatus(NOT_FOUND));

		assertThat(quelle.laden(LocalDate.parse("2025-12-22"), LocalDate.parse("2026-01-05"))).isEmpty();
	}

	@Test
	void serverfehlerIstEinFehler() {
		server.expect(requestTo(ANFRAGE)).andRespond(withServerError());

		assertThatThrownBy(this::laden).isInstanceOf(RestClientException.class);
	}

	@Test
	void unbekanntesFormatIstEinFehler() {
		server.expect(requestTo(ANFRAGE)).andRespond(withSuccess("<html>Wartung</html>", CSV));

		assertThatThrownBy(this::laden).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void zeilenOhneWertFehlen() {
		var kurse = EzbKursquelle.lesen("""
				CURRENCY,TIME_PERIOD,OBS_VALUE
				USD,2025-12-24,
				USD,2025-12-29,NaN
				USD,2025-12-30,1.17
				""");

		assertThat(kurse.get("USD")).containsExactly(entry("2025-12-30", "1.17"));
	}

	private static java.util.Map.Entry<LocalDate, BigDecimal> entry(String tag, String wert) {
		return java.util.Map.entry(LocalDate.parse(tag), new BigDecimal(wert));
	}

}
