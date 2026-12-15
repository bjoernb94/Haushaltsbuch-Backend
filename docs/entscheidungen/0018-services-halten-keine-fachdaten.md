# 0018 Services halten keine Fachdaten

**Status:** angenommen, 2026-11-02, nachgetragen mit [#127](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/127);
ergänzt 2026-12-15 mit [#286](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/286) um
[das Laden mit `rxResource` und den Zustand in Services](#ergänzung-laden-mit-rxresource-und-zustand-in-services)

## Kontext

Ein Service in Angular lebt so lange wie die Anwendung. Hält er Fachdaten, etwa die Liste der Verträge,
bleiben sie nach dem Abmelden im Speicher, und meldet sich im selben Tab ein anderes Mitglied an, sieht es
für einen Moment die Daten des vorigen. Außerdem veraltet ein Zwischenspeicher, sobald ein anderes Mitglied
des Haushalts etwas ändert.

## Entscheidung

Services in `features/` laden und schreiben nur, sie halten keine Fachdaten. Die Daten liegen in der Seite:
Sie lädt beim Öffnen und nach einer Änderung neu.

Ausgenommen sind die Sitzungsdaten im `AuthService` (angemeldeter Nutzer) und im `HaushaltZustand` (gebuchte
Komponenten) sowie der Systemstatus. Sie werden beim Abmelden zurückgesetzt bzw. betreffen keinen Nutzer.

## Folgen

- Nach dem Abmelden bleibt nichts für den nächsten Nutzer im Speicher, und jede Seite zeigt den aktuellen
  Stand.
- Mehr Anfragen, etwa beim Wechsel zwischen Seiten; bei den Datenmengen eines Haushalts unkritisch.
- Jede Seite mit Daten braucht einen Lade-, einen Fehler- und einen Leerzustand.
- Teilen sich Seiten Daten, lädt die übergeordnete Route sie und reicht sie weiter (z.&nbsp;B. Vertragsliste
  an Details und Bearbeiten), statt sie in einen Service zu legen.

## Ergänzung: Laden mit `rxResource` und Zustand in Services

**Kontext:** Bis v0.3 baute jede Seite das Laden von Hand, mit eigenem Signalpaar für Daten und Fehler, `subscribe()`
und teils eigener `Subscription`, in leicht unterschiedlichen Varianten
([Frontend #256](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/256)). Außerdem ordneten die Ausnahmen
oben nicht alle Services mit Zustand ein: Das Meldungscenter fehlte, und Services, die Zustand ohne Fachdaten halten
(etwa `Sitzung`), kamen nicht vor.

**Entscheidung:**

- Eine Seite lädt mit `rxResource` über die Services, mehrere Aufrufe zusammen mit `forkJoin` im `stream`.
  Schreibende Aufrufe (Speichern, Löschen) bleiben `subscribe()`. Wie das Template die Resource nutzt, steht unter
  [Daten laden](https://github.com/bjoernb94/Haushaltsbuch-Frontend/blob/main/docs/architektur.md#daten-laden)
  im Frontend.
- Nicht `httpResource`: Damit stünden URL und Anfrage in der Seite. So bleiben die Services die einzige Schicht zur
  API, und Specs mocken sie weiter per `useValue`. Die Interceptoren greifen bei beiden Wegen.
- Die Regel gilt für alle Services, nicht nur in `features/`. „Fachdaten“ meint dabei alles, was einem Nutzer oder
  Haushalt gehört. Zustand, der niemandem gehört, dürfen Services halten: Zustand der Oberfläche
  (`UngespeicherteEingaben`, `Seitenaktionen`), Ablauf der Sitzung (`Sitzung`) und Angaben zur Instanz
  (Systemstatus, `VersionService`, `InstanzService`).
- Daten eines Nutzers oder Haushalts halten nur `AuthService` (angemeldeter Nutzer), `HaushaltZustand` (gebuchte
  Komponenten) und das Meldungscenter (`Benachrichtigungen`). Das Meldungscenter liegt im `sessionStorage` des Tabs,
  gebunden an den angemeldeten Nutzer: Abmelden leert es, ein anderer Nutzer im selben Tab verwirft es. Der
  Systemstatus zählt nicht mehr zu diesen Ausnahmen, er gehört zum Zustand ohne Nutzer.

**Folgen:**

- Lade-, Fehler- und Leerzustand entstehen auf jeder Seite gleich und mit weniger Code. Neue `params` brechen ein
  laufendes Laden ab, so überschreibt ein älterer Stand keinen neueren.
- Ein neuer Service mit Zustand ohne Nutzer braucht keinen Eintrag hier. Soll ein Service Daten eines Nutzers oder
  Haushalts halten, ist das eine neue Ausnahme: Sie kommt in dieses ADR, und der Service wird beim Abmelden geleert.
- Als einzige Ausnahme übersteht das Meldungscenter das Neuladen der Seite; deshalb nennt es die
  Datenschutzerklärung.
