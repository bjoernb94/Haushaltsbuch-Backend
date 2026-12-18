# 0030 Währung je Haushalt, Ausnahmen je Fachobjekt

**Status:** angenommen, 2026-12-11 ([#221](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/221),
Frontend [#216](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/216)); Beträge als JSON-Zahl ersetzt durch
[0037](0037-dezimalwerte-als-string.md)

## Kontext

Bisher trug jeder Geldbetrag seine eigene Währung (`{wert, waehrung}`), in der Datenbank wie in der API. Innerhalb
eines Vertrags durften die Währungen trotzdem nicht abweichen (Regel `GleicheWaehrung`), und erlaubt war ohnehin nur
EUR. Das Modell erlaubte also Zustände, die fachlich falsch sind, und verlangte von der SPA, an jedem Betragsfeld eine
Währung zu führen. Mit den Fremdwährungen ([#30](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/30))
braucht es außerdem eine Zielwährung, in die Summen über mehrere Fachobjekte umgerechnet werden.

## Entscheidung

- **Haushalt:** Jeder Haushalt hat eine Währung. Sie belegt neue Fachobjekte vor und ist die Zielwährung aller Summen
  über Fachobjekte (Umrechnung: #30). Gewählt wird sie beim Einrichten des Haushalts nach der Registrierung
  ([#223](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/223)), geändert in den Einstellungen
  ([#224](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/224)); bestehende Haushalte bekommen EUR.
- **Fachobjekt:** Ein Fachobjekt mit Geldbeträgen hat genau eine Währung (Vertrag, später z.&nbsp;B. Konto oder
  Depot). Seine Beträge speichern nur ihren Wert; Beträge in einer anderen Währung lassen sich so gar nicht darstellen.
  Muss ein Modul feiner unterscheiden (z.&nbsp;B. Positionen in einem Depot), legt es das in einem eigenen Eintrag fest.
- **Gespeichert, nicht geerbt:** Die Währung wird beim Anlegen am Fachobjekt gespeichert (Angabe des Nutzers,
  ADR 0014). Ein Wechsel der Haushaltswährung ändert keine bestehenden Daten. Die Währung eines Vertrags lässt sich
  beim Bearbeiten ändern; Beträge werden dabei nicht umgerechnet.
- **Werte eines Fachobjekts** sind in seiner Währung, auch die berechneten (z.&nbsp;B. Kosten pro Monat). Umgerechnet
  wird nur bei Summen über Fachobjekte.
- **API:** Innerhalb eines Fachobjekts sind alle Beträge reine Zahlen, auch die berechneten; die Währung steht einmal
  am Objekt. `{wert, waehrung}` (`shared.geld.Betrag`, reiner Ausgabetyp) gibt es nur außerhalb eines Objekts: Beträge
  einzelner Objekte in Übersichten und Listen in deren Währung, Summen über Fachobjekte in der Haushaltswährung.
- **Rechnen:** Die Berechnung eines Fachobjekts rechnet mit reinen Zahlen (`BigDecimal`, Hilfen in
  `shared.geld.Geld`); erst wo Beträge mehrerer Objekte zusammenkommen, wird daraus ein `Betrag` mit Währung, der nur
  mit derselben Währung rechnet. Die Vorschau eines Formulars braucht deshalb keine Währung.
- **Zulässige Währungen:** Enum `shared.geld.Waehrung` für Haushalt und Fachobjekte, in der OpenAPI ein benanntes
  Schema, aus dem die SPA die Liste bekommt. In Anfragen ist die Währung ein `String` mit `@ErlaubteWaehrung`: Als Enum
  scheiterte ein unbekannter Wert schon beim Lesen des JSON (`ANFRAGE_UNGUELTIG`), so ist er ein Feldfehler mit den
  erlaubten Währungen als Parameter. In der OpenAPI verweist das Feld trotzdem auf das Schema `Waehrung`.

## Folgen

- Die API der Verträge ändert sich inkompatibel: Beträge als Zahlen, `waehrung` am Vertrag, `GleicheWaehrung` entfällt,
  an den Betragsfeldern stehen Standardregeln (`Positive`, `Digits`) statt `PositiverBetrag`.
- Die Datenbank speichert Beträge als `<feld> NUMERIC(19, 2)` ohne Währungsspalte, die Währung als `waehrung` am
  Fachobjekt. Regeln wie „Wert und Währung nur gemeinsam“ entfallen.
- Nachkommastellen hängen mit #30 von der Währung ab. Dann braucht auch die Berechnung die Währung (zum Runden) und die
  Vorschau womöglich wieder eine.
- Solange nur EUR erlaubt ist, lassen sich Summen über mehrere Währungen nicht end-to-end testen; das kommt mit #30.
