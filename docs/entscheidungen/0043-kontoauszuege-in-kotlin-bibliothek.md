# 0043 Kontoauszüge in einer eigenen Kotlin-Bibliothek lesen

**Status:** angenommen, 2026-12-23 ([#317](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/317)); dass nur
`kontoimport` die Bibliothek aufruft, gilt für den Bankkatalog nicht mehr, ersetzt durch
[0044](0044-bankkonten-bank-und-sichtbarkeit.md)

## Kontext

Der [Kontoimport](../glossar.md) liest Kontoauszüge als CSV, PDF oder XML (CAMT.053). Jede Bank schreibt ihre Dateien
anders, zuerst kommt die ING, danach die Deutsche Bank und die FNZ. Das Lesen braucht dafür nur die Datei selbst und
keine Daten des Haushalts. Dubletten, Anfangsbestand und Ausgleich dagegen hängen an den Buchungen, die schon da sind.

Später soll es eine App geben, die auch ohne Backend funktioniert. Die müsste Kontoauszüge ebenfalls lesen. Läge das
Lesen in Java im Backend, müsste man es für die App ein zweites Mal schreiben.

## Entscheidung

- **Eigene Bibliothek:** Das Repo
  [Haushaltsbuch-Kontoauszug-Import](https://github.com/bjoernb94/Haushaltsbuch-Kontoauszug-Import) wird auf Maven
  Central als `io.github.bjoernb94:haushaltsbuch-kontoauszug-import` veröffentlicht, im Paket
  `de.bochmann.haushaltsbuch.kontoauszug` (ohne „import“, weil das Wort in Kotlin und Java reserviert ist). Die
  Lizenz ist AGPL-3.0-or-later wie in den anderen Repos. GitHub Packages haben wir verworfen, weil man dort auch für
  öffentliche Pakete ein Zugriffstoken braucht.
- **Aufgabe:** Die Bibliothek bekommt Dateiname und Inhalt und gibt einen Kontoauszug zurück (IBAN, Währung, Zeitraum,
  Anfangs- und Endsaldo, Buchungen). Kann sie die Datei nicht lesen, gibt sie den Grund an: `NICHT_LESBAR`,
  `PASSWORT` oder `UNBEKANNTES_FORMAT`. Das Format erkennt sie am Inhalt, nicht am Dateinamen, denn den vergeben die
  Nutzer. Dazu kommt ein Bankkatalog. Er ermittelt die Bank aus der Bankleitzahl einer deutschen IBAN und nennt die
  Formate, die sich für diese Bank lesen lassen. Die Bankleitzahlen stammen aus der Bankleitzahlendatei der
  Bundesbank; Quelle und Stand stehen in der Bibliothek.
- **Grenzen der Schnittstelle:**
  - Beträge kommen als ganze Zahl in der kleinsten Einheit, zusammen mit der Anzahl der Nachkommastellen. Der
    gemeinsame Code hat kein `BigDecimal`, also baut das Backend daraus einen `BigDecimal`. Gerechnet und gerundet
    wird nur im Backend ([0011](0011-rundung-von-geldbetraegen.md)).
  - Ein Datum kommt ohne Java-Typen. Das Backend macht daraus ein `LocalDate`.
  - Es zählt das Buchungsdatum, nicht die Wertstellung. Vorgemerkte Umsätze liefert die Bibliothek nicht, weil sie
    sich bis zur Buchung noch ändern können.
  - Ob IBAN und Währung zum Bankkonto passen, prüft das Backend. Nur das Backend kennt das Konto.
- **Bleibt im Backend:** Dubletten, Anfangsbestand, Ausgleich, Vorschau und Speichern, weil sie die vorhandenen
  Buchungen brauchen. Nur das Paket `kontoimport` im Modul `finanzen` ruft die Bibliothek auf. Es wandelt ihre Typen sofort in eigene um,
  damit sie nicht mit `Kontoauszug` und den anderen Begriffen aus dem [Glossar](../glossar.md) verwechselt werden.
- **Technik:** Kotlin Multiplatform mit Gradle, vorerst nur für die JVM. Der Bytecode läuft höchstens mit der
  Java-Version des Backends (`java.version` in der `pom.xml`). Der gemeinsame Code nutzt keine JVM-Bibliotheken.
  Multiplatform-Bibliotheken sind erlaubt, wenn ihre Lizenz zu AGPL passt. Ein Beispiel ist ein XML-Leser für
  CAMT.053, weil Kotlin selbst keinen mitbringt. Getrennt je Plattform ist nur das Auslesen des Texts aus einer PDF.
  Auf der JVM übernimmt das Apache PDFBox (Apache-2.0); daran erkennt die Bibliothek auch eine Datei mit Passwort.
- **Weiterhin gilt [0010](0010-berechnungen-nur-im-backend.md):** Die Bibliothek liest nur, sie rechnet nichts.
- **Ausblick:** Die Rechenregeln, also Kontostand, Anfangsbestand, Ausgleich und Dubletten, stehen im Backend in
  Klassen ohne Spring und ohne Datenbank. Ihre Testfälle liegen als Dateien vor
  ([#320](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/320),
  [#323](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/323),
  [#324](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/324)). So können sie in eine eigene Bibliothek
  umziehen, wenn die App kommt. Das ersetzt dann einen Teil von 0010 und braucht deshalb ein neues ADR.

## Folgen

- Banken und Formate lassen sich ohne Backend hinzufügen und testen. Für eine neue Bank veröffentlicht man eine neue
  Version der Bibliothek, und das Backend zieht sie über Dependabot nach.
- Es gibt ein Repo mehr, mit eigener CI und eigenem Release. Der Zugang zu Maven Central und der Signaturschlüssel
  liegen einmalig als Secrets beim Betreiber.
- Das Backend bekommt Abhängigkeiten auf die Kotlin-Standardbibliothek und PDFBox. Beide landen im Image und damit im
  Scan auf Schwachstellen ([Schwachstellen im Image](../entwicklung.md#schwachstellen-im-image)).
- Spring Boot legt `kotlin.version` fest und kann damit die Kotlin-Standardbibliothek, die die Bibliothek braucht,
  ohne Meldung auf eine ältere Version setzen. In dem Fall wird `kotlin.version` in der `pom.xml` überschrieben.
- Die Bibliothek bekommt Kontodaten zu sehen. Darum gilt für sie dasselbe wie im Backend: Personenbezogene Daten
  kommen weder in Logs noch in Exception-Meldungen ([Logs](../entwicklung.md#logs)).
- Die Felder einer Buchung und die Banken im Katalog stehen im README der Bibliothek, nicht hier.
