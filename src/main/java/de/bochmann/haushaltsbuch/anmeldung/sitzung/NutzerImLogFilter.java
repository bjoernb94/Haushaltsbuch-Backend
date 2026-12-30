package de.bochmann.haushaltsbuch.anmeldung.sitzung;

import de.bochmann.haushaltsbuch.shared.security.AngemeldeterNutzer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;
import java.util.UUID;

/**
 * Schreibt die Keycloak-ID des angemeldeten Nutzers als {@value #NUTZER_ID} in den Log-Kontext (MDC), neben Trace-
 * und Span-ID (ADR 0054). Steht nach der Prüfung der Berechtigung in der Hauptkette: Dort ist die Anmeldung schon aus
 * der Session geladen, der Filter holt die Session also nicht zusätzlich. In der Kette für {@code /actuator/**} fehlt
 * er, damit sie die Session nicht anfasst (#217). Was davor geloggt wird, steht ohne Nutzer im Log.
 */
class NutzerImLogFilter extends OncePerRequestFilter {

	static final String NUTZER_ID = "nutzerId";

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		Optional<UUID> nutzerId = AngemeldeterNutzer.id(SecurityContextHolder.getContext().getAuthentication());
		if (nutzerId.isEmpty()) {
			chain.doFilter(request, response);
			return;
		}
		try (MDC.MDCCloseable ignored = MDC.putCloseable(NUTZER_ID, nutzerId.get().toString())) {
			chain.doFilter(request, response);
		}
	}

}
