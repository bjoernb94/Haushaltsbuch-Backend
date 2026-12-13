package de.bochmann.haushaltsbuch;

import jakarta.servlet.http.Cookie;
import org.jspecify.annotations.Nullable;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Session aus einer Anmeldung über MockMvc, für die folgenden Requests ({@code .with(sitzung)}). Die Sessions liegen
 * per Spring Session in der Datenbank und werden über das Cookie gefunden wie im Betrieb; eine {@code MockHttpSession}
 * ({@code .session(...)}) sieht die Anwendung nicht. Inhalt und Bestand der Session liest der Test über das
 * {@link SessionRepository}.
 *
 * @param cookie Session-Cookie aus der Antwort
 */
public record TestSitzung(Cookie cookie) implements RequestPostProcessor {

	/** Name des Session-Cookies von Spring Session. */
	public static final String COOKIE = "SESSION";

	/** Die Session, die {@code ergebnis} angelegt oder (bei der Anmeldung mit neuer ID) gesetzt hat. */
	public static TestSitzung aus(MvcResult ergebnis) {
		Optional<TestSitzung> sitzung = fallsVorhanden(ergebnis);
		assertThat(sitzung).as("Session-Cookie in der Antwort").isPresent();
		return sitzung.orElseThrow();
	}

	public static Optional<TestSitzung> fallsVorhanden(MvcResult ergebnis) {
		return Optional.ofNullable(ergebnis.getResponse().getCookie(COOKIE))
				.filter(cookie -> cookie.getMaxAge() != 0)
				.map(TestSitzung::new);
	}

	/** Session-ID in der Datenbank; im Cookie steht sie Base64-kodiert. */
	public String id() {
		return new String(Base64.getDecoder().decode(cookie.getValue()), StandardCharsets.UTF_8);
	}

	/** Die gespeicherte Session, {@code null}, wenn sie beendet oder abgelaufen ist. */
	public @Nullable Session laden(SessionRepository<?> sessions) {
		return sessions.findById(id());
	}

	public boolean beendet(SessionRepository<?> sessions) {
		return laden(sessions) == null;
	}

	public <T> @Nullable T attribut(SessionRepository<?> sessions, String name) {
		Session session = laden(sessions);
		assertThat(session).as("Session %s", id()).isNotNull();
		return session.getAttribute(name);
	}

	@Override
	public MockHttpServletRequest postProcessRequest(MockHttpServletRequest request) {
		List<Cookie> cookies = new ArrayList<>();
		if (request.getCookies() != null) {
			cookies.addAll(List.of(request.getCookies()));
		}
		cookies.add(cookie);
		request.setCookies(cookies.toArray(Cookie[]::new));
		return request;
	}

}
