# 0037 Dezimalwerte in der API als String

**Status:** angenommen, 2026-12-18 ([#301](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/301),
Frontend [#325](https://github.com/bjoernb94/Haushaltsbuch-Frontend/issues/325)); ersetzt in
[0030](0030-waehrung-je-haushalt.md) die Beträge als JSON-Zahl

## Kontext

Beträge, Preise, Prozente und Anteile waren in der API JSON-Zahlen (ADR [0030](0030-waehrung-je-haushalt.md)). Das
Backend rechnet exakt mit `BigDecimal`, aber die Clients lesen JSON-Zahlen als Gleitkommazahl: JavaScript immer,
Swift mit `JSONDecoder` auch für `Decimal`, weil es den Wert über `Double` liest. Aus `1234.56` kann so
`1234.5599999…` werden, und was die SPA zurückschickt, ist nicht mehr der Wert, den das Backend geschickt hat. Mit
Blick auf eine spätere iPhone-App stellen wir jetzt um, solange es nur einen Client gibt.

Abgewogen:

- **JSON-Zahl** (bisher): einfach und üblich, aber die Genauigkeit hängt vom Parser des Clients ab. Ein eigener
  Parser pro Client wäre nötig und fällt beim nächsten Client wieder an.
- **Kleinste Einheit als Ganzzahl** (Cent): exakt, aber die Nachkommastellen sind je Währung verschieden (ISK 0,
  BHD 3), und Prozente und Anteile haben keine Währung. Jeder Client müsste die Stellen kennen, um den Wert überhaupt
  zu lesen; ein Fehler dabei verschiebt den Betrag um Zehnerpotenzen.
- **Dezimal-String:** exakt, jeder Client hat eine Dezimalklasse, die ihn ohne Umweg liest (`Decimal(string:)` in
  Swift, eine Dezimalbibliothek oder Formatierung als Text in der SPA). Kostet ein Muster, das Backend und Client
  gleich prüfen.

## Entscheidung

- **Alle Dezimalwerte als Dezimal-String**, in Anfragen und Antworten: Beträge, Preise, Einmalkosten,
  Preissteigerung, Anteile in Prozent, berechnete Werte der Vorschau, `Betrag.wert`. Ganzzahlen (`version`,
  `kuendigungsfristMonate` …) bleiben JSON-Zahlen.
- **Kanonische Form:** Punkt als Dezimaltrenner, keine Tausendertrennzeichen, kein Exponent, optional `-`; Muster
  `^-?[0-9]+(\.[0-9]+)?$` (`shared.dezimal.Dezimalzahlen.MUSTER`). Es steht in der OpenAPI als `pattern` an jedem
  Dezimalfeld und an Anfragen zusätzlich in `x-regeln` (ADR [0025](0025-validierung-in-der-spa.md)), damit die SPA es
  übernimmt.
- **Anfragen:** Das Feld ist in Java ein `String` mit der Feldregel `Dezimalzahl` (wie die Währung mit
  `ErlaubteWaehrung`, ADR [0030](0030-waehrung-je-haushalt.md)), damit ein ungültiger Wert ein Feldfehler wird und
  mit den übrigen Feldfehlern zusammen kommt, nicht als `ANFRAGE_UNGUELTIG`. Die übrigen Regeln (`Digits`,
  `Positive`, `DecimalMin`, `DecimalMax`) gelten am String unverändert; einen String, der keine Dezimalzahl ist,
  prüfen sie nicht, er bekommt nur `Dezimalzahl`. Mehr Nachkommastellen als erlaubt bleiben ein Fehler (`Digits`,
  `Nachkommastellen`, ADR [0033](0033-summen-in-der-haushaltswaehrung.md)), gerundet wird nichts.
- **Eine JSON-Zahl** (oder ein Wahrheitswert) in einem Textfeld macht die Anfrage unlesbar (`ANFRAGE_UNGUELTIG`), in
  allen Textfeldern: Sonst würde `12.5` still zu `"12.5"` und die Ungenauigkeit nur verdeckt.
- **Antworten:** in Java weiter `BigDecimal`, geschrieben als String ohne Exponent. Beträge haben genau die
  Nachkommastellen der Währung (`"12.50"` in EUR, `"12500"` in ISK); gespeichert bleibt `NUMERIC(19, 2)`, die Stellen
  setzt erst die Antwort (`Geld.fuerAusgabe`). Prozente und Anteile haben ihre festen Stellen (`"50.0"`, `"2.50"`).
- **Vorschau ohne Währung:** Sie rechnet, rundet und prüft in der Währung des Haushalts, mit der das Formular einen
  neuen Vertrag vorbelegt; vorher rundete sie auf zwei Stellen und prüfte `Nachkommastellen` nicht. So hat jeder
  Betrag der Antwort eine Währung, deren Stellen er zeigt.

## Folgen

- **Inkompatible Änderung der API:** Backend und Frontend gehen im selben Release raus, Backend zuerst. Ein älteres
  Frontend schickt Zahlen und bekommt `ANFRAGE_UNGUELTIG`.
- Die Request-DTOs der Verträge haben `String`-Felder; Schnittstellen wie `Preisangabe` liefern den Wert zusätzlich
  als `BigDecimal` (`…AlsZahl()`), damit Regeln und Berechnung unverändert mit Zahlen arbeiten.
- Neue Fachmodule mit Dezimalwerten nehmen in Anfragen `String` mit `Dezimalzahl` (in `Preisbetrag` schon enthalten)
  und setzen in Antworten die Stellen der Währung; ein Test über die OpenAPI meldet jede JSON-Zahl, die kein
  `integer` ist.
