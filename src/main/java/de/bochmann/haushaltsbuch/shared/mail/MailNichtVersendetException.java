package de.bochmann.haushaltsbuch.shared.mail;

import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.smtp.SMTPSenderFailedException;
import org.springframework.mail.MailSendException;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Eine Mail ließ sich nicht verschicken. Meldungen des Mailservers enthalten oft die Adresse des Empfängers; deshalb
 * nennt diese Exception nur die Typen der Ursachen und den SMTP-Code und hat bewusst keine {@code cause}, deren
 * Meldung sonst mit dem Stacktrace im Log stünde (docs/entwicklung.md, Logs).
 */
public class MailNichtVersendetException extends RuntimeException {

	private MailNichtVersendetException(Set<String> ursachen) {
		super("Mail could not be sent: " + String.join(", ", ursachen));
	}

	static MailNichtVersendetException wegen(Exception fehler) {
		Set<String> ursachen = new LinkedHashSet<>();
		sammeln(fehler, ursachen);
		return new MailNichtVersendetException(ursachen);
	}

	private static void sammeln(Throwable fehler, Set<String> ursachen) {
		for (Throwable ursache = fehler; ursache != null; ursache = ursache.getCause()) {
			ursachen.add(ursache.getClass().getSimpleName() + smtpCode(ursache));
			if (ursache instanceof MailSendException senden) {
				// Fehler einzelner Mails stehen hier und nicht in der cause.
				for (Exception einzeln : senden.getMessageExceptions()) {
					sammeln(einzeln, ursachen);
				}
			}
		}
	}

	private static String smtpCode(Throwable fehler) {
		return switch (fehler) {
			case SMTPSendFailedException senden -> " " + senden.getReturnCode();
			case SMTPAddressFailedException empfaenger -> " " + empfaenger.getReturnCode();
			case SMTPSenderFailedException absender -> " " + absender.getReturnCode();
			default -> "";
		};
	}

}
