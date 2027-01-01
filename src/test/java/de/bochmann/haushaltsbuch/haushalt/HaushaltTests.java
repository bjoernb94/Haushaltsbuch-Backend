package de.bochmann.haushaltsbuch.haushalt;

import de.bochmann.haushaltsbuch.ModuleTest;
import de.bochmann.haushaltsbuch.anmeldung.KomponentenAbfrage;
import de.bochmann.haushaltsbuch.shared.Komponente;
import de.bochmann.haushaltsbuch.shared.fehler.KonfliktException;
import de.bochmann.haushaltsbuch.shared.geld.Waehrung;
import org.hibernate.exception.ConstraintViolationException.ConstraintKind;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ModuleTest
class HaushaltTests {

	@Autowired
	private HaushaltService haushaltService;

	@Autowired
	private HaushaltStandAbfrage haushaltAbfrage;

	@Autowired
	private KomponentenAbfrage komponentenAbfrage;

	@Autowired
	private HaushaltRepository haushaltRepository;

	@Autowired
	private JdbcClient jdbc;

	@AfterEach
	void abmelden() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void legtHaushaltMitNutzerAlsEinzigemMitgliedAn() {
		UUID nutzerId = UUID.randomUUID();
		anmelden(nutzerId);

		UUID haushaltId = haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));

		assertThat(haushaltRepository.findById(haushaltId)).hasValueSatisfying(haushalt -> {
			assertThat(haushalt.getMitglieder()).containsExactly(nutzerId);
			assertThat(haushalt.getKomponenten()).containsExactly(Komponente.PORTFOLIO);
			assertThat(haushalt.getName()).isNull();
			assertThat(haushalt.getWaehrung()).isEqualTo(Waehrung.EUR);
			assertThat(haushalt.getAngelegtAm()).isNotNull();
			assertThat(haushalt.getAngelegtVon()).isEqualTo(nutzerId);
			assertThat(haushalt.getGeaendertAm()).isNotNull();
			assertThat(haushalt.getVersion()).isZero();
		});
		assertThat(komponentenAbfrage.komponentenVon(nutzerId)).containsExactly(Komponente.PORTFOLIO);
	}

	/** Darauf richten die Fachmodule ein, was jeder Haushalt hat, z.&nbsp;B. den Kategorienkatalog. */
	@Test
	void anlegenVeroeffentlichtHaushaltAngelegt(AssertablePublishedEvents ereignisse) {
		UUID haushaltId = haushaltService.anlegen(UUID.randomUUID(), Waehrung.EUR, Set.of(Komponente.PORTFOLIO));

		assertThat(ereignisse).contains(HaushaltAngelegt.class)
				.matching(HaushaltAngelegt::haushaltId, haushaltId::equals);
	}

	@Test
	void nutzerGehoertHoechstensEinemHaushaltAn() {
		UUID nutzerId = UUID.randomUUID();
		UUID haushaltId = haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));

		assertThatThrownBy(() -> haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.FINANZUEBERSICHT)))
				.isInstanceOf(KonfliktException.class);
		assertThat(haushaltAbfrage.haushaltVon(nutzerId)).contains(haushaltId);
		assertThat(komponentenAbfrage.komponentenVon(nutzerId)).containsExactly(Komponente.PORTFOLIO);
	}

	/** Legen zwei Anfragen gleichzeitig an, kommen beide an der Prüfung in {@code anlegen} vorbei; dann hält die DB. */
	@Test
	void gleichzeitigAngelegterHaushaltScheitertAnDerDatenbank() {
		UUID nutzerId = UUID.randomUUID();
		haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));

		// Als UNIQUE erkannt (FehlerBehandlung antwortet 409), ohne die Werte der Zeile, die ins Log gingen.
		assertThatThrownBy(() -> haushaltRepository.saveAndFlush(
				new Haushalt(nutzerId, Waehrung.EUR, Set.of(Komponente.FINANZUEBERSICHT))))
				.isInstanceOf(DataIntegrityViolationException.class)
				.satisfies(e -> assertThat(stackTrace(e)).doesNotContain(nutzerId.toString()))
				.cause().isInstanceOfSatisfying(ConstraintViolationException.class, regel -> {
					assertThat(regel.getKind()).isEqualTo(ConstraintKind.UNIQUE);
					assertThat(regel.getConstraintName()).isEqualTo("haushalt_mitglied_nutzer_id_key");
				});
	}

	@Test
	void haushaltDesMitglieds() {
		UUID nutzerId = UUID.randomUUID();
		UUID haushaltId = haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.VERTRAGSUEBERSICHT));

		assertThat(haushaltAbfrage.haushaltVon(nutzerId)).contains(haushaltId);
	}

	@Test
	void ohneHaushaltLeer() {
		assertThat(haushaltAbfrage.haushaltVon(UUID.randomUUID())).isEmpty();
	}

	@Test
	void aendertKomponentenUndErhoehtVersion() {
		UUID nutzerId = UUID.randomUUID();
		UUID haushaltId = haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));
		anmelden(nutzerId);

		var geaendert = haushaltService.komponentenAendern(nutzerId,
				Set.of(Komponente.FINANZUEBERSICHT, Komponente.VERTRAGSUEBERSICHT), 0);

		assertThat(geaendert.komponenten())
				.containsExactlyInAnyOrder(Komponente.FINANZUEBERSICHT, Komponente.VERTRAGSUEBERSICHT);
		assertThat(geaendert.version()).isEqualTo(1);
		assertThat(haushaltService.haushalt(nutzerId)).isEqualTo(geaendert);
		assertThat(komponentenAbfrage.komponentenVon(nutzerId))
				.containsExactlyInAnyOrder(Komponente.FINANZUEBERSICHT, Komponente.VERTRAGSUEBERSICHT);
		assertThat(haushaltRepository.findById(haushaltId)).hasValueSatisfying(haushalt -> {
			assertThat(haushalt.getGeaendertVon()).isEqualTo(nutzerId);
			assertThat(haushalt.getGeaendertAm()).isAfterOrEqualTo(haushalt.getAngelegtAm());
		});
	}

	@Test
	void gleicheAuswahlLaesstVersion() {
		UUID nutzerId = UUID.randomUUID();
		haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO, Komponente.FINANZUEBERSICHT));

		var unveraendert = haushaltService.komponentenAendern(nutzerId,
				Set.of(Komponente.FINANZUEBERSICHT, Komponente.PORTFOLIO), 0);

		assertThat(unveraendert.version()).isZero();
	}

	@Test
	void veralteteVersionKonflikt() {
		UUID nutzerId = UUID.randomUUID();
		haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));
		haushaltService.komponentenAendern(nutzerId, Set.of(Komponente.FINANZUEBERSICHT), 0);

		assertThatThrownBy(() -> haushaltService.komponentenAendern(nutzerId, Set.of(Komponente.VERTRAGSUEBERSICHT), 0))
				.isInstanceOf(KonfliktException.class);
		assertThat(komponentenAbfrage.komponentenVon(nutzerId)).containsExactly(Komponente.FINANZUEBERSICHT);
	}

	@Test
	void ohneKomponenteAbgelehnt() {
		UUID nutzerId = UUID.randomUUID();
		haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));

		assertThatThrownBy(() -> haushaltService.komponentenAendern(nutzerId, Set.of(), 0))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void komponentenOhneHaushalt() {
		UUID nutzerId = UUID.randomUUID();

		assertThatThrownBy(() -> haushaltService.haushalt(nutzerId)).isInstanceOf(KeinHaushaltException.class);
		assertThatThrownBy(() -> haushaltService.komponentenAendern(nutzerId, Set.of(Komponente.PORTFOLIO), 0))
				.isInstanceOf(KeinHaushaltException.class);
	}

	/** Letztes Mitglied: Erst löschen die Module die Daten ({@link HaushaltGeloescht}), dann ist der Haushalt weg. */
	@Test
	void letztesMitgliedEntfernenLoeschtHaushalt(AssertablePublishedEvents ereignisse) {
		UUID nutzerId = UUID.randomUUID();
		UUID haushaltId = haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));

		haushaltService.mitgliedEntfernen(nutzerId);

		assertThat(ereignisse).contains(HaushaltGeloescht.class)
				.matching(HaushaltGeloescht::haushaltId, haushaltId::equals);
		assertThat(ereignisse.ofType(MitgliedEntfernt.class)).isEmpty();
		assertThat(haushaltRepository.findById(haushaltId)).isEmpty();
		assertThat(haushaltAbfrage.haushaltVon(nutzerId)).isEmpty();
		assertThat(jdbc.sql("SELECT count(*) FROM haushalt_komponente WHERE haushalt_id = ?").param(haushaltId)
				.query(Integer.class).single()).isZero();
	}

	/**
	 * Bleibt der Haushalt, löschen die Module nur die Daten des Mitglieds ({@link MitgliedEntfernt}). Weitere
	 * Mitglieder gibt es erst mit #15; bis dahin direkt in die Tabelle.
	 */
	@Test
	void weitereMitgliederBehaltenHaushalt(AssertablePublishedEvents ereignisse) {
		UUID nutzerId = UUID.randomUUID();
		UUID haushaltId = haushaltService.anlegen(nutzerId, Waehrung.EUR, Set.of(Komponente.PORTFOLIO));
		UUID weiteres = UUID.randomUUID();
		jdbc.sql("INSERT INTO haushalt_mitglied (haushalt_id, nutzer_id) VALUES (?, ?)").params(haushaltId, weiteres)
				.update();

		haushaltService.mitgliedEntfernen(nutzerId);

		assertThat(ereignisse.ofType(HaushaltGeloescht.class)).isEmpty();
		assertThat(ereignisse).contains(MitgliedEntfernt.class)
				.matching(ereignis -> ereignis.haushaltId().equals(haushaltId) && ereignis.nutzerId().equals(nutzerId));
		assertThat(haushaltRepository.findById(haushaltId)).hasValueSatisfying(haushalt -> {
			assertThat(haushalt.getMitglieder()).containsExactly(weiteres);
			assertThat(haushalt.getVersion()).isEqualTo(1);
		});
		assertThat(haushaltAbfrage.haushaltVon(nutzerId)).isEmpty();
	}

	@Test
	void ohneHaushaltNichtsZuEntfernen(AssertablePublishedEvents ereignisse) {
		haushaltService.mitgliedEntfernen(UUID.randomUUID());

		assertThat(ereignisse.ofType(HaushaltGeloescht.class)).isEmpty();
		assertThat(ereignisse.ofType(MitgliedEntfernt.class)).isEmpty();
	}

	private static void anmelden(UUID id) {
		var nutzer = new DefaultOidcUser(List.of(), OidcIdToken.withTokenValue("token").subject(id.toString()).build());
		SecurityContextHolder.getContext().setAuthentication(new OAuth2AuthenticationToken(nutzer, List.of(), "keycloak"));
	}

	private static String stackTrace(Throwable e) {
		var text = new StringWriter();
		e.printStackTrace(new PrintWriter(text));
		return text.toString();
	}

}
