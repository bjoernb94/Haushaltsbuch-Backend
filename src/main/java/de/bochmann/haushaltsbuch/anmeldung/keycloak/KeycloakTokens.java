package de.bochmann.haushaltsbuch.anmeldung.keycloak;

import org.jspecify.annotations.Nullable;

import java.io.Serializable;
import java.time.Instant;

/**
 * Was aus einer Token-Antwort von Keycloak gebraucht wird. Das Access Token selbst nicht: Sein Ablauf bestimmt nur,
 * wann die Sitzung bei Keycloak erneuert und damit geprüft wird.
 *
 * @param refreshTokenAblauf aus {@code refresh_expires_in}: das Kürzere aus Restzeit bis *SSO Session Idle* und bis
 *        *SSO Session Max*; {@code null}, wenn Keycloak keinen Ablauf nennt
 */
public record KeycloakTokens(String refreshToken, Instant accessTokenAblauf, @Nullable Instant refreshTokenAblauf)
		implements Serializable {

}
