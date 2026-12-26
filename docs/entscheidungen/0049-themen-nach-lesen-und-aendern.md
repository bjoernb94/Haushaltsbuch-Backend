# 0049 Große Themen nach Lesen und Ändern teilen

**Status:** angenommen, 2026-12-26 ([#322](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/322))

## Kontext

Ein Fachmodul teilt sich nach Themen in Unterpakete, jedes mit Entity, Repository, Service, Controller und Records
([Aufbau eines Fachmoduls](../entwicklung.md#aufbau-eines-fachmoduls), Module selbst nach
[0001](0001-modularer-monolith.md)). Bei Themen mit vielen Endpunkten wird das Paket groß: `finanzen.bankkonto` hatte
27 Klassen, `vertraege.vertrag` hat 27, die meisten davon Anfragen und Antworten. Wer eine Antwort ändern will, sucht
zwischen Entity, Regeln, Fassade und Anfragen. Pakete nach Schicht (`dto`, `service`) sind ausgeschlossen: Sie
trennen, was zusammen geändert wird.

## Entscheidung

- **Drei Stufen je großem Thema:** Der Kern bleibt im Paket des Themas (Entity mit Teilen, Repository,
  Aggregatregeln, die Angaben für die Entity, Fassade und Schnittstellen für andere Themen, Jobs, Export). Darüber
  `ansicht` für alles, was liest (Service, Controller für `GET`, Antworten), und `bearbeitung` für alles, was ändert
  (Service, Controller, Anfragen und ihre Feldregeln). Jedes Unterpaket ist ein Anwendungsfall mit eigenem
  Controller, kein Schnitt nach Schicht.
- **Nur von oben nach unten:** `bearbeitung` → `ansicht` → Kern. Der Kern und seine übrigen Unterpakete kennen
  `ansicht` und `bearbeitung` nicht, andere Themen auch nicht; sie nutzen das Thema über seinen Kern.
  `PaketaufbauArchitekturTests` prüft das.
- **Anfragen bauen keine Teile der Entity:** Sie liefern Angaben (z.&nbsp;B. `Bankkontoangaben`), aus denen die
  Entity ihre Teile baut. So bleiben deren Konstruktoren im Kern, und die Regel, dass Teile eines Aggregats im Paket
  der Entity liegen, gilt weiter.
- **Ab etwa 15 Klassen** mit lesenden und ändernden Endpunkten. Kleinere Themen bleiben flach; eine feste Zahl gibt
  es nicht, weil ein Thema mit wenigen, großen Klassen keine Stufen braucht.
- Die Namen sind fest (`ansicht`, `bearbeitung`), damit der Test sie findet und jedes Thema gleich aussieht.

## Folgen

- Der Kern hat mehr `public`: Getter für die Antworten, ändernde Methoden für `bearbeitung`. Außerhalb des Moduls
  bleibt alles unsichtbar (`ModularityTests`); innerhalb kann ein anderes Thema sie aufrufen, das fällt im Review auf,
  nicht im Test.
- Ein Thema hat zwei Controller unter demselben Pfad und zwei Services. Was beide brauchen (z.&nbsp;B. das Konto mit
  allem für „Konto bearbeiten“ nach einer Änderung), stellt `ansicht` bereit.
- `finanzen` folgt der Regel seit #322 (`bankkonto`, `buchung`, `kontoimport`); `vertraege.vertrag` wird nachgezogen
  ([#343](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/343)).
