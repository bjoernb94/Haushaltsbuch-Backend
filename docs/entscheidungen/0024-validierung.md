# 0024 Validierung: Nur gültige Daten in der Datenbank

**Status:** angenommen, 2026-12-01 ([#79](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/79)),
ergänzt [0007](0007-fehler-als-problemdetail-mit-code.md) und [0010](0010-berechnungen-nur-im-backend.md)

## Kontext

Bisher wurde je Formular und Endpunkt einzeln entschieden, was geprüft wird. Regeln über mehrere Felder hängen
überwiegend als Klassen-Constraint an der Anfrage (`LaufzeitendeNachBeginn`, `ErsterPreisAbBeginn` …), andere stehen
in Regelklassen einzelner Aktionen (`Wiederaufnahmeregeln`, `Unterbrechungsregeln`). Sie greifen damit nur auf dem
Weg, für den sie geschrieben wurden; die automatisch angelegten Preise (ADR
[0022](0022-automatische-preiserhoehungen-speichern.md)) oder ein späterer Job prüfen sie nicht. Einige unlogische
Eingaben fängt bisher nur die Berechnung ab, z.&nbsp;B. Preisänderungen nach dem Vertragsende
([#93](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/93)). Und eine Regel
kann erst nachträglich verletzt werden, etwa wenn das Laufzeitende vor bereits erfasste Preise rückt.

## Entscheidung

Vorrang haben gültige Daten in der Datenbank. Was nicht sauber ist, lehnt das Backend ab; es gibt keine Hinweise,
die ein Speichern trotzdem erlauben, und das Backend korrigiert keine Eingaben.

**Wo eine Regel liegt:**

| Ebene | Wofür | Wie |
|---|---|---|
| Feldregel | Ein Feld für sich (Pflicht, Länge, Wertebereich, Format) | Bean-Validation-Annotation am Feld der Anfrage, in der OpenAPI abgebildet |
| Aggregatregel | Mehrere Felder eines Aggregats, auch über seine Listen (Preise, Unterbrechungen) | Spring-freie Regelklasse je Aggregat (z.&nbsp;B. `Vertragsregeln`), automatisch vor jedem Speichern |
| Prüfung im Service | Braucht die Datenbank (z.&nbsp;B. Kategorie gehört zum Haushalt) | `UngueltigeEingabeException` im Service |

- **Jeder Weg, der speichert, prüft.** Aggregatregeln ruft ein Hook vor jedem Schreiben auf (`@PrePersist`/
  `@PreUpdate` über `FachEntity`), unabhängig davon, welcher Code speichert: Anlegen, Ändern, Aktionen wie
  Wiederaufnahme, automatische Preise, Jobs. Die Vorschau (`POST …/vorschau`) ruft dieselben Regeln auf, ohne zu
  speichern.
- **Nachträglich verletzte Regeln sind verletzt.** Rückt eine Änderung z.&nbsp;B. das Vertragsende vor bereits
  erfasste Preise, wird sie abgelehnt.
- **Keine Regel hängt von „heute“ ab**, nur von den Daten selbst. Sonst würden gespeicherte Daten allein durch
  Zeitablauf ungültig.
- **Bestandsdaten werden nicht migriert.** Verletzt ein bestehender Datensatz eine neue Regel, fällt das beim
  nächsten Speichern auf, und der Nutzer korrigiert ihn. Jobs ohne Nutzer überspringen ein ungültiges Aggregat und
  protokollieren seine ID.
- **Löschen mit Verweisen wird abgelehnt** (**409** `WIRD_VERWENDET`), nicht kaskadiert. Wo ein Ersatz fachlich
  sinnvoll ist, darf der Nutzer ihn beim Löschen ausdrücklich wählen; die Verweise wechseln dann in derselben
  Transaktion dorthin (ADR 0028), jedes umgestellte Objekt mit neuer `version`. Ein Ersatz wird nie still gewählt.
  Erster Fall: Kategorien ([#415](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/415)).
- **Die Vorschau antwortet bei Verstößen mit 400** `VALIDIERUNG`, wie das Speichern.
- **Eingaben werden zentral über Jackson bereinigt:** Strings getrimmt, leere zu `null`. Felder, die unverändert
  bleiben müssen (Passwort), sind mit `@Unbereinigt` ausgenommen. Pflichtfelder brauchen danach nur `@NotNull`.
- **Die Datenbank ist die letzte Absicherung:** `NOT NULL`, `UNIQUE` und einfache Wertebereiche als `CHECK` (für
  Enums weiterhin keines). Sie fängt ab, was die Anwendung nicht sehen kann, z.&nbsp;B. gleichzeitiges Anlegen
  zweier gleichnamiger Einträge. Ein solcher Verstoß wird zum passenden Feldfehler, zur Not **409** `KONFLIKT`.
- Alle Ebenen melden im selben Format (ADR 0007): `VALIDIERUNG` mit `felder`, Feldpfad wie in der Anfrage
  (z.&nbsp;B. `preise[2].gueltigAb`), `code` und den `parameter`n, die die SPA für ihren Text braucht.

## Folgen

- Eine Regel steht an genau einer Stelle und gilt überall; ein neuer Weg, der speichert, kann sie nicht vergessen.
- Klassen-Constraints der Anfragen und die Regelklassen einzelner Aktionen wandern in die Aggregatregeln; die
  Anfragen behalten nur Feldregeln. Je Weg, der speichert, braucht es einen Test, der die Regeln auslöst.
- Ein Nutzer kann beim Speichern auf einen Fehler stoßen, den er nicht selbst verursacht hat (Altdaten, neue
  Regel). Das ist gewollt: Der Datensatz wird dabei korrigiert.
- Die Berechnung muss ungültige Eingaben nicht mehr tolerieren, sie darf sich auf die Regeln verlassen.
- Wie die SPA prüft und Fehler zeigt, regelt [0025](0025-validierung-in-der-spa.md), die Passwortregeln
  [0026](0026-passwortrichtlinie-aus-keycloak.md).
