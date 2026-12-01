# 0025 Validierung in der SPA aus der OpenAPI (Frontend)

**Status:** angenommen, 2026-12-01 ([#79](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/79)),
ergänzt [0010](0010-berechnungen-nur-im-backend.md) und [0013](0013-openapi-als-vertrag-mit-der-spa.md)

## Kontext

Was die SPA vor dem Absenden prüft, wurde je Formular entschieden. Beim Formular „Neuer Vertrag“ prüfte das Design
auch „Betrag größer 0“ und „Laufzeitende nicht vor Beginn“, das Issue nur Pflichtfelder. Regeln, die die SPA selbst
nachbaut, gibt es zweimal, und sie laufen auseinander (wie bei den Berechnungen, ADR 0010). Login, Registrierung und
Vertragsformular zeigen Fehler zudem unterschiedlich an.

## Entscheidung

Maßgeblich sind die Regeln des Backends (ADR [0024](0024-validierung.md)). Die SPA prüft vorab nur, was sie ohne
eigene Regeln weiß, und zeigt alle Fehler einheitlich an.

- **Feldregeln werden erzeugt, nicht geschrieben.** Das Backend bildet jede Feldregel in der OpenAPI ab: mit den
  Standardangaben von JSON Schema (`minimum`, `exclusiveMinimum`, `maxLength`, `pattern`, `enum` …), und wo diese
  nicht reichen, mit `x-…`-Erweiterungen (z.&nbsp;B. für `PlausiblesDatum`). Die SPA erzeugt daraus neben ihren
  Typen auch die Prüfregeln je Feld. Damit geht ADR 0013 über reine Typen hinaus; einen erzeugten HTTP-Client gibt
  es weiterhin nicht.
- **Regeln über mehrere Felder prüft nur das Backend.** Während der Eingabe kommen sie über den Vorschau-Endpunkt
  (**400** mit `felder`), sonst beim Speichern. Die SPA baut sie nicht nach, auch nicht, wenn das Design sie zeigt.
- **Ein Baustein für alle Formulare**, auch Login und Registrierung: gleicher Zeitpunkt der Prüfung, gleiche
  Anzeige (Fehlerbox, Text am Feld, Fokus aufs erste fehlerhafte Feld). Feldfehler des Backends werden über ihren
  Pfad dem Feld zugeordnet, auch in Listen (`preise[2].gueltigAb`).
- **Fehlertexte je `code`** liegen formularübergreifend in `core/fehler` (ADR
  [0007](0007-fehler-als-problemdetail-mit-code.md)); ein Formular kann einen Text für ein Feld überschreiben.
  Braucht ein Text Werte (Grenze, Datum), liefert das Backend sie als `parameter` des Feldfehlers; die SPA rechnet
  sie nicht selbst aus.

## Folgen

- Ändert sich eine Feldregel im Backend, übernimmt die SPA sie mit dem nächsten Erzeugen der Typen.
- Die SPA braucht für Regeln über mehrere Felder das Backend; ohne Backend zeigt sie diese Fehler erst beim
  Speichern.
- Handgeschriebene Prüfungen in Formularen entfallen.
- Designs dürfen Regeln über mehrere Felder zeigen, sind dafür aber nicht maßgeblich (wie bei Berechnungen,
  ADR 0010).
