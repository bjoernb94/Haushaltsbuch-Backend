## Worum geht es?

<!-- Kurz: was ändert sich und warum. -->

Closes #

## Checkliste

<!-- Nur, was die CI nicht prüft. Build, Tests, erzeugte Doku, dokumentierte Fehlercodes und Endpunkte sowie Links und Namen in der Doku prüft sie selbst. -->

- [ ] Architekturentscheidung? Dann neuer Eintrag unter `docs/entscheidungen/`
- [ ] Neues Fachmodul? Checkliste „Neues Fachmodul anlegen“ in `docs/entwicklung.md` abgearbeitet
- [ ] Neuer Fachendpunkt? Er liegt unter dem Modulpfad, hat `@Fehlerantwort` für seine Codes, und es gibt den Test „fremder Haushalt → 404“
- [ ] Neue Entity oder Spalte? Neue Migration, bestehende Migrationen unverändert
- [ ] Vertragsfelder oder Fälle geändert? `scripts/testdaten.py` angepasst
- [ ] API inkompatibel für die SPA? Frontend-PR verlinkt
- [ ] Doku angepasst, wo nötig: `docs/api/`, `docs/entwicklung.md`, `docs/betrieb.md`, `docs/architektur.md`, `CLAUDE.md`
