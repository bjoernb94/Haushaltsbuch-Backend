# 0034 Haushalt als eine Ressource mit einer Version

**Status:** angenommen, 2026-12-13 ([#236](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/236),
[#229](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/229), Frontend
[#239](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/239)); ersetzt in
[0032](0032-registrierung-in-zwei-schritten.md), woran die SPA Schritt 2 der Registrierung erkennt

## Kontext

Die SPA las den Haushalt über zwei Wege: die Währung über `GET /api/haushalt` und `PUT /api/haushalt/waehrung`, die
gebuchten Komponenten über `GET`/`PUT /api/nutzer/ich/komponenten`. Beide lieferten dieselbe `version` des ganzen
Haushalts. Wer das eine änderte, machte die Version des anderen veraltet; speicherte die SPA danach mit der alten, gab
es 409 `KONFLIKT`, obwohl niemand sonst etwas geändert hatte. Außerdem lagen die Komponenten-Endpunkte im Modul
`nutzer`, obwohl sie nur Haushaltslogik enthielten. Deshalb musste `HaushaltService` sie `public` anbieten, und die
Abhängigkeit `nutzer → haushalt` war größer als nötig.

Getrennte Versionen je Teil hätten den Konflikt ebenfalls vermieden. Sie bringen aber eigene Spalten und eine eigene
Konfliktlogik je Teil. Und mit späteren Teilen (Mitglieder, #15) müsste jedes Mal neu entschieden werden, was wovon
unabhängig ist.

## Entscheidung

- Der Haushalt ist eine Ressource unter `/api/haushalt` im Modul `haushalt`. `GET /api/haushalt` liefert ihn ganz
  (`HaushaltAntwort`: Währung, Komponenten sortiert, `version`).
- Geändert wird er in Teilen, je Teil ein `PUT /api/haushalt/<teil>` (`waehrung`, `komponenten`) mit der zuletzt
  gelesenen `version`. Jedes antwortet mit dem ganzen Haushalt und der neuen `version`. Dieselben Werte noch einmal
  ändern nichts, auch nicht die `version`.
- Es bleibt bei einer `version` für den ganzen Haushalt.
- `GET`/`PUT /api/nutzer/ich/komponenten` entfallen ohne Übergang; Backend und SPA wechseln gemeinsam.
- Ohne Haushalt liefert `GET /api/haushalt` 404 `KEIN_HAUSHALT`; daran erkennt die SPA jetzt Schritt 2 der
  Registrierung (bisher am `GET` der Komponenten).

## Folgen

- Die SPA übernimmt nach jedem Speichern die `version` aus der Antwort. Ein 409 bedeutet damit wirklich eine Änderung
  von anderswo, etwa aus einem anderen Tab oder später von einem anderen Mitglied.
- Ein neuer änderbarer Teil des Haushalts bekommt ein eigenes `PUT /api/haushalt/<teil>` und erscheint in
  `HaushaltAntwort`.
- `nutzer` hängt nur noch für die Kontolöschung von `haushalt` ab, `HaushaltService` bietet nur noch `anlegen` und
  `mitgliedEntfernen` öffentlich an.
- Die Security-Konfiguration liest die Komponenten weiter bei jeder Anfrage selbst (`KomponentenAbfrage`). Dass eine
  Anfrage den Haushalt nur einmal liest, ist [#251](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/251).
