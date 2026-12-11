package de.bochmann.haushaltsbuch.shared.wechselkurse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalTime;

/**
 * Wechselkurse der EZB ({@code haushaltsbuch.wechselkurse.*} in {@code application.yml}) und der Health-Indikator
 * {@code ezb} für die Health-Gruppe {@code wechselkurse}.
 */
@Configuration(proxyBeanMethods = false)
class WechselkurseConfig {

	/**
	 * Der Cache ist ein Spring {@link org.springframework.cache.Cache} ohne Größengrenze: Schlüssel sind Monate, mehr
	 * als die seit 1999 kann es nicht geben, und geladen wird nur, was abgefragt wird.
	 *
	 * @param requestFactory von Boot, mit den Timeouts aus {@code spring.http.clients.*}
	 */
	@Bean
	Wechselkurse wechselkurse(@Value("${haushaltsbuch.wechselkurse.url}") String url,
			@Value("${haushaltsbuch.wechselkurse.veroeffentlichung}") LocalTime veroeffentlichung,
			@Value("${haushaltsbuch.wechselkurse.erneut-versuchen}") Duration erneutVersuchen,
			@Value("${haushaltsbuch.wechselkurse.pause-nach-fehler}") Duration pauseNachFehler,
			ClientHttpRequestFactory requestFactory, Clock clock) {
		RestClient restClient = RestClient.builder().requestFactory(requestFactory).baseUrl(url).build();
		return new Wechselkurse(new EzbKursquelle(restClient), new ConcurrentMapCache("wechselkurse"), clock,
				new Veroeffentlichung(veroeffentlichung), erneutVersuchen, pauseNachFehler);
	}

	@Bean
	HealthIndicator ezbHealthIndicator(Wechselkurse wechselkurse) {
		return new WechselkurseHealthIndicator(wechselkurse);
	}

}
