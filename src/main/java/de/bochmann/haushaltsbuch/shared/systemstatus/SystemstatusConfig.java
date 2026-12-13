package de.bochmann.haushaltsbuch.shared.systemstatus;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * Die Stage in {@code /actuator/info}. Den Health-Indikator {@code keycloak} der Gruppe {@code systemstatus} stellt
 * das Modul {@code anmeldung} bereit.
 */
@Configuration(proxyBeanMethods = false)
class SystemstatusConfig {

	/**
	 * Als Bean statt über {@code info.*}, weil der Wert so schon beim Start gelesen wird: Ohne gültige
	 * Stage startet die Instanz nicht, statt ohne Warnstreifen in der SPA zu laufen.
	 */
	@Bean
	InfoContributor stageInfoContributor(@Value("${haushaltsbuch.stage}") Stage stage) {
		return info -> info.withDetail("app", Map.of("stage", stage));
	}

}
