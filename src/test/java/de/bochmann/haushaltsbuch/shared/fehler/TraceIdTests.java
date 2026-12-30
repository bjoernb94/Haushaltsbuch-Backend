package de.bochmann.haushaltsbuch.shared.fehler;

import de.bochmann.haushaltsbuch.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Trace-ID in Fehlerantworten (ADR 0054), mit der echten Filterkette. */
@IntegrationTest
class TraceIdTests {

	private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

	@Autowired
	private MockMvc mockMvc;

	@Test
	void fehlerantwortNenntTraceIdDerAnfrage() throws Exception {
		mockMvc.perform(get("/api/haushalt"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value(Probleme.NICHT_ANGEMELDET))
				.andExpect(jsonPath("$.traceId").value(matchesPattern("[0-9a-f]{32}")));
	}

	/** Schickt der Reverse Proxy einen {@code traceparent}, gilt dessen Trace-ID. */
	@Test
	void traceIdKommtAusTraceparent() throws Exception {
		mockMvc.perform(get("/api/haushalt").header("traceparent", "00-" + TRACE_ID + "-00f067aa0ba902b7-01"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.traceId").value(TRACE_ID));
	}

}
