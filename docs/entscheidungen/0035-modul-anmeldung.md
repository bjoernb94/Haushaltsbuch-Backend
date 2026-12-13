# 0035 Modul `anmeldung`, `shared` mit benannten Schnittstellen

**Status:** angenommen, 2026-12-13 ([#234](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/234)); ändert
[0001](0001-modularer-monolith.md) (`shared` nicht mehr offen) und [0008](0008-modultests-mit-shared.md) (keine Mocks
mehr für die Security)

## Kontext

`shared` war offen (`Type.OPEN`) und mit rund 50 Klassen zum Sammelbecken geworden: Spring Modulith schützte dort
keine Interna, jedes Modul durfte alles nutzen. Der Code für Anmeldung und Keycloak war auf drei Pakete in zwei Modulen
verteilt (`shared.security`, `shared.systemstatus`, `nutzer`). Wer Keycloak aktualisiert oder ersetzt, musste an drei
Stellen suchen, und `nutzer` nutzte Interna aus `shared.security` (`KeycloakAdminClient`). Weil die
Security-Konfiguration in `shared` lag, brauchte jeder Modultest Mocks für `NutzerAbfrage` und `KomponentenAbfrage`,
obwohl kein Fachmodul sie nutzt.

## Entscheidung

- Neues Modul `anmeldung` mit allem für Anmeldung, Sitzung und Keycloak. Öffentliche API im Wurzelpaket: `Anmeldung`
  (Interface; anmelden, Passwort prüfen, Session beenden), `Identitaetsanbieter` (Konten anlegen und löschen,
  Passwortrichtlinie) mit ihren Exceptions, `KeycloakNichtErreichbarException` mit dem Code
  `KEYCLOAK_NICHT_ERREICHBAR` und eigenem Handler sowie die Schnittstellen `NutzerAbfrage` (implementiert in
  `nutzer`) und `KomponentenAbfrage` (implementiert in `haushalt`). Intern: `sitzung` (Session, Filter,
  `SecurityConfig`, Endpunkte für Anmeldung und Sitzung) und `keycloak` (alle Adapter und der Health-Indikator).
- `anmeldung` hängt nur von `shared` ab. `nutzer` und `haushalt` hängen von `anmeldung` ab. Damit `nutzer`
  `Anmeldung` nutzen kann, ohne dass ein Zyklus entsteht, gehört `Identitaetsanbieter` zu `anmeldung`.
- `shared` ist nicht mehr offen. Andere Module dürfen das Wurzelpaket und die Unterpakete mit `@NamedInterface`
  nutzen (`eingabe`, `fachdaten`, `fehler`, `geld`, `openapi`, `security`, `wechselkurse`, `zeit`); `systemstatus`
  und neue Unterpakete sind intern. In `shared.security` bleibt nur der angemeldete Nutzer (`AngemeldeterNutzer`,
  `@NutzerId`).

## Folgen

- Ein Keycloak-Update oder ein Wechsel des Identity Providers betrifft nur `anmeldung`; `ModularityTests` meldet,
  wenn ein anderes Modul dessen Interna anfasst.
- Modultests (`@ModuleTest`) laden keine Security-Konfiguration mehr. `NutzerAbfrage` und `KomponentenAbfrage` sind
  dort keine Mocks mehr; `@FachmodulTest` ersetzt nur noch `HaushaltAbfrage`.
- Was `shared` anbietet, steht in den `package-info.java` der Unterpakete. Ein neues Unterpaket ist für andere Module
  erst nutzbar, wenn es ausdrücklich freigegeben ist.
- Die API für die SPA bleibt gleich: gleiche Pfade, Codes und `docs/openapi.json`.
