# 0052 Alle Salden eines Kontos in einer Tabelle

**Status:** angenommen, 2026-12-27 ([#325](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/325)); ersetzt
in [0045](0045-kontostand-aus-bekanntem-kontostand.md) den einen bekannten Kontostand je Konto; „KS-12 beim
Speichern“ ersetzt durch [0053](0053-import-als-ganzes-loeschen.md): Ersetzte Salden bleiben gespeichert

## Kontext

Bisher gab es höchstens einen bekannten Kontostand je Konto (`bankkonto_kontostand`,
[0045](0045-kontostand-aus-bekanntem-kontostand.md)), die Salden der Auszüge lagen am `kontoauszug`. Mit der Übernahme
eines Imports braucht die Berechnung ([0050](0050-salden-der-auszuege-als-kette.md)) alle Salden eines Kontos:
Anfangs- und Endsaldo jedes Auszugs, einen in der Vorschau eingegebenen Endsaldo und den Kontostand vor der ersten
Buchung (BE-6). Es kann mehrere eingegebene geben. Antwortet der Nutzer beim Kontostand-Vergleich mit „Nein“ (KS-13),
muss der alte Saldo bleiben, sonst ließe sich der Unterschied nicht als Ausgleich zeigen. Verteilt auf zwei Tabellen
müsste jede Leseseite beide zusammensetzen, und KS-12 (ein Saldo aus einem Auszug ersetzt einen eingegebenen) wäre
eine Regel über zwei Module.

Die Übernahme selbst muss dasselbe speichern, was die Vorschau zeigt; sonst stimmen Kontostand, Stand und Kennzeichen
danach nicht mit ihr überein.

## Entscheidung

- **Eine Tabelle:** `bankkonto_kontostand` heißt `bankkonto_saldo` (`finanzen.saldo.Saldo`). Jede Zeile ist ein
  Kontostand am Ende eines Tags mit `quelle` (`AUSZUG`, `EINGABE`), bei einem Auszug mit `kontoauszug_id` und `art`
  (`ANFANGSSALDO` am Tag vor `von`, `ENDSALDO` am Tag `bis`). Höchstens einer ohne Auszug je Konto, je Auszug
  höchstens einer je Art. Der neueste Saldo ist der bekannte Kontostand; bei gleichem Tag gewinnt der aus dem Auszug.
- **Am Kontoauszug nur bis zur Übernahme:** Die gelesenen Salden bleiben in `kontoauszug.anfangssaldo` und `endsaldo`,
  solange der Import offen ist, wie die gelesenen Zeilen. Die Übernahme kopiert sie nach `bankkonto_saldo` und leert
  sie; danach hat der Auszug nur noch seinen Zeitraum, bei einer CSV ohne Zeitraum den ihrer Buchungen (KS-15).
- **Eigenes Thema `finanzen.saldo`:** Der Saldo ist eine eigene Entity, kein Teil der Buchung, und bekommt deshalb ein
  eigenes Paket neben `finanzen.buchung` („Aufbau eines Fachmoduls“ in `docs/entwicklung.md`). Buchungen und
  Kontoimport lesen und ändern Salden nur über die Fassade `finanzen.saldo.Kontosalden`; Entity und Repository sind
  nicht öffentlich. `saldo` kennt weder `buchung` noch `kontoimport`.
- **Verweis auf den Auszug umgekehrt:** `finanzen.saldo` braucht den Zeitraum der übernommenen Auszüge, die Tabelle
  gehört aber `finanzen.kontoimport`. `finanzen.saldo.Auszugsabfrage` ist die Schnittstelle,
  `finanzen.kontoimport.auszug.Kontoauszuege` setzt sie um, wie `finanzen.bankkonto.inhalt.Importabfrage`.
- **KS-12 beim Speichern:** Die Übernahme löscht eingegebene Salden am Tag des neuesten Saldos aus einem Auszug oder
  davor. Ein neuerer eingegebener bleibt (KS-13). „Konto bearbeiten“ korrigiert den eingegebenen nur, wenn er der
  neueste ist (KB-7).
- **Ein Plan aus der Vorschau:** `finanzen.kontoimport.vorschau.Vorschauberechnung` liefert neben der Vorschau einen
  `Uebernahmeplan`: neue Buchungen mit ihren Dateien, Zusammenführungen mit Buchungen von Hand, Zuordnungen schon
  vorhandener Buchungen, zu löschende Buchungen und die Salden je Datei. `finanzen.buchung.Buchungsuebernahme` setzt
  die Buchungen um, `Kontosalden.auszuegeUebernehmen` die Salden. Es gibt keine zweite Rechnung, die von der Vorschau abweichen könnte.
- **Eine Transaktion, Prüfungen zuerst:** Die Übernahme sperrt die Zeile des Kontos. Sie speichert die mitgeschickten
  Entscheidungen und prüft dann Buchungsstand, Kontostand-Frage und neue Buchungen, bevor sie das Konto ändert. Eine
  Ablehnung (`VORSCHAU_VERALTET`, Feldfehler, `KEINE_NEUEN_BUCHUNGEN`) rollt die Entscheidungen deshalb nicht zurück,
  jeder andere Fehler alles.
- **Zuordnung statt Kopie:** Eine Buchung kennt ihre Auszüge (`buchung_kontoauszug`, auch mehrere). Eine
  zusammengeführte Buchung von Hand wird eine aus dem Import und behält Tag und Verwendungszweck von Hand
  (`urspruengliches_datum`, `urspruenglicher_verwendungszweck`, IL-4). Eine Buchung, deren Auszug keinen Namen nennt,
  hat keinen; die Regel „Name Pflicht“ gilt nur noch für Buchungen von Hand.

## Folgen

- Die Leseseiten (`Buchungsauswertung`, Vorschau, Buchungsliste) bekommen alle Salden als `finanzen.saldo.Salden`
  und rechnen wie bisher.
- Import löschen (IL-6) kann über `kontoauszug_id` die Salden und Zuordnungen eines Auszugs entfernen und die
  ursprünglichen Angaben zurückschreiben; die Fremdschlüssel löschen mit.
- Im Datenexport heißt `bekannte_kontostaende` jetzt `salden`, dazu kommen `buchungen_kontoauszuege` und
  `kontoauszuege`. Die Formatversion bleibt 1, weil der Export mit Buchungen noch nicht veröffentlicht war.
- Vor der Übernahme stehen die Salden eines offenen Imports an zwei Stellen. Das ist ein Zwischenstand, der mit dem
  Import verfällt.
