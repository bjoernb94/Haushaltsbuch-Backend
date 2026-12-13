package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Erneuert die Keycloak-Sitzung, sobald das Access Token abläuft ({@link Sitzungserneuerung}). Lehnt Keycloak das
 * ab, ist die Session beendet und der Request läuft anonym weiter, erhält also 401.
 * <p>
 * Läuft vor dem Laden des SecurityContext, damit eine hier beendete Session gar nicht erst
 * als angemeldet gilt.
 */
class SitzungErneuernFilter extends OncePerRequestFilter {

	private final Sitzungserneuerung erneuerung;

	SitzungErneuernFilter(Sitzungserneuerung erneuerung) {
		this.erneuerung = erneuerung;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {
		HttpSession session = request.getSession(false);
		if (session != null) {
			erneuerung.erneuernFallsNoetig(session);
		}
		filterChain.doFilter(request, response);
	}

}
