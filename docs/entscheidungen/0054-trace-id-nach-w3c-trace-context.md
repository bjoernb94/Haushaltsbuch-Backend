# 0054 Trace-ID nach W3C Trace Context in Log und Fehlerantwort (Backend und Frontend)

**Status:** angenommen, 2026-12-30 ([#17](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/17))

## Kontext

Ein 500 `INTERNER_FEHLER` nennt dem Nutzer bewusst keine Details, die stehen nur im Log. Der Betreiber kann eine
Fehlermeldung aber nicht der passenden Logzeile zuordnen: Es gibt nur Uhrzeit und Pfad, und auf einer Instanz mit
mehreren Nutzern ist das nicht eindeutig. Gebraucht wird eine ID je Anfrage, die im Log und in der Antwort steht.

Zur Wahl standen ein eigener Filter mit einer eigenen ID (z.&nbsp;B. Header `X-Request-ID`) und der Standard
W3C Trace Context (Header `traceparent`), auf dem OpenTelemetry aufbaut. Den unterstützen Reverse Proxys wie Caddy
und Spring Boot über Micrometer Tracing von selbst.

## Entscheidung

- **Standard statt eigener ID:** Micrometer Tracing mit der OpenTelemetry-Bridge
  (`spring-boot-micrometer-tracing-opentelemetry`, `micrometer-tracing-bridge-otel`). Jede Anfrage bekommt eine
  Trace-ID; schickt der Reverse Proxy einen `traceparent`, gilt dessen.
- **Ohne Exporter:** Spans gehen nirgendwohin, es gibt keinen Server für Traces. Soll später einer dazukommen, ist
  das nur eine Abhängigkeit und Konfiguration, keine Änderung am Code.
- **Im Log:** Trace-, Span- und Nutzer-ID (Keycloak-ID, `anmeldung.sitzung.NutzerImLogFilter`) stehen im MDC und
  damit in jeder Logzeile der Anfrage (`logging.pattern.correlation`); JSON-Logs enthalten sie von selbst.
- **In der Antwort:** Jedes `ProblemDetail` hat das Feld `traceId` (`shared.fehler.TraceIdErgaenzung`). Die SPA
  zeigt sie bei einem 500, damit der Nutzer sie dem Betreiber nennen kann. Als Feld statt nur als Header, weil sie
  so in der Fehlermeldung landet, die die SPA ohnehin auswertet.

## Folgen

- Zwei Abhängigkeiten mehr (OpenTelemetry API und SDK); die Bridge bringt Spring Boot nicht von selbst mit.
- `traceId` ist ein technischer Name und bleibt englisch, wie im Standard.
- Die Trace-ID ist keine personenbezogene Angabe; die Keycloak-ID im Log war schon erlaubt
  ([Logs](../entwicklung.md#logs)).
- Logzeilen vor der Prüfung der Anmeldung (z.&nbsp;B. in den Filtern der Sitzung) haben Trace-, aber keine Nutzer-ID.
