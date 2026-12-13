package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.web.util.OnCommittedResponseWrapper;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Schreibt in jede Antwort unter {@code /api/**} mit angemeldeter Session, wie lange die Sitzung noch hält, in
 * Sekunden (nicht als Zeitpunkt, die Uhr des Browsers kann falsch gehen):
 * <ul>
 * <li>{@value #REST}: bis zum Ablauf wegen Inaktivität ({@link KeycloakSitzung#restBisInaktiv})</li>
 * <li>{@value #MAX_REST}: bis zum festen Ende (*SSO Session Max*), lässt sich nicht verlängern</li>
 * </ul>
 * Als Header statt über einen Endpunkt, weil jeder Request, der die Session holt, sie verlängert: Eine Abfrage kurz vor
 * der Warnung würde die Sitzung selbst verlängern. Geschrieben wird erst, wenn die Antwort festgeschrieben wird, damit
 * die Werte den Stand nach dem Request zeigen (angemeldet, verlängert, abgemeldet).
 */
class SitzungRestzeitFilter extends OncePerRequestFilter {

	static final String REST = "Sitzung-Rest";

	static final String MAX_REST = "Sitzung-Max-Rest";

	private final Clock clock;

	SitzungRestzeitFilter(Clock clock) {
		this.clock = clock;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		var antwort = new MitRestzeit(request, response);
		try {
			filterChain.doFilter(request, antwort);
		}
		finally {
			// Ohne Body (z. B. 204) schreibt der Container die Antwort erst nach dem Filter fest.
			antwort.restzeitSchreiben();
		}
	}

	/** Schreibt die Header einmal, unmittelbar bevor die Antwort festgeschrieben wird. */
	private final class MitRestzeit extends OnCommittedResponseWrapper {

		private final HttpServletRequest request;

		MitRestzeit(HttpServletRequest request, HttpServletResponse response) {
			super(response);
			this.request = request;
		}

		@Override
		protected void onResponseCommitted() {
			schreiben(request, (HttpServletResponse) getResponse());
		}

		void restzeitSchreiben() {
			if (!isDisableOnResponseCommitted() && !isCommitted()) {
				onResponseCommitted();
				disableOnResponseCommitted();
			}
		}

	}

	private void schreiben(HttpServletRequest request, HttpServletResponse response) {
		HttpSession session = request.getSession(false);
		if (session == null || !(session.getAttribute(KeycloakSitzung.ATTRIBUT) instanceof KeycloakSitzung sitzung)) {
			return;
		}
		Instant jetzt = clock.instant();
		// Dieser Request zählt als Aktivität: Die Session läuft ab jetzt wieder den vollen Timeout.
		Duration sessionTimeout = session.getMaxInactiveInterval() > 0
				? Duration.ofSeconds(session.getMaxInactiveInterval()) : null;
		response.setHeader(REST, String.valueOf(sitzung.restBisInaktiv(jetzt, sessionTimeout).toSeconds()));
		response.setHeader(MAX_REST, String.valueOf(sitzung.restBisEnde(jetzt).toSeconds()));
	}

}
