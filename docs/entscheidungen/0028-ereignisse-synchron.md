# 0028 Ereignisse zwischen Modulen synchron in der auslösenden Transaktion

**Status:** angenommen, 2026-12-06 ([#16](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/16),
[#46](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/46)), ergänzt
[0005](0005-keine-fremdschluessel-ueber-module.md)

## Kontext

Fachmodule speichern ihre Daten mit `haushalt_id`, ohne Fremdschlüssel über Modulgrenzen (ADR 0005). Wird ein
Haushalt gelöscht (das letzte Mitglied löscht sein Konto), muss das in jedem Modul ankommen, ohne dass `haushalt` die
Fachmodule kennt. Spring Modulith empfiehlt dafür Ereignisse, die nach dem Commit asynchron verarbeitet und in einer
Event Publication Registry gespeichert werden, bis alle Listener fertig sind. Dann wären die Daten eines Moduls aber
erst später gelöscht als der Haushalt, und ein gescheiterter Listener müsste nachträglich wiederholt werden; der Nutzer
erführe davon nichts.

## Entscheidung

Module informieren einander über Application Events, die **synchron in der Transaktion des Auslösers** verarbeitet
werden:

- Listener sind `@EventListener` ohne eigene Transaktion, nicht `@TransactionalEventListener`,
  `@ApplicationModuleListener` oder `@Async`.
- Scheitert ein Listener, wird alles zurückgerollt und der Aufrufer bekommt den Fehler. Es gibt keine Event
  Publication Registry.
- Ereignistypen liegen im Wurzelpaket des veröffentlichenden Moduls und tragen nur IDs.

Für das Löschen eines Kontos heißt das: erst die Daten in unserer Datenbank in einer Transaktion, danach das Konto in
Keycloak, das sich nicht zurückrollen lässt. Im schlimmsten Fall bleibt nur das Konto in Keycloak übrig, nie
Finanzdaten ohne Konto.

## Folgen

- Daten mehrerer Module sind immer gemeinsam gelöscht oder gar nicht; kein Zwischenzustand, keine Wiederholung.
- Die Transaktion wird länger, je mehr Module mitlaufen. Für das seltene Löschen eines Haushalts ist das unkritisch.
- Im Request gilt in den Listenern schon der Haushalt des angemeldeten Nutzers; `HaushaltKontext.fuer(...)` ist nicht
  nötig.
- Das hörende Modul hängt vom veröffentlichenden ab (z.&nbsp;B. `vertraege` → `haushalt`); `ModularityTests` prüft,
  dass dabei keine Zyklen entstehen.
- Braucht ein späteres Ereignis eine Verarbeitung nach dem Commit (z.&nbsp;B. E-Mail versenden), wird das in einer
  neuen Entscheidung geklärt.
- Konventionen: [Entwicklung](../entwicklung.md#ereignisse-zwischen-modulen).
