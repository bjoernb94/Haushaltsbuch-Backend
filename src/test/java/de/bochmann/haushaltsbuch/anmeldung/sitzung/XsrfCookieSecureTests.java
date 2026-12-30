package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CsrfTokenRepository;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code Secure} am Cookie XSRF-TOKEN wie am Session-Cookie ({@code server.servlet.session.cookie.secure}). */
class XsrfCookieSecureTests {

	@Test
	void inProdImmerSecure() {
		assertThat(secure(new AnmeldungConfig().csrfTokenRepository(true), false)).isTrue();
	}

	/** Ohne die Einstellung (dev) nur bei HTTPS, auch hinter dem Reverse Proxy (X-Forwarded-Proto). */
	@Test
	void sonstNurBeiHttps() {
		CsrfTokenRepository repository = new AnmeldungConfig().csrfTokenRepository(false);
		assertThat(secure(repository, false)).isFalse();
		assertThat(secure(repository, true)).isTrue();
	}

	private static boolean secure(CsrfTokenRepository repository, boolean https) {
		var request = new MockHttpServletRequest();
		request.setSecure(https);
		var response = new MockHttpServletResponse();
		repository.saveToken(repository.generateToken(request), request, response);
		return response.getCookie("XSRF-TOKEN").getSecure();
	}

}
