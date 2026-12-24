package de.bochmann.haushaltsbuch.nutzer.export;

import de.bochmann.haushaltsbuch.anmeldung.Identitaetsanbieter;
import de.bochmann.haushaltsbuch.anmeldung.Kontoangaben;
import de.bochmann.haushaltsbuch.nutzer.konto.Nutzer;
import de.bochmann.haushaltsbuch.nutzer.konto.NutzerRepository;
import de.bochmann.haushaltsbuch.shared.export.Beschreibung;
import de.bochmann.haushaltsbuch.shared.export.Exportdatei;
import de.bochmann.haushaltsbuch.shared.export.Exportquelle;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltAbfrage;
import de.bochmann.haushaltsbuch.shared.fachdaten.HaushaltKontext;
import de.bochmann.haushaltsbuch.shared.fachdaten.WechseltHaushalt;
import de.bochmann.haushaltsbuch.shared.mail.Anhang;
import de.bochmann.haushaltsbuch.shared.mail.Mail;
import de.bochmann.haushaltsbuch.shared.mail.Mailversand;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Baut den Export eines Nutzers im Speicher und verschickt ihn. Empfänger und Name kommen jedes Mal frisch aus
 * Keycloak. Gesendet wird erst nach der lesenden Transaktion. Ohne Haushalt enthält der Export nur das Profil.
 */
@Component
@WechseltHaushalt("Der Job läuft ohne Request und liest die Daten des Haushalts, dem der Nutzer angehört.")
class DatenexportVersand {

	private static final String VORLAGE = "datenexport";

	private static final Beschreibung PROFIL = new Beschreibung("dein Konto mit Name, E-Mail-Adresse und Sprache",
			"your account with name, email address and language");

	private final Identitaetsanbieter identitaetsanbieter;

	private final NutzerRepository nutzerRepository;

	private final HaushaltAbfrage haushaltAbfrage;

	private final List<Exportquelle> exportquellen;

	private final Mailversand mailversand;

	private final TransactionTemplate lesen;

	private final Clock clock;

	DatenexportVersand(Identitaetsanbieter identitaetsanbieter, NutzerRepository nutzerRepository,
			HaushaltAbfrage haushaltAbfrage, List<Exportquelle> exportquellen, Mailversand mailversand,
			PlatformTransactionManager transaktionen, Clock clock) {
		this.identitaetsanbieter = identitaetsanbieter;
		this.nutzerRepository = nutzerRepository;
		this.haushaltAbfrage = haushaltAbfrage;
		this.exportquellen = exportquellen;
		this.mailversand = mailversand;
		this.lesen = new TransactionTemplate(transaktionen);
		this.lesen.setReadOnly(true);
		this.clock = clock;
	}

	void verschicken(UUID nutzerId) {
		Kontoangaben konto = identitaetsanbieter.kontoLesen(nutzerId);
		Nutzer nutzer = nutzerRepository.findById(nutzerId)
				.orElseThrow(() -> new IllegalStateException("User " + nutzerId + " no longer exists."));
		List<Exportdatei> dateien = new ArrayList<>();
		dateien.add(profil(nutzer, konto));
		haushaltAbfrage.haushaltVon(nutzerId)
				.ifPresent(haushaltId -> dateien.addAll(haushaltsdaten(haushaltId, nutzerId)));

		Locale sprache = Locale.forLanguageTag(nutzer.getSprache().tag());
		String dateiname = "haushaltsbuch-export-" + LocalDate.now(clock) + ".zip";
		var anhang = new Anhang(dateiname, "application/zip", Exportarchiv.zip(dateien, sprache));
		mailversand.senden(new Mail(konto.email(), VORLAGE, sprache,
				Map.of("vorname", konto.vorname(), "dateiname", dateiname), List.of(anhang)));
	}

	/** Die Transaktion beginnt erst im Kontext des Haushalts, sonst fände Hibernate keine Fachdaten. */
	private List<Exportdatei> haushaltsdaten(UUID haushaltId, UUID nutzerId) {
		return HaushaltKontext.fuer(haushaltId, () -> lesen.execute(status -> exportquellen.stream()
				.flatMap(quelle -> quelle.dateien(haushaltId, nutzerId).stream())
				.toList()));
	}

	private static Exportdatei profil(Nutzer nutzer, Kontoangaben konto) {
		return new Exportdatei("profil", PROFIL,
				List.of("id", "vorname", "name", "email", "sprache", "format", "angelegt_am"),
				List.of(List.of(nutzer.getId(), konto.vorname(), konto.name(), konto.email(),
						nutzer.getSprache().tag(), nutzer.getFormat().tag(), nutzer.getAngelegtAm())));
	}

}
