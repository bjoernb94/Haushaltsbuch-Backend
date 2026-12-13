package de.bochmann.haushaltsbuch.anmeldung;

import de.bochmann.haushaltsbuch.anmeldung.AnmeldungFehlgeschlagenException.Grund;
import de.bochmann.haushaltsbuch.anmeldung.KeycloakNichtErreichbarException;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokenClient;
import de.bochmann.haushaltsbuch.anmeldung.keycloak.KeycloakTokens;
import org.springframework.context.ApplicationContext;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.web.client.ResourceAccessException;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lässt den gemockten Token-Endpunkt ({@link KeycloakTokenClientMock}) eine Anmeldung annehmen, für Tests anderer
 * Module (z.&nbsp;B. die Registrierung, die danach anmeldet), damit sie {@link KeycloakTokenClient} aus den Interna des
 * Moduls nicht selbst anfassen.
 */
public final class GemockteAnmeldung {

	private GemockteAnmeldung() {
	}

	/** Ab jetzt gibt der Token-Endpunkt für diese Anmeldedaten ein ID-Token mit {@code sub} = {@code id} zurück. */
	public static void nimmtAn(ApplicationContext context, String email, String passwort, UUID id) {
		var idToken = OidcIdToken.withTokenValue("id-token")
				.subject(id.toString())
				.claim("email", email)
				.issuedAt(Instant.now())
				.expiresAt(Instant.now().plusSeconds(300))
				.build();
		when(context.getBean(KeycloakTokenClient.class).anmelden(email, passwort))
				.thenReturn(new KeycloakTokenClient.Anmeldedaten(idToken,
						new KeycloakTokens("rt", Instant.now().plusSeconds(300), Instant.now().plusSeconds(1800))));
	}

	/** Ab jetzt lehnt der Token-Endpunkt diese Anmeldedaten mit {@code grund} ab. */
	public static void lehntAb(ApplicationContext context, String email, String passwort, Grund grund) {
		when(context.getBean(KeycloakTokenClient.class).anmelden(email, passwort))
				.thenThrow(new AnmeldungFehlgeschlagenException(grund, "abgelehnt"));
	}

	/** Ab jetzt antwortet der Token-Endpunkt auf diese Anmeldedaten nicht rechtzeitig. */
	public static void nichtErreichbar(ApplicationContext context, String email, String passwort) {
		when(context.getBean(KeycloakTokenClient.class).anmelden(email, passwort))
				.thenThrow(new KeycloakNichtErreichbarException(new ResourceAccessException("Read timed out")));
	}

	/** Prüft, wie oft die Sitzung mit dem Refresh Token {@code rt} (aus {@link #nimmtAn}) bei Keycloak beendet wurde. */
	public static void abgemeldet(ApplicationContext context, int anzahl) {
		verify(context.getBean(KeycloakTokenClient.class), times(anzahl)).abmelden("rt");
	}

}
