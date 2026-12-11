# 0031 Wechselkurse nur im Cache

**Status:** angenommen, 2026-12-11 ([#222](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/222))

## Kontext

Summen über Fachobjekte stehen in der Währung des Haushalts (ADR [0030](0030-waehrung-je-haushalt.md)); Beträge in
anderen Währungen müssen dafür umgerechnet werden ([#30](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/30)),
mit dem Kurs des Tages einer Abbuchung oder dem neuesten. `vertraege`, `buchungen` und später `portfolio` brauchen
dieselben Kurse. Die offizielle, vollständige Quelle sind die Euro-Referenzkurse der EZB: kostenlos, ohne Schlüssel,
Historie ab 1999, neue Kurse an Werktagen gegen 16 Uhr. Community-Dienste wie Frankfurter geben keine Garantie für
ihre Verfügbarkeit.

## Entscheidung

- **Keine eigene Tabelle:** Die Kurse werden nicht gespeichert, sondern bei Bedarf von der EZB geladen und im
  Speicher gehalten. Eine Tabelle wäre nur eine Kopie der EZB (vgl. ADR [0014](0014-abgeleitete-werte-nicht-speichern.md)),
  bräuchte einen Job zum Befüllen und eine Migration. Geladen wird nur, was angefragt wird, nichts beim Start, kein
  geplanter Job. Die Anwendung startet und läuft ohne die EZB.
- **Lage:** `shared.wechselkurse` (öffentlich `Wechselkurse`, `Kurs`, `Kursreihe`), für alle Module.
- **Regel:** Es gilt der letzte verfügbare Kurs bis einschließlich des Tages (Wochenende, Feiertag; für Tage in der
  Zukunft der neueste). Kreuzkurse ohne EUR laufen über EUR, die Division mit `MathContext.DECIMAL64`; gerundet wird
  erst der umgerechnete Betrag (ADR [0011](0011-rundung-von-geldbetraegen.md)). Ohne Kurs ist das Ergebnis leer, nie
  `null` oder eine Exception; was eine Summe dann zeigt, entscheidet der Aufrufer.
- **Caching-Verfahren:**
  - *Einheit Monat:* Ein Eintrag im Cache (Spring `Cache`, Schlüssel `YearMonth`) hält die Kurse aller Währungen eines
    Monats. Eine Abfrage braucht die Monate ihres Zeitraums und den davor (für den letzten Kurs vor dem ersten Tag),
    nie Monate nach dem laufenden. Fehlende Monate werden geladen, aufeinanderfolgende in einer Anfrage. Kleiner
    (Tag) hieße bei leerem Cache eine Anfrage je Tag, größer (Jahr) hieße, nach jeder Veröffentlichung das ganze
    laufende Jahr neu zu laden.
  - *Ablauf:* Ein Eintrag ist aktuell, wenn er nach der letzten Veröffentlichung (Werktag, 16 Uhr Europe/Berlin)
    geladen wurde, die Kurse für seinen Monat bringt. Abgeschlossene Monate sind damit endgültig, der laufende wird
    nach jeder Veröffentlichung neu geladen. Fehlt darin der erwartete Tag (EZB spät, TARGET-Feiertag), wird der
    Eintrag genutzt, aber höchstens alle 30 Minuten neu geladen, bis der Tag vorbei ist; danach gilt der Tag als
    Feiertag. Die Feiertage selbst kennt die Anwendung nicht.
  - *Fehler:* Ist die EZB nicht erreichbar, gibt es ein Warn-Log, vorhandene Einträge bleiben und werden auch
    veraltet genutzt, leere Ergebnisse werden nicht gespeichert. Danach gilt fünf Minuten lang nur der Cache, damit
    nicht jede Abfrage auf den Timeout wartet. Timeouts aus Boots `ClientHttpRequestFactory`.
  - *Gleichzeitigkeit:* Geladen wird unter einer Sperre, gleichzeitige Abfragen derselben Monate lösen eine Anfrage aus.
  - Ohne Größengrenze: Mehr Einträge als Monate seit 1999 kann es nicht geben.
- **Stand:** Der Health-Indikator `ezb` meldet das Ergebnis des letzten Abrufs (`UNKNOWN` vor dem ersten, `UP`,
  `DOWN`) mit Zeitpunkten und dem neuesten Kurs, ohne die EZB selbst abzufragen. Er steht in der öffentlichen Gruppe
  `wechselkurse` für die Einstellungen der SPA, nicht in `systemstatus`: Ein Ausfall der EZB darf Login und
  Registrierung nicht sperren.

## Folgen

- Nach einem Neustart ist der Cache leer; die erste Abfrage eines Zeitraums wartet auf die EZB (eine Anfrage, auch
  für ein ganzes Jahr).
- Fällt die EZB aus, während nichts im Cache liegt, fehlen Kurse; Summen müssen damit umgehen (#30: `unvollstaendig`).
- Der Indikator `ezb` zählt zum Gesamtstatus von `/actuator/health`; ein Ausfall der EZB ergibt dort `DOWN`
  (Container-Healthchecks nutzen die Probes, siehe [Betrieb](../betrieb.md#systemstatus)).
- Tests laufen gegen Attrappen der EZB, nie gegen das Internet.
- Solange `Waehrung` nur EUR kennt, lädt die EZB-Anfrage eine eigene Liste der Währungen; mit #30 entfällt sie.
