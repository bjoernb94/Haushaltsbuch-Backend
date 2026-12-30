package de.bochmann.haushaltsbuch.shared.fehler;

import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Schreibt die Trace-ID der Anfrage in jede Fehlerantwort ({@value Probleme#TRACE_ID}), auch in die der Module und
 * der Security-Filterkette. Dieselbe ID steht in jeder Logzeile der Anfrage (ADR 0054); nennt ein Nutzer sie, findet
 * der Betreiber den Fehler im Log. Ohne laufenden Span (Tracing aus) bleibt das Feld weg.
 */
@RestControllerAdvice
class TraceIdErgaenzung implements ResponseBodyAdvice<Object> {

	private final ObjectProvider<Tracer> tracer;

	TraceIdErgaenzung(ObjectProvider<Tracer> tracer) {
		this.tracer = tracer;
	}

	@Override
	public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
		return true;
	}

	@Override
	public @Nullable Object beforeBodyWrite(@Nullable Object body, MethodParameter returnType,
			MediaType selectedContentType, Class<? extends HttpMessageConverter<?>> selectedConverterType,
			ServerHttpRequest request, ServerHttpResponse response) {
		if (body instanceof ProblemDetail problem) {
			Tracer aktuell = tracer.getIfAvailable();
			Span span = aktuell != null ? aktuell.currentSpan() : null;
			if (span != null) {
				problem.setProperty(Probleme.TRACE_ID, span.context().traceId());
			}
		}
		return body;
	}

}
