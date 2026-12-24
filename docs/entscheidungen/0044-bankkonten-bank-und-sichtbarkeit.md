# 0044 Bankkonten: Bank aus dem Bankkatalog, Sichtbarkeit an einer Stelle

**Status:** angenommen, 2026-12-24 ([#318](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/318))

## Kontext

Ein Bankkonto gehört zu einer Bank. ING, Deutsche Bank und FNZ stehen im Bankkatalog der Bibliothek
Kontoauszug-Import ([0043](0043-kontoauszuege-in-kotlin-bibliothek.md)). Der Katalog ermittelt aus der Bankleitzahl
einer deutschen IBAN die Bank und nennt die Formate, die sich lesen lassen. Daneben gibt es Banken, die nicht im
Katalog stehen. Deren Auszüge lassen sich nicht lesen, Buchungen erfasst der Nutzer von Hand. Ob Bank und IBAN
zusammenpassen, prüft nur das Backend, damit die Bankleitzahlen nicht in der SPA stehen.

0043 sieht vor, dass nur das Paket `kontoimport` die Bibliothek aufruft. Den Katalog braucht aber schon das Anlegen
eines Bankkontos, lange bevor es einen Kontoimport gibt.

Jedes Bankkonto hat einen Inhaber und eine Sichtbarkeit. Ein privates Konto sieht nur sein Inhaber, auch nicht in
Summen (Spec, KA-9). Vorerst hat jeder Haushalt nur ein Mitglied (HR-9). Mit mehreren Mitgliedern
([#15](https://github.com/bjoernb94/Haushaltsbuch-Backend/issues/15)) darf trotzdem keine Stelle ein privates
Konto eines anderen ausliefern: kein Endpunkt, keine Summe, keine Bankauswahl und kein Datenexport. Den Export stellt ein
Job ohne Request zusammen, er kennt den angemeldeten Nutzer also nicht.

## Entscheidung

- **Bank als Schlüssel oder Name:** Eine bekannte Bank wird mit ihrem Schlüssel aus dem Katalog gespeichert, also mit
  dem Namen der Konstante, z.&nbsp;B. `ING` (`bankkonto.bank_schluessel`). Der Anzeigename kommt immer aus der
  Bibliothek. Eine andere Bank wird mit ihrem Namen gespeichert (`bankkonto.bank_name`), genau eins von beiden. In der
  API ist die Bank ein Objekt mit `schluessel` und `name`, wie bei den Vertragskategorien. Der Schlüssel ist ein
  String, kein Enum der OpenAPI: Eine neue Bank kommt mit einer neuen Version der Bibliothek, ohne Änderung an Backend
  und SPA.
- **Katalog nur über `finanzen.bank`:** `finanzen.bank.Banken` ruft den Katalog auf und gibt eigene Typen zurück
  (`Bank`, `Dateiformat`). Das ersetzt aus 0043 die Regel, dass nur `kontoimport` die Bibliothek aufruft, für den
  Katalog. Das Lesen der Auszüge bleibt in `kontoimport`.
- **Bank und IBAN beim Speichern:** Zu einer deutschen IBAN muss die gewählte Bank passen. Bei IBANs anderer Länder
  prüft das Backend nur die Prüfsumme, weil der Katalog für sie keine Bankleitzahlen kennt.
- **Sichtbarkeit an einer Stelle:** Ein Spring-Data-Repository bietet sonst `findAll` und `findById` ohne Bedingung.
  Darum ist `BankkontoRepository` kein `JpaRepository`. Es liest nur mit der Bedingung „eigenes, gemeinsames oder
  freigegebenes Konto“. Alle Lesezugriffe gehen über `SichtbareBankkonten`, auch die späteren Themen Buchungen und
  Kontoimport. Ohne Filter laufen nur zwei Zugriffe: die Prüfung, ob die IBAN im Haushalt schon vergeben ist (KA-10),
  und das Löschen mit dem Haushalt.
- **Export mit Nutzer:** `shared.export.Exportquelle#dateien` bekommt neben dem Haushalt den Nutzer, der den Export
  angefordert hat. Der Export enthält die Bankkonten, die dieser Nutzer sieht. Statt der Keycloak-ID des Inhabers steht
  dort `DU`, `GEMEINSAM` oder `ANDERES_MITGLIED`.
- **Module nur mit Annotation:** Die Bibliothek liegt im Paket `de.bochmann.haushaltsbuch.kontoauszug`. Spring
  Modulith hielte sie deshalb für ein Modul. Module sind jetzt nur Pakete mit `@ApplicationModule`
  (`spring.modulith.detection-strategy: explicitly-annotated`), und das sind alle bisherigen.

## Folgen

- Ein Tippfehler im Namen einer bekannten Bank erzeugt keine zweite Gruppe: Ein freier Name, der eine bekannte Bank
  meint, ist ein Feldfehler. Andere Banken werden ohne Groß- und Kleinschreibung zusammengefasst.
- Prüft eine spätere Version der Bibliothek Bankleitzahlen anders, ändert das gespeicherte Konten nicht. Die Regel
  greift erst beim nächsten Speichern, weil es keine Aggregatregel ist.
- Wer an `BankkontoRepository` eine Methode ohne die Bedingung ergänzt, umgeht die Sichtbarkeit. Der Modultest mit zwei
  Mitgliedern (`BankkontoControllerTests`) zeigt, dass Liste, Abruf und Bankauswahl private Konten anderer
  auslassen. `DatenexportJobTests` zeigt dasselbe für den Export.
- Jede `Exportquelle` bekommt den Nutzer, auch wenn sie ihn nicht braucht (Verträge, Haushalt).
- Ein neues Modul braucht `@ApplicationModule` in seiner `package-info.java`, sonst ist es keins. Das steht schon in
  der Checkliste für neue Fachmodule.
