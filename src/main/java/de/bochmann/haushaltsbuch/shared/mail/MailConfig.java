package de.bochmann.haushaltsbuch.shared.mail;

import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.List;

/** Mailversand; der {@link JavaMailSender} kommt von Boot ({@code spring.mail.*} in {@code application.yml}). */
@Configuration(proxyBeanMethods = false)
class MailConfig {

	private static final List<String> ZUGANG = List.of("spring.mail.host", "spring.mail.port", "spring.mail.username",
			"spring.mail.password", "spring.mail.properties.mail.smtp.starttls.required");

	/**
	 * Liest den Zugang schon beim Start: Boot übernähme eine fehlende Variable wörtlich ({@code ${MAIL_HOST}}), und der
	 * Fehler fiele erst bei der ersten Mail auf.
	 */
	@Bean
	Mailversand mailversand(JavaMailSender sender, Environment environment,
			@Value("${haushaltsbuch.mail.absender}") String absender) throws AddressException {
		for (String name : ZUGANG) {
			String wert = environment.getProperty(name);
			if (wert != null) {
				environment.resolveRequiredPlaceholders(wert);
			}
		}
		return new Mailversand(sender, new InternetAddress(absender, true));
	}

}
