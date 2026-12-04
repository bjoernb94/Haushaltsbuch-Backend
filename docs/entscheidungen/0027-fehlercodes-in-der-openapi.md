# 0027 Fehlercodes je Endpunkt in der OpenAPI

**Status:** angenommen, 2026-12-04 ([#55](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/55)),
ergänzt [0013](0013-openapi-als-vertrag-mit-der-spa.md)

## Kontext

Die OpenAPI-Beschreibung nannte bisher nur die allgemeinen Fehlerantworten mit dem Schema `Problem`, ohne die
möglichen Werte von `code`. Welche Codes ein Endpunkt liefert (z.&nbsp;B. `409 EMAIL_BEREITS_VERGEBEN` bei der
Registrierung), stand nur in `docs/api.md`. Die SPA konnte `code` daher nur als beliebigen Text typisieren, und ein
neuer Code fiel ihr erst zur Laufzeit auf. springdoc kann die Codes nicht selbst ableiten: Status und Code entstehen
erst im `@ExceptionHandler`.

## Entscheidung

Jede Operation listet je Fehlerstatus alle möglichen Codes, in der Beschreibung und als `enum` von `code`
(`allOf` aus `Problem` und dem `enum`).

- Die allgemeinen Codes leitet `OpenApiConfig` aus Pfad, Methode, Anfrage und Anmeldung ab, ohne Annotationen.
- Was sich nicht ableiten lässt, steht als wiederholbare Annotation `@Fehlerantwort(status, code)` an der
  Controller-Methode. `code` ist eine Konstante, die auch der Handler verwendet.
- Die Bedeutung der Codes bleibt in `docs/api.md` und `docs/api/<modul>.md`. `OpenApiExportTests` prüft, dass jeder
  Code der Beschreibung dort steht.
- Codes, die zu keinem Endpunkt gehören (`METHODE_NICHT_ERLAUBT`, `NICHT_GEFUNDEN` bei unbekanntem Pfad), und die
  Feldcodes in `felder` stehen nicht in der Beschreibung.

## Folgen

- Die SPA kann mit erzeugten Typen je Antwort gezielt auf Codes prüfen; ein neuer oder entfernter Code zeigt sich im
  Diff von `openapi.json` und als Typfehler.
- Ein Code steht an zwei Stellen (Annotation und Doku); der Test hält sie zusammen. Dass der Handler einen
  annotierten Code wirklich liefert, prüfen weiter die Tests des Controllers, nicht die Annotation.
- Ein neuer eigener Fehler braucht drei Dinge: Konstante mit Handler, `@Fehlerantwort` an jedem Endpunkt, der ihn
  liefern kann, und den Eintrag in der Doku.
