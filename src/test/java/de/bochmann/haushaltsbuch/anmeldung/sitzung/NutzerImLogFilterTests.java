package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class NutzerImLogFilterTests {

	private final NutzerImLogFilter filter = new NutzerImLogFilter();

	@AfterEach
	void abmelden() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void keycloakIdNurWaehrendDerAnfrageImLogKontext() throws Exception {
		UUID nutzerId = UUID.randomUUID();
		var nutzer = new DefaultOidcUser(List.of(), OidcIdToken.withTokenValue("token").subject(nutzerId.toString()).build());
		SecurityContextHolder.getContext().setAuthentication(new OAuth2AuthenticationToken(nutzer, List.of(), "keycloak"));

		assertThat(imLogKontext()).isEqualTo(nutzerId.toString());
		assertThat(MDC.get(NutzerImLogFilter.NUTZER_ID)).isNull();
	}

	@Test
	void anonymOhneNutzer() throws Exception {
		SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("schluessel", "anonym",
				AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

		assertThat(imLogKontext()).isNull();
	}

	private String imLogKontext() throws Exception {
		var gesehen = new AtomicReference<String>();
		filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
				(request, response) -> gesehen.set(MDC.get(NutzerImLogFilter.NUTZER_ID)));
		return gesehen.get();
	}

}
