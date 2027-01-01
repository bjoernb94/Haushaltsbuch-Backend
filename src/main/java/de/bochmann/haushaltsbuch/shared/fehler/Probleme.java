package de.bochmann.haushaltsbuch.shared.fehler;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * Fehlerantworten der API ({@link ProblemDetail}, {@code application/problem+json}).
 * <p>
 * Jede Antwort trägt in {@value #CODE} einen stabilen Code (z.&nbsp;B. {@code NICHT_GEFUNDEN}), an dem
 * die SPA den Fehler erkennt und den Text in der Sprache des Nutzers anzeigt. {@code detail} ist
 * englisch und nur für Entwickler und Logs gedacht, nicht für die Oberfläche. Module verwenden für
 * ihre eigenen Fehler eigene Codes (z.&nbsp;B. {@code EMAIL_BEREITS_VERGEBEN}).
 */
public final class Probleme {

	/** Name der Property mit dem Fehlercode. */
	public static final String CODE = "code";

	/** Name der Property mit der Trace-ID der Anfrage, siehe {@code TraceIdErgaenzung}. */
	public static final String TRACE_ID = "traceId";

	/** Request-Body mit ungültigen Feldern; die Felder stehen in {@code felder}. */
	public static final String VALIDIERUNG = "VALIDIERUNG";

	/** Request nicht lesbar oder unpassend (z.&nbsp;B. kaputtes JSON, unbekannter Enum-Wert). */
	public static final String ANFRAGE_UNGUELTIG = "ANFRAGE_UNGUELTIG";

	public static final String NICHT_ANGEMELDET = "NICHT_ANGEMELDET";

	/** Fehlende Berechtigung, z.&nbsp;B. Komponente nicht gebucht. */
	public static final String KEIN_ZUGRIFF = "KEIN_ZUGRIFF";

	public static final String CSRF_TOKEN_UNGUELTIG = "CSRF_TOKEN_UNGUELTIG";

	/** Auch für Daten eines fremden Haushalts, siehe {@link NichtGefundenException}. */
	public static final String NICHT_GEFUNDEN = "NICHT_GEFUNDEN";

	/**
	 * Der angemeldete Nutzer hat noch keinen Haushalt eingerichtet (Schritt 2 der Registrierung); die SPA zeigt dann
	 * diesen Schritt. Geworfen vom Modul {@code haushalt}.
	 */
	public static final String KEIN_HAUSHALT = "KEIN_HAUSHALT";

	public static final String METHODE_NICHT_ERLAUBT = "METHODE_NICHT_ERLAUBT";

	/**
	 * Eine hochgeladene Datei ist größer als erlaubt; Spring meldet so auch eine, die schon über der Grenze in
	 * {@code spring.servlet.multipart} liegt.
	 */
	public static final String DATEI_ZU_GROSS = "DATEI_ZU_GROSS";

	/** Gleichzeitige Änderung: Version veraltet, siehe {@link KonfliktException}. */
	public static final String KONFLIKT = "KONFLIKT";

	/** Löschen abgelehnt, weil anderes noch darauf verweist, siehe {@link WirdVerwendetException}. */
	public static final String WIRD_VERWENDET = "WIRD_VERWENDET";

	public static final String INTERNER_FEHLER = "INTERNER_FEHLER";

	private Probleme() {
	}

	public static ProblemDetail problem(HttpStatusCode status, String code, String detail) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
		problem.setProperty(CODE, code);
		return problem;
	}

	/** Code für Fehler, die Spring ohne eigenen Code meldet (z.&nbsp;B. unbekannter Pfad). */
	static String standardcode(HttpStatusCode status) {
		if (status.is5xxServerError()) {
			return INTERNER_FEHLER;
		}
		HttpStatus bekannt = HttpStatus.resolve(status.value());
		return switch (bekannt == null ? HttpStatus.BAD_REQUEST : bekannt) {
			case UNAUTHORIZED -> NICHT_ANGEMELDET;
			case FORBIDDEN -> KEIN_ZUGRIFF;
			case NOT_FOUND -> NICHT_GEFUNDEN;
			case METHOD_NOT_ALLOWED -> METHODE_NICHT_ERLAUBT;
			case CONFLICT -> KONFLIKT;
			case CONTENT_TOO_LARGE -> DATEI_ZU_GROSS;
			default -> ANFRAGE_UNGUELTIG;
		};
	}

}
