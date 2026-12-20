package de.bochmann.haushaltsbuch.shared.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;

/**
 * Verschickt Mails als reinen Text über den SMTP-Server aus {@code spring.mail.*}. Wartet auf den Mailserver, höchstens
 * so lange wie die Timeouts dort; deshalb nicht in einer Transaktion aufrufen. Wiederholen ist Sache des Aufrufers.
 */
public class Mailversand {

	private final JavaMailSender sender;

	private final InternetAddress absender;

	private final Mailvorlagen vorlagen = new Mailvorlagen();

	Mailversand(JavaMailSender sender, InternetAddress absender) {
		this.sender = sender;
		this.absender = absender;
	}

	/**
	 * Kehrt zurück, sobald der Mailserver die Mail angenommen hat; ob sie ankommt, ist damit nicht gesagt.
	 *
	 * @throws MailNichtVersendetException Mailserver nicht erreichbar oder Mail abgelehnt, auch bei ungültiger Adresse
	 */
	public void senden(Mail mail) {
		Mailvorlagen.Inhalt inhalt = vorlagen.fuellen(mail.vorlage(), mail.sprache(), mail.werte());
		try {
			sender.send(nachricht(mail, inhalt));
		}
		catch (MessagingException | MailException e) {
			throw MailNichtVersendetException.wegen(e);
		}
	}

	private MimeMessage nachricht(Mail mail, Mailvorlagen.Inhalt inhalt) throws MessagingException {
		MimeMessage nachricht = sender.createMimeMessage();
		MimeMessageHelper helfer = new MimeMessageHelper(nachricht, !mail.anhaenge().isEmpty(),
				StandardCharsets.UTF_8.name());
		helfer.setFrom(absender);
		helfer.setTo(mail.empfaenger());
		helfer.setSubject(inhalt.betreff());
		helfer.setText(inhalt.text());
		for (Anhang anhang : mail.anhaenge()) {
			helfer.addAttachment(anhang.dateiname(), new ByteArrayResource(anhang.inhalt()), anhang.typ());
		}
		return nachricht;
	}

}
