package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.converter.Converter;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.core.serializer.support.DeserializingConverter;
import org.springframework.core.serializer.support.SerializingConverter;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

/**
 * Sessions liegen per Spring Session JDBC in der Datenbank (#5, ADR 0002), Schema aus der Flyway-Migration; Timeout
 * {@code server.servlet.session.timeout}, Cookie {@code SESSION}.
 * <p>
 * Die Attribute sind Java-serialisiert. {@code KeycloakSitzung} ist ein Record und übersteht Änderungen, der
 * SecurityContext ({@code OAuth2AuthenticationToken}, {@code DefaultOidcUser}) aber nicht jedes Update von Spring
 * Security. Ein Attribut, das sich nicht mehr lesen lässt, fehlt deshalb einfach: Die Session gilt als nicht
 * angemeldet (401), statt dass jeder Request mit dem alten Cookie 500 liefert.
 * <p>
 * Transaktionen nur über JDBC, nicht über JPA: Hibernate fragt beim Öffnen einer Session den
 * {@code HaushaltTenantResolver}, der den SecurityContext und damit wieder die HTTP-Session lädt (Endlosschleife,
 * sobald die Session im Request beendet wurde).
 */
@Configuration(proxyBeanMethods = false)
class SitzungsspeicherConfig {

	private static final Logger log = LoggerFactory.getLogger(SitzungsspeicherConfig.class);

	/**
	 * Name, unter dem Spring Session JDBC seine Transaktionen sucht. Kein Kandidat für andere Injektionen, sonst
	 * ersetzte er Boots {@code TransactionTemplate} (JPA).
	 */
	@Bean(defaultCandidate = false)
	TransactionOperations springSessionTransactionOperations(DataSource dataSource) {
		var transaktion = new TransactionTemplate(new JdbcTransactionManager(dataSource));
		transaktion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		return transaktion;
	}

	/** Name, unter dem Spring Session JDBC den {@link ConversionService} für die Attribute sucht. */
	@Bean
	ConversionService springSessionConversionService() {
		var deserialisieren = new DeserializingConverter(SitzungsspeicherConfig.class.getClassLoader());
		var conversionService = new GenericConversionService();
		conversionService.addConverter(Object.class, byte[].class, new SerializingConverter());
		conversionService.addConverter(byte[].class, Object.class,
				(Converter<byte[], @Nullable Object>) bytes -> nachsichtig(deserialisieren, bytes));
		return conversionService;
	}

	private static @Nullable Object nachsichtig(DeserializingConverter deserialisieren, byte[] bytes) {
		try {
			return deserialisieren.convert(bytes);
		}
		catch (RuntimeException e) {
			// Die Meldung nennt nur Klasse und serialVersionUID, keine Inhalte der Session.
			log.warn("Session-Attribut nicht lesbar, Session gilt als abgemeldet: {}",
					NestedExceptionUtils.getMostSpecificCause(e).toString());
			return null;
		}
	}

}
