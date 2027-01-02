#!/usr/bin/env python3
"""Legt lokal Testkonten mit Verträgen und Bankkonten an, die alle fachlichen Zustände zeigen.

Arbeitet nur über die öffentliche API, die Daten laufen also durch dieselben Prüfungen wie im
Betrieb. Beliebig oft ausführbar: Vorhandene Konten bleiben, ihre Verträge und Bankkonten samt Buchungen werden
ersetzt. Die Daten hängen vom heutigen Tag ab; erneutes Ausführen bringt den Stand wieder in Ordnung.

Aufruf und Konten: docs/entwicklung.md, Abschnitt „Testkonten“.

Fälle im Konto „alles“. Der Fall steht jeweils in `anbieter`, die einzelnen Verträge nur im Skript:

- Kündigungsart: `KUENDIGEN_BIS` (dringend, nicht dringend; Laufzeitende am Monatsende, dann auch „kündigen bis“ am
  Monatsende; ohne Laufzeitende vom Beginn aus gezählt; monatliche Verlängerung, solange das Laufzeitende noch
  kommt), `MONATLICH_KUENDBAR`, `ENDET`, `KEINE_LAUFZEIT` (ohne Laufzeit, Laufzeitende ohne Verlängerung mit
  abgelaufener Frist), `NICHT_KUENDBAR`, `GEKUENDIGT`, `BEENDET` (`gekuendigtZum` vorbei, Verlängerung `KEINE` mit
  vergangenem Laufzeitende), `STORNIERT`.
- Status: `NICHT_BEGONNEN` (kündbar, schon gekündigt, gekündigt genau zum Beginn), `STORNIERT` (vor dem Beginn
  gekündigt, mit Einmalkosten), dazu `AKTIV`, `GEKUENDIGT` und `BEENDET`.
- Preisliste: frühere, aktuelle und angekündigte Preise, eine Erhöhung am letzten Vertragstag und ein beendeter
  Vertrag, dessen aktueller Preis der am letzten Tag ist.
- Felder: alle Zahlweisen, Kategorien und Zahlungswege; Frist keine, 0, 1 und 3 Monate; mit und ohne Bezeichnung;
  Höchstlängen; optionale Felder alle gefüllt und alle leer.
- Beginn als Anker: Beginn am 31. (Abbuchungen am 31. bzw. Monatsletzten; monatlich kündbar zum 30., im Februar zum
  Monatsletzten), Beginn heute (Kosten im Jahr nur ab heute), Erhöhung ab morgen mit monatlichen Abbuchungen danach
  (`kostenImJahrMitPrognose`; vom 30.12. an liegt keine Abbuchung mehr im Jahr, dann `false`). Ohne eigenen Beginn
  liegt er ein Jahr zurück im Raster von heute + 9 Tagen.
- Anteil: geteilte Verträge mit 50 % und 33,3 % sowie einer mit 100 % (zählt wie ohne Anteil).
- Fremdwährungen: je ein Vertrag in USD und in ISK (ohne Nachkommastellen); die Übersicht rechnet sie mit den Kursen
  der EZB in EUR um, das Backend braucht dafür Internet.
- Einmalkosten: im laufenden Jahr, im Vorjahr und im nächsten Jahr (zählen nicht zu `einmalkostenImJahr`), einmal
  bei einem geteilten Vertrag.
- Vergangene Erhöhungen: ein Vertrag seit fünf Jahren mit jährlich +2 %; das Speichern legt fünf automatische Preise
  an (100 → 110,40 €), die Prognose rechnet darauf weiter (#159).
- Preissteigerung: in Prozent und als Betrag, in allen Rhythmen, mit vergangener „nächster Erhöhung“, bei einem
  geteilten Vertrag und zusammen mit einer angekündigten Erhöhung der Preisliste (`ANGEKUENDIGT` vor `PROGNOSE`, die
  Prognose rechnet vom angekündigten Preis weiter); bei einem gekündigten Vertrag (Prognose nur bis zum Ende), einem
  beendeten und einem stornierten (keine Prognose); einmal ohne Erinnerung ans Sonderkündigungsrecht.
- Preisgarantie: laufend bei Steigerung als Betrag und in Prozent, abgelaufen (ändert nichts).
- Wiederaufnahme (#166): über den Sommer gekündigt und wieder aufgenommen (eine Unterbrechung), nahtlos ohne
  Unterbrechung, wieder ab in 30 Tagen mit neuem Betrag (`UNTERBROCHEN`, `WIEDER_AB`), ein nicht kündbarer nach
  einer Trennung; dazu ein beendeter nicht kündbarer, der sich wieder aufnehmen lässt.

Kategorien (#34) in allen Konten mit Vertragsbereich: eine eigene („Haustiere“, die der Fall „Geteilt – 100 %“
nutzt), eine umbenannte Standardkategorie (`WOHNEN` heißt „Miete und Nebenkosten“) und eine ausgeblendete
(`KLEIDUNG`, behält ihren Schlüssel). Das Skript prüft danach Name, Schlüssel und `ausgeblendet` im Katalog und bei
der eigenen die Zahl ihrer Verträge in `nutzung`.

Bankkonten im Konto „alles“ (#318): je eins bei ING (Girokonto, Tagesgeld mit Zinssatz und IBAN in Vierergruppen
und klein, Festgeld mit niederländischer IBAN) und Deutscher Bank, dazu andere Banken (Sparkonto bei einer Sparkasse,
Girokonto in USD mit britischer IBAN, Girokonto in ISK mit isländischer IBAN). Das Skript prüft die bereinigte IBAN,
den Zinssatz mit zwei Nachkommastellen, die leeren berechneten Felder, die Gruppen je Bank alphabetisch mit den Konten
nach Name und die Auswahl der Banken.

Buchungen von Hand (#320, #321, #409), jeweils die erste mit dem Kontostand davor:

- ING-Haushaltskonto: gut ein Jahr Alltag über den Jahreswechsel, gut 200 Buchungen; der Anfangsbestand allein im
  Monat vor der ersten Buchung (ein Monat nur mit ihm, `ersterMonat`), ein Monat ohne Buchung (wählbar, ohne Punkt in
  `monateMitBuchungen`), einer mit nur einer Buchung (`summe` `null`), einer mit negativer Summe, einer mit mehr als 50
  Buchungen, mehrere Buchungen an einem Tag (heute drei); Beträge von 0,01 bis 12.345,67, für die Suche 42,00, 42,50,
  420,00, 4.250,00 sowie 0,42 und 142,00 (keine Treffer für `42`); Texte mit Umlauten, in Großbuchstaben, mit `%` und
  `_`, Name und Verwendungszweck in Höchstlänge, mit und ohne Verwendungszweck.
- ING-Gemeinschaftskonto: eine realistische Menge, drei Jahre Alltag eines Paars mit Kind, gut 1.700 Buchungen (gut
  45 im Monat; feste Posten, Einkäufe, Jährliches, Übertrag des Überschusses auf die Rücklagen), zufällig, aber für
  denselben Tag immer gleich; die Suche nach „kartenzahlung“ hat mehr als 200 Treffer (`weitereTreffer`).
- Gehalt (Deutsche Bank): eine einzige Buchung, Kontostand negativ; die Löschvorschau hat keinen Kontostand danach.
- Reisekasse (USD) und Island (ISK, ohne Nachkommastellen): wenige Buchungen im Vormonat, der laufende Monat ist leer
  (`einnahmen` und `ausgaben` `0`).
- Die übrigen Konten bleiben ohne Buchungen („Noch keine Buchungen“: `monate` leer, Grenzen `null`).

Das Skript prüft Kontostand, `anzahlBuchungen`, `ersterBuchungstag` und `eingegebenerKontostand`, jeden wählbaren
Monat einzeln (Summen, Einnahmen und Ausgaben, Reihenfolge, Felder, Anfangsbestand), die Monatswahl (`ersterMonat`,
`letzterMonat`, `laufenderMonat`, `monateMitBuchungen`; ohne `monat` der laufende, davor und danach die Grenze), die
Konten ohne Buchungen und im Haushalts- und im Gemeinschaftskonto die Suche nach Text, Betrag und Datum gegen die
Regeln der API, auch mit mehr als 200 Treffern.

Kategorien an Buchungen (#417) im Haushaltskonto: Gehalt, Miete (die umbenannte Standardkategorie, wo es sie gibt),
Wocheneinkauf, Streaming, Mobilfunk, Tankstelle und Restaurant haben eine Kategorie von Hand, die Erstattung der
Nebenkosten (eine Einnahme) steht in der Ausgabenkategorie `WOHNEN`, der Wintermantel in der ausgeblendeten
(`KLEIDUNG`: zum Erfassen kurz eingeblendet, wie eine nach der Zuordnung ausgeblendete; für „(ausgeblendet)“ im Filter
nach Kategorie, #418); alle anderen Buchungen sind offen. Das Skript prüft Kategorie und Herkunft in der Antwort des
Erfassens und die Zahl der Buchungen je Kategorie in `nutzung`.

Für jeden Fall prüft das Skript `art`, `status`, `dringend`, `vertragsende`, die `art` der Preiszeilen, wo angegeben
`kuendigung.zum`, `kuendigung.kuendigenBis`, den aktuellen `betrag` und `kostenImJahr`, `berechnet.einmalkosten`,
die Prognosepreise (drei, am Vertragsende weniger) samt nächster Preisänderung (wo angegeben mit Terminen und
Beträgen, `kostenImJahrMitPrognose`), ob es `eigenerAnteil` und `wiederaufnahme` gibt und wie viele Unterbrechungen,
in der Übersicht `hatAnteile`, `hatNichtBegonnene`, `einmalkostenImJahr`, `umgerechnet`, `unvollstaendig`,
`kursVom`, `laufendeVertraege` und `kostenImJahrMitPrognose` (beide aus den Werten der Liste) und in Konten ohne
Fremdwährung `kostenProMonat` und `kostenImJahr` (aus `betrag`, `berechnet.kostenImJahr` und `anteilProzent` der
Liste, wie das Backend erst die Summe gerundet; umgerechnete Summen nicht, dafür bräuchte es die Kurse der EZB), und
bricht bei einer Abweichung ab, ebenso wenn eine Feldvariante (auch ein Rhythmus der Preissteigerung) fehlt oder ein
vorhandenes Konto andere Komponenten hat. Am Ende gibt es je Konto eine Tabelle aus. Es läuft nicht in der CI, weil
es ein echtes Keycloak braucht.

Nicht abgedeckt, weil sich das nicht mit Testdaten herstellen lässt: Datenbank, Keycloak oder Backend nicht
erreichbar; Komponente zur Laufzeit abbestellt (#3); falsches Passwort, Feldfehler, Konflikt 409; private Bankkonten
anderer Mitglieder und Konten, die der Nutzer nur ansieht (es gibt nur Haushalte mit einer Person, #15); Buchungen aus
Kontoauszügen, Ausgleiche, Buchungen nach heute und `NOCH_NICHT_IM_AUSZUG` (noch kein Import im Skript, #410);
gesperrtes Konto und Keycloak-Pflichtschritte; EZB nicht erreichbar (`unvollstaendig`); ein Haushalt in einer anderen
Währung als EUR.
"""

# Typangaben wie „str | None“ erst ab Python 3.10; so läuft das Skript auch mit dem Python 3.9 von macOS.
from __future__ import annotations

import argparse
import calendar
import json
import random
import sys
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta
from decimal import ROUND_HALF_UP, Decimal
from http.cookies import SimpleCookie
from zoneinfo import ZoneInfo

# Nur für die lokale Umgebung; nirgends sonst verwenden.
PASSWORT = "Testkonto-1!"

LOKALE_HOSTS = {"localhost", "127.0.0.1", "::1"}

STANDARD_URL = "http://localhost:8080"

ALLE_KOMPONENTEN = {"FINANZUEBERSICHT", "VERTRAGSUEBERSICHT", "VERSORGUNGSVERTRAEGE", "PORTFOLIO"}

ALLE_ZAHLWEISEN = {"MONATLICH", "VIERTELJAEHRLICH", "HALBJAEHRLICH", "JAEHRLICH"}

ALLE_ZAHLUNGSWEGE = {"LASTSCHRIFT", "KREDITKARTE", "PAYPAL", "WERO", "UEBERWEISUNG", "DAUERAUFTRAG"}

ALLE_KATEGORIEN = {"STREAMING_ABOS", "SOFTWARE_APPS", "VERSICHERUNG", "MOBILFUNK_INTERNET", "MITGLIEDSCHAFTEN",
                   "GEBUEHREN_BEITRAEGE", "SONSTIGES"}

ALLE_RHYTHMEN = {"VIERTELJAEHRLICH", "HALBJAEHRLICH", "JAEHRLICH", "ZWEIJAEHRLICH", "DREIJAEHRLICH"}

# Kategorien, die das Skript einrichtet (#34): eine eigene, eine umbenannte Standardkategorie, eine ausgeblendete.
EIGENE_KATEGORIE = "Haustiere"
UMBENANNT = ("WOHNEN", "Miete und Nebenkosten")
AUSGEBLENDET = "KLEIDUNG"

# So viele Kündigungsfristen nennt die Übersicht höchstens (Vertragsuebersicht.FRISTEN).
FRISTEN_IN_UEBERSICHT = 4

# Bekannte Banken des Bankkatalogs in seiner Reihenfolge (GET /api/finanzen/banken).
BEKANNTE_BANKEN = ["ING", "DEUTSCHE_BANK", "FNZ"]


def iban(land, bban):
    """IBAN mit Prüfziffern nach ISO 13616; die Kontonummern sind ausgedacht."""
    # BBAN + Land + "00" als Zahl (A = 10 … Z = 35), Prüfziffern 98 minus Rest modulo 97.
    zahl = "".join(str(int(zeichen, 36)) for zeichen in bban + land + "00")
    return f"{land}{98 - int(zahl) % 97:02d}{bban}"


def deutsche_iban(bankleitzahl, kontonummer):
    return iban("DE", f"{bankleitzahl}{kontonummer:010d}")


def eingetippt(iban):
    """In Vierergruppen und klein, wie ein Nutzer sie eintippen darf."""
    return " ".join(iban[i:i + 4] for i in range(0, len(iban), 4)).lower()


def bankkonto(bank_schluessel, bank_name, name, kontotyp, iban, zinssatz=None, waehrung="EUR"):
    return {"bankSchluessel": bank_schluessel, "bankName": bank_name, "name": name, "kontotyp": kontotyp,
            "waehrung": waehrung, "iban": iban, "zinssatz": zinssatz}


HAUSHALTSKONTO = bankkonto("ING", None, "Haushaltskonto", "GIROKONTO", deutsche_iban("50010517", 1234567890))
GEMEINSCHAFTSKONTO = bankkonto("ING", None, "Gemeinschaftskonto", "GIROKONTO", deutsche_iban("50010517", 1234567892))
GEHALTSKONTO = bankkonto("DEUTSCHE_BANK", None, "Gehalt", "GIROKONTO", deutsche_iban("10070000", 1234567))
REISEKASSE = bankkonto(None, "Wise", "Reisekasse", "GIROKONTO", "GB82WEST12345698765432", waehrung="USD")
ISLANDKONTO = bankkonto(None, "Landsbankinn", "Island", "GIROKONTO", iban("IS", "0159260076545510730339"),
                        waehrung="ISK")

BANKKONTEN = [
    HAUSHALTSKONTO,
    GEMEINSCHAFTSKONTO,
    bankkonto("ING", None, "Rücklagen", "TAGESGELD", eingetippt(deutsche_iban("50010517", 1234567891)), "2.25"),
    bankkonto("ING", None, "Festgeld 2027", "FESTGELD", "NL20INGB0001234567", "3"),
    GEHALTSKONTO,
    bankkonto(None, "Sparkasse KölnBonn", "Notgroschen", "SPARKONTO", deutsche_iban("37050198", 1234567), "0.5"),
    REISEKASSE,
    ISLANDKONTO,
]


@dataclass
class Buchung:
    """Eine Buchung von Hand, wie sie das Skript erfasst."""

    tag: date
    richtung: str
    betrag: str
    name: str
    verwendungszweck: str | None = None
    # Schlüssel einer Standardkategorie, die die Buchung von Hand bekommt; None: offen.
    kategorie: str | None = None

    @property
    def mit_vorzeichen(self):
        return Decimal(self.betrag) if self.richtung == "EINNAHME" else -Decimal(self.betrag)


@dataclass
class Buchungsplan:
    """Die Buchungen eines Bankkontos in der Reihenfolge des Erfassens; die erste nennt den Kontostand davor."""

    bankkonto: dict
    kontostand_davor: str
    buchungen: list
    # Ein Monat ohne Buchung, den die Liste trotzdem liefert (siehe pruefe_buchungsliste).
    luecke: date | None = None
    # Suchen, die das Skript in diesem Konto prüft (siehe pruefe_suche).
    suchen: list = field(default_factory=list)


def monatsanfang(heute, zurueck):
    """Erster Tag des Monats `zurueck` Monate vor dem von heute."""
    jahr, monat = divmod(heute.year * 12 + heute.month - 1 - zurueck, 12)
    return date(jahr, monat + 1, 1)


def haushaltskonto_buchungen(heute):
    """Gut ein Jahr Alltag im ING-Haushaltskonto (Fälle im Kopf des Skripts), älteste zuerst.

    Monate rückwärts ab heute: 14 der erste (seine erste Buchung am 1., der Anfangsbestand also allein im Monat davor),
    10 mit negativer Summe, 8 mit nur einer Buchung, 7 ohne Buchung, 4 mit mehr als 50 Buchungen. Im laufenden Monat
    nur Tage bis heute, darunter drei Buchungen heute.
    """
    buchungen = []

    def buchen(tag, richtung, betrag, name, verwendungszweck=None, kategorie=None):
        if tag <= heute:
            buchungen.append(Buchung(tag, richtung, betrag, name, verwendungszweck, kategorie))

    for zurueck in range(14, -1, -1):
        anfang = monatsanfang(heute, zurueck)
        am = anfang.replace
        if zurueck == 7:
            continue
        if zurueck == 8:
            buchen(am(day=12), "AUSGABE", "389.40", "Kfz-Versicherung", "Jahresbeitrag")
            continue
        buchen(am(day=1), "EINNAHME", "3250.00", "Gehalt", f"Lohn/Gehalt {anfang:%m/%Y}", "GEHALT")
        buchen(am(day=1), "AUSGABE", "1180.00", "Miete", "Miete Wohnung Lindenstraße 12", "WOHNEN")
        buchen(am(day=3), "AUSGABE", "85.00", "Stadtwerke", "Abschlag Strom und Gas")
        buchen(am(day=5), "AUSGABE", "19.99", "Mobilfunk", kategorie="MOBILFUNK_INTERNET")
        buchen(am(day=8), "AUSGABE", "13.99", "Streaming", kategorie="STREAMING_ABOS")
        for woche, tag_im_monat in enumerate((4, 11, 18, 25)):
            cent = (zurueck * 7 + woche * 13) % 60 * 100 + (zurueck * 37 + woche * 11) % 100
            buchen(am(day=tag_im_monat), "AUSGABE", f"{Decimal(4000 + cent) / 100:.2f}", "REWE Markt",
                   "Wocheneinkauf", "LEBENSMITTEL")
        buchen(am(day=15), "AUSGABE", f"{55 + zurueck % 4 * 3}.30", "Tankstelle", kategorie="MOBILITAET")
        buchen(am(day=20), "AUSGABE", "6.80", "Bäckerei Müller")
        buchen(am(day=27), "AUSGABE", f"{38 + zurueck % 5 * 4}.50", "Restaurant", kategorie="FREIZEIT")
        if zurueck == 10:
            buchen(am(day=16), "AUSGABE", "2480.00", "Autowerkstatt", "Reparatur Kupplung")
            buchen(am(day=17), "AUSGABE", "1650.00", "Zahnarzt", "Eigenanteil Krone")
        if zurueck == 4:
            for nummer in range(48):
                buchen(am(day=6 + nummer % 14), "AUSGABE", f"{4 + nummer % 9}.{nummer * 7 % 100:02d}",
                       ("Eisdiele", "Fähre", "Supermercato", "Parkplatz")[nummer % 4], "Urlaub Gardasee")
        if zurueck == 5:
            buchen(am(day=28), "EINNAHME", "12345.67", "Bonuszahlung", "Jahresbonus")
        if zurueck == 3:
            buchen(am(day=9), "AUSGABE", "4250.00", "Gebrauchtwagen", "Anzahlung")
            buchen(am(day=10), "AUSGABE", "0.42", "Parkuhr")
        if zurueck == 2:
            buchen(am(day=12), "AUSGABE", "1.23", "N" * 200, "V" * 500)
            buchen(am(day=13), "EINNAHME", "0.01", "Zinsen")
            buchen(am(day=14), "AUSGABE", "142.00", "Wintermantel", kategorie=AUSGEBLENDET)
        if zurueck == 1:
            buchen(am(day=6), "AUSGABE", "42.50", "Fahrradschloss")
            buchen(am(day=7), "AUSGABE", "420.00", "Waschmaschine", "Rabatt 10% auf_alles")
        if zurueck == 0:
            buchen(heute - timedelta(days=10), "AUSGABE", "42.00", "Konzertkarten", "Reihe 3, Platz 12")
            buchen(heute - timedelta(days=5), "EINNAHME", "100.50", "Erstattung Nebenkosten", kategorie="WOHNEN")
            for name, betrag in (("Kiosk", "3.50"), ("Apotheke", "12.95"), ("Wocheneinkauf", "23.45")):
                buchen(heute, "AUSGABE", betrag, name)
    return sorted(buchungen, key=lambda buchung: buchung.tag)


def gemeinschaftskonto_buchungen(heute, kontostand_davor):
    """Drei Jahre Alltag eines Paars mit Kind im ING-Gemeinschaftskonto, älteste zuerst: eine realistische Menge (gut
    45 Buchungen im Monat, zusammen gut 1.700) für Prüfungen mit vielen Monaten und für die Suche mit mehr als 200
    Treffern („Kartenzahlung“).

    Zufällig, aber fest: Derselbe Tag gibt dieselben Buchungen. Feste Posten zu festen Tagen, Einkäufe über den Monat
    verteilt; dazu Jährliches (Versicherungen, Steuererstattung, Nebenkostenabrechnung, Weihnachtsgeld, Urlaub im
    Sommer, Geschenke im Dezember). Was am Monatsletzten über einem Puffer liegt, geht als Übertrag auf die Rücklagen;
    so bleibt der Kontostand gleich, an welchem Tag das Skript auch läuft.
    """
    zufall = random.Random(4711)
    buchungen = []

    def buchen(tag, richtung, betrag, name, verwendungszweck=None):
        if tag <= heute:
            buchungen.append(Buchung(tag, richtung, f"{Decimal(betrag):.2f}", name, verwendungszweck))

    def betrag(von, bis):
        return Decimal(zufall.randint(round(von * 100), round(bis * 100))) / 100

    for zurueck in range(36, -1, -1):
        anfang = monatsanfang(heute, zurueck)
        letzter = calendar.monthrange(anfang.year, anfang.month)[1]
        jahre = (36 - zurueck) // 12

        def am(tag):
            return anfang.replace(day=min(tag, letzter))

        def irgendwann():
            return am(zufall.randint(1, letzter))

        monat = f"{anfang:%m/%Y}"
        # Einnahmen; jedes Jahr etwas mehr Gehalt.
        buchen(am(28), "EINNAHME", Decimal("2875.40") * Decimal("1.03") ** jahre,
               "Musterwerk GmbH", f"Lohn/Gehalt {monat}")
        buchen(am(30), "EINNAHME", Decimal("1648.15") * Decimal("1.025") ** jahre, "Stadt Musterhausen",
               f"Bezüge {monat} Teilzeit")
        buchen(am(5), "EINNAHME", (Decimal("250"), Decimal("255"), Decimal("259"), Decimal("259"))[jahre],
               "Familienkasse", "Kindergeld")
        # Feste Ausgaben.
        buchen(am(1), "AUSGABE", "1350.00" if zurueck > 18 else "1420.00", "Hausverwaltung Schmidt",
               "Miete inkl. NK-Vorauszahlung Ahornweg 7")
        buchen(am(1), "AUSGABE", "212.00", "Kita Sonnenschein", f"Elternbeitrag {monat}")
        buchen(am(3), "AUSGABE", "39.99", "Glasfaser Nord", "Internet")
        buchen(am(5), "AUSGABE", "17.99", "Mobilfunk Anna")
        buchen(am(5), "AUSGABE", "24.99", "Mobilfunk Jonas")
        buchen(am(8), "AUSGABE", "13.99", "Streaming")
        buchen(am(9), "AUSGABE", "10.99", "Musikdienst")
        buchen(am(15), "AUSGABE", "96.00" if zurueck > 12 else "104.00", "Stadtwerke Musterhausen",
               "Abschlag Strom und Gas")
        buchen(am(15), "AUSGABE", "78.20", "Lebensversicherung AG", "Berufsunfähigkeit")
        buchen(am(20), "AUSGABE", "35.00", "Sportverein TSV", "Mitgliedsbeitrag Familie")
        if anfang.month in (1, 4, 7, 10):
            buchen(am(1), "AUSGABE", "142.30", "Kfz-Versicherung", "Beitrag Quartal")
        if anfang.month in (2, 5, 8, 11):
            buchen(am(15), "AUSGABE", "55.08", "Rundfunkbeitrag", "Beitrag Quartal")
        if anfang.month == 1:
            buchen(am(2), "AUSGABE", "68.50", "Haftpflichtversicherung", "Jahresbeitrag")
            buchen(am(2), "AUSGABE", "96.40", "Hausratversicherung", "Jahresbeitrag")
            buchen(am(14), "AUSGABE", "112.00", "Stadt Musterhausen", "Kfz-Steuer")
        # Einkäufe über den Monat.
        for _ in range(zufall.randint(9, 13)):
            markt = zufall.choice(("REWE Markt", "REWE Markt", "EDEKA Center", "ALDI SÜD", "Lidl"))
            buchen(irgendwann(), "AUSGABE", betrag(12, 135), markt, "Kartenzahlung")
        for _ in range(zufall.randint(2, 4)):
            buchen(irgendwann(), "AUSGABE", betrag(6, 48), "dm-drogerie markt", "Kartenzahlung")
        for _ in range(zufall.randint(4, 7)):
            buchen(irgendwann(), "AUSGABE", betrag(2.4, 14), "Bäckerei Krume", "Kartenzahlung")
        for _ in range(zufall.randint(2, 3)):
            buchen(irgendwann(), "AUSGABE", betrag(42, 82), zufall.choice(("Aral", "Shell", "Jet")), "Tanken")
        for _ in range(zufall.randint(1, 4)):
            buchen(irgendwann(), "AUSGABE", betrag(24, 96),
                   zufall.choice(("Pizzeria Da Mario", "Lieferdienst", "Gasthaus Linde", "Sushi Bar")))
        for _ in range(zufall.randint(1, 4)):
            buchen(irgendwann(), "AUSGABE", betrag(9, 140), zufall.choice(("Amazon", "Zalando", "Otto")),
                   f"Bestellung {zufall.randint(100000, 999999)}")
        if zufall.random() < 0.4:
            buchen(irgendwann(), "EINNAHME", betrag(15, 70), "Zalando", "Erstattung Rücksendung")
        for _ in range(zufall.randint(1, 2)):
            buchen(irgendwann(), "AUSGABE", zufall.choice(("50", "100", "200")), "Geldautomat", "Bargeldauszahlung")
        for _ in range(zufall.randint(0, 3)):
            buchen(irgendwann(), "AUSGABE", betrag(4, 60), "PayPal", zufall.choice(
                ("Kleinanzeigen", "Spende", "Konzertkarten", "Geburtstagsgeschenk")))
        if zufall.random() < 0.5:
            buchen(irgendwann(), "AUSGABE", betrag(5, 38), "Apotheke am Markt")
        if zufall.random() < 0.3:
            buchen(irgendwann(), "AUSGABE", betrag(30, 90), "Friseur Schnittpunkt")
        # Jährliches.
        if anfang.month == 4:
            buchen(am(18), "AUSGABE" if zurueck % 2 else "EINNAHME", betrag(80, 320), "Hausverwaltung Schmidt",
                   f"Nebenkostenabrechnung {anfang.year - 1}")
        if anfang.month == 6:
            buchen(am(21), "EINNAHME", betrag(650, 1450), "Finanzamt Musterhausen",
                   f"Einkommensteuer {anfang.year - 1} Erstattung")
        if anfang.month == 11:
            buchen(am(28), "EINNAHME", Decimal("1850.00") * Decimal("1.03") ** jahre, "Musterwerk GmbH",
                   "Weihnachtsgeld")
        if anfang.month == 12:
            for geschenk in ("Spielwarenladen Kunterbunt", "Buchhandlung Seite 1", "Amazon", "Weihnachtsmarkt"):
                buchen(am(zufall.randint(1, 22)), "AUSGABE", betrag(20, 160), geschenk, "Weihnachten")
        if anfang.month in (7, 8) and (anfang.month == 7) == (zurueck % 2 == 0):
            buchen(am(2), "AUSGABE", betrag(1100, 1600), "Ferienhaus Ostsee", "Sommerurlaub Restzahlung")
            for _ in range(zufall.randint(6, 10)):
                buchen(am(zufall.randint(10, 24)), "AUSGABE", betrag(8, 75),
                       zufall.choice(("Fischbude Hafen", "Eiscafé Venezia", "Strandkorbvermietung", "Supermarkt")),
                       "Urlaub")
        if zurueck in (30, 17, 6):
            buchen(irgendwann(), "AUSGABE", betrag(380, 890), ("Elektro Meier", "Möbelhaus", "Autowerkstatt Kurz")[
                (30, 17, 6).index(zurueck)])
        kontostand = sum((buchung.mit_vorzeichen for buchung in buchungen), Decimal(kontostand_davor))
        ueberschuss = (kontostand - 5500) // 50 * 50
        if ueberschuss > 0:
            buchen(am(letzter), "AUSGABE", ueberschuss, "Übertrag Rücklagen", f"Sparen {monat}")
    return sorted(buchungen, key=lambda buchung: buchung.tag)


def buchungsplaene(heute):
    """Buchungen der Bankkonten im Konto „alles“; die übrigen Bankkonten bleiben ohne."""
    vormonat = monatsanfang(heute, 1)
    return [
        Buchungsplan(HAUSHALTSKONTO, "1250.00", haushaltskonto_buchungen(heute), luecke=monatsanfang(heute, 7),
                     suchen=[
                         ({"suche": "10%"}, None),
                         ({"suche": "rewe"}, None),
                         ({"suche": "MÜLLER"}, None),
                         ({"suche": "42", "betrag": "42"}, None),
                         ({"betrag": "42."}, None),
                         ({"betrag": "1250"}, None),
                         ({"datum": monatsanfang(heute, 1).isoformat()[:7]}, None),
                         ({"suche": "gibt es nicht"}, 0),
                     ]),
        # Mehr als 200 Treffer: nur die neuesten 200, ohne Anfangsbestand.
        Buchungsplan(GEMEINSCHAFTSKONTO, "3412.58", gemeinschaftskonto_buchungen(heute, "3412.58"),
                     suchen=[({"suche": "kartenzahlung"}, None), ({"suche": "Übertrag"}, None)]),
        # Eine einzige Buchung, Kontostand negativ: Die Löschvorschau hat keinen Kontostand danach.
        Buchungsplan(GEHALTSKONTO, "-82.80", [Buchung(vormonat.replace(day=3), "AUSGABE", "42.00",
                                                      "Kontoführungsgebühr")]),
        Buchungsplan(REISEKASSE, "300.00", [
            Buchung(vormonat.replace(day=10), "AUSGABE", "189.00", "Hotel New York"),
            Buchung(vormonat.replace(day=11), "AUSGABE", "34.00", "Subway", "MetroCard"),
            Buchung(vormonat.replace(day=11), "AUSGABE", "27.50", "Diner"),
            Buchung(vormonat.replace(day=12), "EINNAHME", "50.00", "Erstattung Tom", "Anteil Hotel"),
        ]),
        # Ohne Nachkommastellen.
        Buchungsplan(ISLANDKONTO, "50000", [
            Buchung(vormonat.replace(day=20), "AUSGABE", "9900", "Blaue Lagune"),
            Buchung(vormonat.replace(day=21), "AUSGABE", "690", "Hot Dog"),
        ]),
    ]


class Abbruch(Exception):
    """Etwas stimmt nicht; das Skript endet mit dieser Meldung."""


@dataclass
class Fall:
    """Ein Vertrag und was das Backend dafür berechnen muss."""

    anbieter: str
    art: str
    kategorie: str = "SONSTIGES"
    zahlweise: str = "MONATLICH"
    kuendbar: bool = True
    felder: dict = field(default_factory=dict)
    dringend: bool = False
    # Ohne Angabe AKTIV bzw. bei GEKUENDIGT, BEENDET und STORNIERT wie art.
    status: str | None = None
    # Erwartetes berechnet.kostenImJahr; None prüft es nicht.
    kosten_im_jahr: Decimal | None = None
    # Erwartetes berechnet.kostenImJahrMitPrognose; None prüft es nicht (hängt bei vielen Fällen vom Datum ab).
    mit_prognose: bool | None = None
    # Erwartetes berechnet.kuendigung.zum; None prüft es nicht.
    zum: date | None = None
    # Erwartetes berechnet.kuendigung.kuendigenBis; None prüft es nicht.
    kuendigen_bis: date | None = None
    # Erwartete Art von berechnet.naechstePreisaenderung bei einer Preissteigerung; None: keine Änderung.
    naechste_art: str | None = "PROGNOSE"
    # Erwartete Termine der Prognose (sonst drei beliebige) bzw. ihre Beträge; None prüft sie nicht.
    prognose_ab: list | None = None
    prognose_betraege: list | None = None
    # Erwartete art der Einträge in preise; ohne Angabe genau ein AKTUELL (nur bei Fällen ohne eigene Preisliste).
    preis_arten: list | None = None
    # Erwarteter betrag (aktueller Preis); None prüft ihn nicht.
    aktueller_preis: Decimal | None = None
    # So viele Einträge in preise hat das Backend beim Speichern aus der Preissteigerung angelegt (automatisch).
    automatische: int = 0
    # Nach dem Anlegen wieder aufnehmen (#166): Felder von VertragWiederaufnahme, mindestens datum; die übrigen wie
    # beim Anlegen. None: nicht wieder aufnehmen.
    wiederaufnahme: dict | None = None
    # So viele Unterbrechungen hat der Vertrag danach.
    unterbrechungen: int = 0

    @property
    def erwarteter_status(self):
        if self.status:
            return self.status
        if self.art == "WIEDER_AB":
            return "UNTERBROCHEN"
        return self.art if self.art in ("GEKUENDIGT", "BEENDET", "STORNIERT") else "AKTIV"


@dataclass
class Konto:
    name: str
    komponenten: set
    faelle: list
    # Anzahl in vertraege/uebersicht; None, wenn das Konto den Vertragsbereich nicht gebucht hat.
    fristen_in_uebersicht: int | None
    # Anfragen für POST /api/finanzen/bankkonten; nur mit FINANZUEBERSICHT.
    bankkonten: list = field(default_factory=list)

    @property
    def email(self):
        return f"testkonto.{self.name}@example.org"


class Sitzung:
    """Ein Nutzer: eigene Cookies für Session und CSRF-Token, wie ein eigener Browser."""

    def __init__(self, url):
        self.url = url
        self.cookies = {}

    def anfrage(self, methode, pfad, daten=None):
        """Liefert Status und JSON der Antwort; Fehlerstatus sind hier kein Fehler."""
        if methode != "GET" and "XSRF-TOKEN" not in self.cookies:
            # Nach der Anmeldung ist das Token neu und kommt erst mit der nächsten Antwort.
            self.anfrage("GET", "/actuator/health")
        kopf = {"Accept": "application/json, application/problem+json"}
        if self.cookies:
            kopf["Cookie"] = "; ".join(f"{name}={wert}" for name, wert in self.cookies.items())
        if methode != "GET":
            kopf["X-XSRF-TOKEN"] = self.cookies.get("XSRF-TOKEN", "")
        inhalt = None
        if daten is not None:
            inhalt = json.dumps(daten).encode()
            kopf["Content-Type"] = "application/json"
        anfrage = urllib.request.Request(self.url + pfad, data=inhalt, headers=kopf, method=methode)
        try:
            with urllib.request.urlopen(anfrage, timeout=30) as antwort:
                return self._auswerten(antwort)
        except urllib.error.HTTPError as fehler:
            return self._auswerten(fehler)
        except urllib.error.URLError as fehler:
            raise Abbruch(f"Backend unter {self.url} nicht erreichbar: {fehler.reason}") from fehler

    def _auswerten(self, antwort):
        for zeile in antwort.headers.get_all("Set-Cookie") or []:
            for name, wert in SimpleCookie(zeile).items():
                if wert["max-age"] == "0" or not wert.value:
                    self.cookies.pop(name, None)
                else:
                    self.cookies[name] = wert.value
        text = antwort.read().decode()
        try:
            return antwort.status, json.loads(text) if text else None
        except json.JSONDecodeError:
            return antwort.status, text


def pruefe_lokale_umgebung(url):
    """Die Passwörter stehen hier im Klartext: Gegen etwas anderes als die lokale Umgebung läuft nichts."""
    host = urllib.parse.urlparse(url).hostname
    if host not in LOKALE_HOSTS:
        raise Abbruch(f"Nur für die lokale Umgebung, nicht für {url}.")
    # Die OpenAPI-Beschreibung gibt es nur im dev-Profil; fängt z. B. einen Tunnel auf prod ab.
    status, _ = Sitzung(url).anfrage("GET", "/v3/api-docs")
    if status != 200:
        raise Abbruch(f"{url} läuft nicht im dev-Profil (/v3/api-docs antwortet mit {status}).")


def erwarte(status, erwartet, was, antwort):
    if status != erwartet:
        raise Abbruch(f"{was}: Status {status} statt {erwartet}: {antwort}")


def anmelden(sitzung, konto):
    """Registriert das Konto (Schritt 1, ohne Haushalt) oder meldet es an, wenn es das schon gibt."""
    status, antwort = sitzung.anfrage("POST", "/api/registrierung", {
        "email": konto.email,
        "passwort": PASSWORT,
        "vorname": "Testkonto",
        "name": konto.name,
        "sprache": "de",
        "format": "de-DE",
    })
    if status == 201 and sitzung.anfrage("GET", "/api/nutzer/ich")[0] == 200:
        return "angelegt"
    if status not in (201, 409):
        raise Abbruch(f"{konto.email}: Registrierung ergab Status {status}: {antwort}")
    status, antwort = sitzung.anfrage("POST", "/api/anmeldung", {"email": konto.email, "passwort": PASSWORT})
    if status == 401:
        raise Abbruch(f"{konto.email}: Das Konto gibt es, aber das Passwort stimmt nicht mehr. Konto in Keycloak "
                      "löschen oder Passwort zurücksetzen.")
    if status == 403 and isinstance(antwort, dict) and antwort.get("code") == "KONTO_UNVOLLSTAENDIG":
        raise Abbruch(f"{konto.email}: Das Konto gibt es in Keycloak, aber nicht im Backend. Meist wurde die lokale "
                      "Datenbank zurückgesetzt, Keycloak aber nicht. Konto in Keycloak löschen und das Skript neu "
                      "starten.")
    erwarte(status, 204, f"{konto.email}: Anmeldung", antwort)
    return "vorhanden"


def haushalt_einrichten(sitzung, konto):
    """Schritt 2 der Registrierung, falls er noch fehlt (auch nach einem Abbruch beim letzten Lauf).

    Gibt zurück, ob der Haushalt neu ist.
    """
    status, antwort = sitzung.anfrage("GET", "/api/haushalt")
    if status == 200:
        return False
    if status != 404 or not isinstance(antwort, dict) or antwort.get("code") != "KEIN_HAUSHALT":
        raise Abbruch(f"{konto.email}: Haushalt ergab Status {status}: {antwort}")
    status, antwort = sitzung.anfrage("POST", "/api/haushalt", {
        "waehrung": "EUR",
        "komponenten": sorted(konto.komponenten),
    })
    erwarte(status, 201, f"{konto.email}: Haushalt einrichten", antwort)
    return True


def komponenten_zuruecksetzen(sitzung, konto):
    """Setzt die Komponenten auf den Sollstand, falls sie jemand geändert hat (z. B. in den Einstellungen).

    Gibt zurück, ob sie abwichen.
    """
    status, antwort = sitzung.anfrage("GET", "/api/haushalt")
    erwarte(status, 200, f"{konto.email}: Haushalt", antwort)
    if set(antwort["komponenten"]) == konto.komponenten:
        return False
    status, antwort = sitzung.anfrage("PUT", "/api/haushalt/komponenten", {
        "komponenten": sorted(konto.komponenten),
        "version": antwort["version"],
    })
    erwarte(status, 200, f"{konto.email}: Komponenten zurücksetzen", antwort)
    return True


def vertraege_loeschen(sitzung, konto):
    status, vertraege = sitzung.anfrage("GET", "/api/vertraege")
    erwarte(status, 200, f"{konto.email}: Verträge auflisten", vertraege)
    for vertrag in vertraege:
        pfad = f"/api/vertraege/{vertrag['id']}?version={vertrag['version']}"
        status, antwort = sitzung.anfrage("DELETE", pfad)
        erwarte(status, 204, f"{konto.email}: Vertrag löschen", antwort)


def bereinigt(iban):
    return iban.replace(" ", "").upper()


def ohne_akzente(text):
    """Wie das Backend sortiert: ohne Groß- und Kleinschreibung und Akzente."""
    return "".join(zeichen for zeichen in unicodedata.normalize("NFD", text.casefold())
                   if not unicodedata.combining(zeichen))


def bankkonten_ersetzen(sitzung, konto):
    """Löscht die Bankkonten samt Buchungen, legt sie neu an und prüft Liste und Bankauswahl.

    Liefert die Zeilen der Ausgabe und die IDs der neuen Konten nach bereinigter IBAN.
    """
    status, gruppen = sitzung.anfrage("GET", "/api/finanzen/bankkonten")
    erwarte(status, 200, f"{konto.email}: Bankkonten auflisten", gruppen)
    for bankkonto in (bankkonto for gruppe in gruppen for bankkonto in gruppe["bankkonten"]):
        pfad = f"/api/finanzen/bankkonten/{bankkonto['id']}?version={bankkonto['version']}"
        status, antwort = sitzung.anfrage("DELETE", pfad)
        erwarte(status, 204, f"{konto.email}: Bankkonto {bankkonto['name']} löschen", antwort)
    ids = {}
    for anfrage in konto.bankkonten:
        status, antwort = sitzung.anfrage("POST", "/api/finanzen/bankkonten", anfrage)
        erwarte(status, 201, f"{konto.email}: Bankkonto {anfrage['name']} anlegen", antwort)
        zinssatz = None if anfrage["zinssatz"] is None else f"{Decimal(anfrage['zinssatz']):.2f}"
        erwartet = {"iban": bereinigt(anfrage["iban"]), "zinssatz": zinssatz, "kontostand": None, "stand": None,
                    "buchungenVonHand": 0, "sichtbarFuerHaushalt": False, "bearbeitbar": True}
        abweichend = {feld: antwort[feld] for feld, wert in erwartet.items() if antwort[feld] != wert}
        if abweichend:
            raise Abbruch(f"{konto.email}: Bankkonto {anfrage['name']}: {abweichend} statt {erwartet}")
        ids[antwort["iban"]] = antwort["id"]

    status, gruppen = sitzung.anfrage("GET", "/api/finanzen/bankkonten")
    erwarte(status, 200, f"{konto.email}: Bankkonten auflisten", gruppen)
    banken = [gruppe["bank"]["name"] for gruppe in gruppen]
    if banken != sorted(banken, key=ohne_akzente):
        raise Abbruch(f"{konto.email}: Banken nicht alphabetisch: {banken}")
    zeilen = []
    for gruppe in gruppen:
        namen = [bankkonto["name"] for bankkonto in gruppe["bankkonten"]]
        if namen != sorted(namen, key=ohne_akzente):
            raise Abbruch(f"{konto.email}: Konten bei {gruppe['bank']['name']} nicht nach Name: {namen}")
        zeilen += [(gruppe["bank"]["name"], bankkonto["name"], bankkonto["kontotyp"], bankkonto["iban"])
                   for bankkonto in gruppe["bankkonten"]]
    if sorted(zeile[3] for zeile in zeilen) != sorted(ids):
        raise Abbruch(f"{konto.email}: Bankkonten {sorted(zeile[3] for zeile in zeilen)} statt {sorted(ids)}")

    status, auswahl = sitzung.anfrage("GET", "/api/finanzen/banken")
    erwarte(status, 200, f"{konto.email}: Banken auflisten", auswahl)
    if [bank["schluessel"] for bank in auswahl[:len(BEKANNTE_BANKEN)]] != BEKANNTE_BANKEN:
        raise Abbruch(f"{konto.email}: Bekannte Banken nicht vorne: {auswahl}")
    andere = [bank["name"] for bank in auswahl[len(BEKANNTE_BANKEN):]]
    erwartet = sorted({gruppe["bank"]["name"] for gruppe in gruppen if gruppe["bank"]["schluessel"] is None},
                      key=ohne_akzente)
    if andere != erwartet:
        raise Abbruch(f"{konto.email}: andere Banken {andere} statt {erwartet}")
    return zeilen, ids


def geld(betrag, stellen):
    """Wie das Backend Beträge ausgibt: mit den Nachkommastellen der Währung."""
    return f"{Decimal(betrag):.{stellen}f}"


def nachkommastellen(bankkonto):
    return 0 if bankkonto["waehrung"] == "ISK" else 2


def erwartete_monate(plan, passt=lambda eintrag: True, hoechstens=None):
    """Die Liste, wie das Backend sie liefern muss: Monate neueste zuerst mit Summe, Einnahmen, Ausgaben und Einträgen.

    Ein Eintrag ist (herkunft, datum, richtung, betragMitVorzeichen, name, verwendungszweck); `passt` filtert für die
    Suche, `hoechstens` begrenzt sie auf die neuesten gespeicherten Buchungen, dann ohne Anfangsbestand.
    """
    stellen = nachkommastellen(plan.bankkonto)
    anfangsbestand = ("ANFANGSBESTAND", (plan.buchungen[0].tag - timedelta(days=1)).isoformat(), None,
                      geld(plan.kontostand_davor, stellen), None, None)
    # Neueste zuerst, am selben Tag die zuletzt erfasste; der Anfangsbestand nach den gespeicherten seines Tags.
    gespeicherte = sorted(enumerate(plan.buchungen), key=lambda paar: (paar[1].tag, paar[0]), reverse=True)
    eintraege = [("VON_HAND", buchung.tag.isoformat(), buchung.richtung, geld(buchung.mit_vorzeichen, stellen),
                  buchung.name, buchung.verwendungszweck) for _, buchung in gespeicherte]
    eintraege = [eintrag for eintrag in eintraege if passt(eintrag)]
    if hoechstens is not None and len(eintraege) > hoechstens:
        eintraege = eintraege[:hoechstens]
    elif passt(anfangsbestand):
        eintraege.append(anfangsbestand)
    eintraege.sort(key=lambda eintrag: eintrag[1], reverse=True)
    monate = []
    for eintrag in eintraege:
        if not monate or monate[-1][0] != eintrag[1][:7]:
            monate.append((eintrag[1][:7], []))
        monate[-1][1].append(eintrag)
    return [erwarteter_monat(monat, im_monat, stellen) for monat, im_monat in monate]


def erwarteter_monat(monat, eintraege, stellen):
    """Ein Monat der Liste; Summe ab zwei gespeicherten, Einnahmen und Ausgaben ohne Anfangsbestand (KO-2, KO-8)."""
    betraege = [Decimal(eintrag[3]) for eintrag in eintraege if eintrag[0] == "VON_HAND"]
    return (monat, geld(sum(betraege), stellen) if len(betraege) >= 2 else None,
            geld(sum(betrag for betrag in betraege if betrag > 0), stellen),
            geld(-sum(betrag for betrag in betraege if betrag < 0), stellen), eintraege)


def gelieferte_monate(antwort):
    return [(monat["monat"], monat["summe"], monat["einnahmen"], monat["ausgaben"],
             [(buchung["herkunft"], buchung["datum"], buchung["richtung"], buchung["betragMitVorzeichen"],
               buchung["name"], buchung["verwendungszweck"]) for buchung in monat["buchungen"]])
            for monat in antwort["monate"]]


def vergleiche_monate(was, geliefert, erwartet):
    if geliefert == erwartet:
        return
    for gelieferter, soll in zip(geliefert, erwartet):
        if gelieferter != soll:
            monat, summe, einnahmen, ausgaben, eintraege = gelieferter
            raise Abbruch(f"{was}: Monat {monat} mit Summe {summe}, Einnahmen {einnahmen}, Ausgaben {ausgaben} und "
                          f"{eintraege}\nstatt {soll}")
    raise Abbruch(f"{was}: Monate {[monat[0] for monat in geliefert]} statt {[monat[0] for monat in erwartet]}")


def verschoben(monat, um):
    """Der Monat `JJJJ-MM`, `um` Monate später (negativ: früher)."""
    jahr, rest = divmod(int(monat[:4]) * 12 + int(monat[5:]) - 1 + um, 12)
    return f"{jahr:04d}-{rest + 1:02d}"


def monate_von_bis(erster, letzter):
    """Die Monate `JJJJ-MM` von erster bis letzter, älteste zuerst."""
    monate = [erster]
    while monate[-1] < letzter:
        monate.append(verschoben(monate[-1], 1))
    return monate


def erwartete_monatswahl(plan, heute):
    """ersterMonat, letzterMonat, laufenderMonat und monateMitBuchungen, wie das Backend sie liefern muss (KO-12)."""
    mit_buchungen = [monat for monat, *_ in erwartete_monate(plan)]
    laufender = heute.isoformat()[:7]
    return {"ersterMonat": mit_buchungen[-1], "letzterMonat": max(mit_buchungen[0], laufender),
            "laufenderMonat": laufender, "monateMitBuchungen": mit_buchungen}


def pruefe_monatswahl(was, antwort, erwartet):
    abweichend = {feld: antwort[feld] for feld, wert in erwartet.items() if antwort[feld] != wert}
    if abweichend:
        raise Abbruch(f"{was}: {abweichend} statt {erwartet}")


def pruefe_buchungsliste(sitzung, pfad, plan, heute, was):
    """Ruft jeden wählbaren Monat einzeln ab und prüft Monate, Summen, Einnahmen und Ausgaben, Reihenfolge, Felder und
    die Monatswahl (ADR 0056); ohne `monat` kommt der laufende, außerhalb die Grenze. Liefert die Zahl der Monate."""
    wahl = erwartete_monatswahl(plan, heute)
    status, antwort = sitzung.anfrage("GET", f"{pfad}/buchungen")
    erwarte(status, 200, f"{was}: Buchungen auflisten", antwort)
    pruefe_monatswahl(f"{was}: Buchungen auflisten", antwort, wahl)
    if [monat["monat"] for monat in antwort["monate"]] != [wahl["laufenderMonat"]]:
        raise Abbruch(f"{was}: ohne monat {[monat['monat'] for monat in antwort['monate']]} statt des laufenden")
    nach_monat = {monat[0]: monat for monat in erwartete_monate(plan)}
    stellen = nachkommastellen(plan.bankkonto)
    monate = monate_von_bis(wahl["ersterMonat"], wahl["letzterMonat"])
    for monat in monate:
        status, antwort = sitzung.anfrage("GET", f"{pfad}/buchungen?monat={monat}")
        erwarte(status, 200, f"{was}: Buchungen im Monat {monat}", antwort)
        if antwort["waehrung"] != plan.bankkonto["waehrung"] or antwort["weitereTreffer"]:
            raise Abbruch(f"{was}: Liste {monat} in {antwort['waehrung']}, weitereTreffer {antwort['weitereTreffer']}")
        pruefe_monatswahl(f"{was}: Monat {monat}", antwort, wahl)
        pruefe_felder(was, antwort, plan)
        vergleiche_monate(f"{was}: Monat {monat}", gelieferte_monate(antwort),
                          [nach_monat.get(monat, erwarteter_monat(monat, [], stellen))])
    if plan.luecke and plan.luecke.isoformat()[:7] in nach_monat:
        raise Abbruch(f"{was}: Monat {plan.luecke:%Y-%m} soll keine Buchung haben")
    for monat, grenze in ((verschoben(wahl["ersterMonat"], -1), wahl["ersterMonat"]),
                          (verschoben(wahl["letzterMonat"], 1), wahl["letzterMonat"])):
        status, antwort = sitzung.anfrage("GET", f"{pfad}/buchungen?monat={monat}")
        erwarte(status, 200, f"{was}: Buchungen im Monat {monat}", antwort)
        if [eintrag["monat"] for eintrag in antwort["monate"]] != [grenze]:
            raise Abbruch(f"{was}: monat={monat} liefert {[m['monat'] for m in antwort['monate']]} statt {grenze}")
    return len(monate)


def pruefe_felder(was, antwort, plan):
    """Was sich ändern lässt und das Kennzeichen; am Anfangsbestand die Werte für den Info-Knopf: der Kontostand vor der
    ersten Buchung als Saldo danach."""
    saldo = geld(plan.kontostand_davor, nachkommastellen(plan.bankkonto))
    for buchung in (buchung for monat in antwort["monate"] for buchung in monat["buchungen"]):
        von_hand = buchung["herkunft"] == "VON_HAND"
        erwartet = {"kennzeichen": "VON_HAND_ERFASST" if von_hand else "AUTOMATISCH_BERECHNET",
                    "nameLautBank": None, "nameAenderbar": von_hand, "angabenAenderbar": von_hand,
                    "loeschbar": von_hand}
        if not von_hand:
            erwartet.update({"id": None, "version": None,
                             "berechnung": {"grund": "EINGEGEBENER_KONTOSTAND", "fehltVon": None, "fehltBis": None,
                                            "saldoDavor": None, "saldoDanach": saldo, "datei": None}})
        abweichend = {feld: buchung[feld] for feld, wert in erwartet.items() if buchung[feld] != wert}
        if abweichend:
            raise Abbruch(f"{was}: Buchung {buchung['name']} am {buchung['datum']}: {abweichend} statt {erwartet}")


def pruefe_ohne_buchungen(sitzung, pfad, heute, was):
    """Ohne Buchungen: keine Monate, keine Grenzen, auch mit monat; den laufenden Monat nennt die Antwort trotzdem."""
    for anfrage in ("", f"?monat={heute:%Y-%m}"):
        status, antwort = sitzung.anfrage("GET", f"{pfad}/buchungen{anfrage}")
        erwarte(status, 200, f"{was}: Buchungen auflisten", antwort)
        erwartet = {"monate": [], "ersterMonat": None, "letzterMonat": None, "laufenderMonat": f"{heute:%Y-%m}",
                    "monateMitBuchungen": [], "weitereTreffer": False}
        pruefe_monatswahl(f"{was}: Buchungen auflisten{anfrage}", antwort, erwartet)


HOECHSTENS_TREFFER = 200


def pruefe_suche(sitzung, pfad, plan, heute, was):
    """Sucht nach Text, Betrag und Datum wie die SPA (KO-5) und vergleicht mit den Regeln der API, auch die neuesten
    200 bei mehr Treffern; die Monatswahl gilt unabhängig von der Suche."""
    wahl = erwartete_monatswahl(plan, heute)
    for parameter, anzahl in plan.suchen:
        text = (parameter.get("suche") or "").lower()
        betrag = parameter.get("betrag")
        datum = parameter.get("datum")

        def passt(eintrag):
            texte = [wert.lower() for wert in (eintrag[4], eintrag[5]) if wert]
            return (bool(text) and any(text in wert for wert in texte)
                    or betrag is not None and f"{abs(Decimal(eintrag[3])):.2f}".startswith(betrag)
                    or datum is not None and eintrag[1].startswith(datum))

        anfrage = urllib.parse.urlencode(parameter)
        status, antwort = sitzung.anfrage("GET", f"{pfad}/buchungen?{anfrage}")
        erwarte(status, 200, f"{was}: Suche {anfrage}", antwort)
        erwartet = erwartete_monate(plan, passt, HOECHSTENS_TREFFER)
        treffer = len([eintrag for *_, eintraege in erwartete_monate(plan) for eintrag in eintraege
                       if eintrag[0] == "VON_HAND" and passt(eintrag)])
        if antwort["weitereTreffer"] != (treffer > HOECHSTENS_TREFFER) \
                or anzahl is not None and len(erwartet) != anzahl or anzahl is None and not erwartet:
            raise Abbruch(f"{was}: Suche {anfrage} mit {treffer} Treffern liefert {len(antwort['monate'])} Monate, "
                          f"weitereTreffer {antwort['weitereTreffer']}")
        pruefe_monatswahl(f"{was}: Suche {anfrage}", antwort, wahl)
        vergleiche_monate(f"{was}: Suche {anfrage}", gelieferte_monate(antwort), erwartet)


def kategorie_id(kategorien, schluessel):
    """Die ID der Standardkategorie im Katalog; die umbenannte (UMBENANNT) hat keinen Schlüssel mehr."""
    return next(kategorie["id"] for kategorie in kategorien if kategorie["schluessel"] == schluessel
                or (schluessel, kategorie["name"]) == UMBENANNT)


def pruefe_kategorienutzung(sitzung, konto, heute):
    """Je Kategorie so viele Buchungen in nutzung, wie die Buchungspläne zuordnen."""
    kategorien = katalog(sitzung, konto)
    erwartet = {}
    for plan in buchungsplaene(heute):
        for buchung in plan.buchungen:
            if buchung.kategorie:
                kategorie = kategorie_id(kategorien, buchung.kategorie)
                erwartet[kategorie] = erwartet.get(kategorie, 0) + 1
    abweichend = {kategorie["schluessel"] or kategorie["name"]: kategorie["nutzung"]["buchungen"]
                  for kategorie in kategorien if kategorie["nutzung"]["buchungen"] != erwartet.get(kategorie["id"], 0)}
    if abweichend:
        raise Abbruch(f"{konto.email}: Buchungen je Kategorie {abweichend}")


def buchungen_erfassen(sitzung, konto, heute, ids):
    """Erfasst die Buchungen von Hand der Buchungspläne, die erste mit dem Kontostand davor, und prüft Konto und Liste."""
    zeilen = []
    kategorien = katalog(sitzung, konto)
    # Eine ausgeblendete nimmt keine neue Buchung an: fürs Erfassen einblenden, danach wieder aus.
    genutzt = {buchung.kategorie for plan in buchungsplaene(heute) for buchung in plan.buchungen}
    einzublenden = [kategorie for kategorie in kategorien
                    if kategorie["ausgeblendet"] and kategorie["schluessel"] in genutzt]
    for kategorie in einzublenden:
        kategorie_aendern(sitzung, konto, kategorie, ausgeblendet=False)
    for plan in buchungsplaene(heute):
        name = plan.bankkonto["name"]
        was = f"{konto.email}: Bankkonto {name}"
        pfad = f"/api/finanzen/bankkonten/{ids[bereinigt(plan.bankkonto['iban'])]}"
        for nummer, buchung in enumerate(plan.buchungen):
            anfrage = {"richtung": buchung.richtung, "betrag": buchung.betrag, "datum": buchung.tag.isoformat(),
                       "name": buchung.name, "verwendungszweck": buchung.verwendungszweck,
                       "kontostandDavor": plan.kontostand_davor if nummer == 0 else None,
                       "kategorieId": kategorie_id(kategorien, buchung.kategorie) if buchung.kategorie else None}
            status, antwort = sitzung.anfrage("POST", f"{pfad}/buchungen", anfrage)
            erwarte(status, 201, f"{was}: Buchung {buchung.name[:40]} am {buchung.tag} erfassen", antwort)
            kategorie = (antwort["kategorie"] or {}).get("id"), antwort["kategorieHerkunft"]
            if kategorie != ((anfrage["kategorieId"], "VON_HAND") if buchung.kategorie else (None, None)):
                raise Abbruch(f"{was}: Buchung {buchung.name[:40]} am {buchung.tag} hat Kategorie {kategorie}")
        status, details = sitzung.anfrage("GET", pfad)
        erwarte(status, 200, f"{was} abrufen", details)
        stellen = nachkommastellen(plan.bankkonto)
        kontostand = sum((buchung.mit_vorzeichen for buchung in plan.buchungen), Decimal(plan.kontostand_davor))
        erster = plan.buchungen[0].tag
        erwartet = {"kontostand": {"wert": geld(kontostand, stellen), "waehrung": plan.bankkonto["waehrung"]},
                    "stand": None, "buchungenVonHand": len(plan.buchungen), "anzahlBuchungen": len(plan.buchungen),
                    "waehrungAenderbar": False, "ersterBuchungstag": erster.isoformat(),
                    "eingegebenerKontostand": {"datum": (erster - timedelta(days=1)).isoformat(),
                                               "betrag": geld(plan.kontostand_davor, stellen)}}
        abweichend = {feld: details[feld] for feld, wert in erwartet.items() if details[feld] != wert}
        if abweichend:
            raise Abbruch(f"{was}: {abweichend} statt {erwartet}")
        anzahl_monate = pruefe_buchungsliste(sitzung, pfad, plan, heute, was)
        if len(plan.buchungen) == 1:
            status, details = sitzung.anfrage("GET", f"{pfad}/buchungen?monat={plan.buchungen[0].tag:%Y-%m}")
            buchung_id = details["monate"][0]["buchungen"][0]["id"]
            status, vorschau = sitzung.anfrage("GET", f"{pfad}/buchungen/{buchung_id}/loeschvorschau")
            erwarte(status, 200, f"{was}: Löschvorschau", vorschau)
            if vorschau["kontostandNachher"] is not None:
                raise Abbruch(f"{was}: Löschvorschau der letzten Buchung {vorschau}")
        pruefe_suche(sitzung, pfad, plan, heute, was)
        monate = {buchung.tag.isoformat()[:7] for buchung in plan.buchungen}
        zeilen.append((name, len(plan.buchungen), len(monate), anzahl_monate, erwartet["kontostand"]["wert"]))
    for kategorie in einzublenden:
        aktuell = next(neu for neu in katalog(sitzung, konto) if neu["id"] == kategorie["id"])
        kategorie_aendern(sitzung, konto, aktuell, ausgeblendet=True)
    mit_buchungen = {bereinigt(plan.bankkonto["iban"]) for plan in buchungsplaene(heute)}
    for bankkonto in konto.bankkonten:
        if bereinigt(bankkonto["iban"]) not in mit_buchungen:
            pruefe_ohne_buchungen(sitzung, f"/api/finanzen/bankkonten/{ids[bereinigt(bankkonto['iban'])]}", heute,
                                  f"{konto.email}: Bankkonto {bankkonto['name']}")
    pruefe_kategorienutzung(sitzung, konto, heute)
    return zeilen


def vor_einem_jahr(tag):
    """Derselbe Tag im Vorjahr; der 29.02. wird zum 28.02."""
    return tag.replace(year=tag.year - 1, day=min(tag.day, calendar.monthrange(tag.year - 1, tag.month)[1]))


def standardbeginn(heute):
    """Ohne Angabe seit einem Jahr im Raster von heute + 9 Tagen: Abbuchung dann, Ende einen Tag vorher."""
    return vor_einem_jahr(heute + timedelta(days=9))


def anfrage_zu(fall, kategorie_ids, heute):
    daten = {
        "anbieter": fall.anbieter,
        "bezeichnung": None,
        "kategorieId": kategorie_ids[fall.kategorie],
        "vertragsnummer": None,
        "waehrung": "EUR",
        "zahlweise": fall.zahlweise,
        "zahlungsweg": None,
        "anteilProzent": None,
        "einmalkosten": [],
        "preissteigerung": None,
        "preisgarantieBis": None,
        "erinnerungSonderkuendigung": True,
        "kuendbar": fall.kuendbar,
        "beginn": standardbeginn(heute),
        "laufzeitende": None,
        "verlaengerung": None,
        "kuendigungsfristMonate": None,
        "gekuendigtZum": None,
        "notiz": None,
    } | fall.felder
    # Ohne eigene Preisliste ein Preis ab Vertragsbeginn.
    daten.setdefault("preise", [{"gueltigAb": daten["beginn"].isoformat(),
                                 "betrag": "9.99"}])
    return {schluessel: wert.isoformat() if isinstance(wert, date) else wert for schluessel, wert in daten.items()}


def vertragsende(daten):
    """Wie das Backend: gekuendigtZum bzw. Laufzeitende eines kündbaren Vertrags ohne Verlängerung, das frühere."""
    enden = [daten["gekuendigtZum"]]
    if daten["kuendbar"] and daten["verlaengerung"] == "KEINE":
        enden.append(daten["laufzeitende"])
    enden = [ende for ende in enden if ende is not None]
    return min(enden) if enden else None


def pruefe_berechnung(fall, anfrage, antwort):
    """Vergleicht mit der Erwartung des Falls; gibt zurück, was die Tabelle am Ende zeigt."""
    berechnet = antwort["berechnet"]
    art = berechnet["kuendigung"]["art"]
    status = berechnet["status"]
    fehler = []
    if art != fall.art:
        fehler.append(f"art {art} statt {fall.art}")
    if status != fall.erwarteter_status:
        fehler.append(f"status {status} statt {fall.erwarteter_status}")
    if berechnet["kuendigung"]["dringend"] != fall.dringend:
        fehler.append(f"dringend {berechnet['kuendigung']['dringend']} statt {fall.dringend}")
    if fall.zum is not None and berechnet["kuendigung"]["zum"] != fall.zum.isoformat():
        fehler.append(f"zum {berechnet['kuendigung']['zum']} statt {fall.zum}")
    if fall.kuendigen_bis is not None and berechnet["kuendigung"]["kuendigenBis"] != fall.kuendigen_bis.isoformat():
        fehler.append(f"kuendigenBis {berechnet['kuendigung']['kuendigenBis']} statt {fall.kuendigen_bis}")
    preis_arten = [preis["art"] for preis in antwort["preise"]]
    if preis_arten != (fall.preis_arten or ["AKTUELL"]):
        fehler.append(f"Preiszeilen {preis_arten} statt {fall.preis_arten or ['AKTUELL']}")
    automatische = sum(1 for preis in antwort["preise"] if preis["automatisch"])
    if automatische != fall.automatische:
        fehler.append(f"{automatische} automatische Preise statt {fall.automatische}")
    if fall.aktueller_preis is not None and Decimal(str(antwort["betrag"])) != fall.aktueller_preis:
        fehler.append(f"betrag {antwort['betrag']} statt {fall.aktueller_preis}")
    if berechnet["vertragsende"] != vertragsende(anfrage):
        fehler.append(f"vertragsende {berechnet['vertragsende']} statt {vertragsende(anfrage)}")
    wieder_aufnehmbar = fall.erwarteter_status in ("GEKUENDIGT", "BEENDET") and vertragsende(anfrage) is not None
    if (berechnet["wiederaufnahme"] is not None) != wieder_aufnehmbar:
        fehler.append(f"wiederaufnahme {berechnet['wiederaufnahme']} bei Status {status}")
    if len(antwort["unterbrechungen"]) != fall.unterbrechungen:
        fehler.append(f"{len(antwort['unterbrechungen'])} Unterbrechungen statt {fall.unterbrechungen}")
    if fall.kosten_im_jahr is not None and Decimal(str(berechnet["kostenImJahr"])) != fall.kosten_im_jahr:
        fehler.append(f"kostenImJahr {berechnet['kostenImJahr']} statt {fall.kosten_im_jahr}")
    if fall.mit_prognose is not None and berechnet["kostenImJahrMitPrognose"] != fall.mit_prognose:
        fehler.append(f"kostenImJahrMitPrognose {berechnet['kostenImJahrMitPrognose']} statt {fall.mit_prognose}")
    einmalkosten = sum((Decimal(str(eintrag["betrag"])) for eintrag in fall.felder.get("einmalkosten", [])),
                       Decimal(0))
    if Decimal(str(berechnet["einmalkosten"])) != einmalkosten:
        fehler.append(f"einmalkosten {berechnet['einmalkosten']} statt {einmalkosten}")
    prognose = berechnet["prognose"]
    if fall.felder.get("preissteigerung"):
        # Am Vertragsende hört die Prognose auf, dann auch weniger als drei.
        anzahl = len(fall.prognose_ab) if fall.prognose_ab is not None else 3
        naechste = berechnet["naechstePreisaenderung"]
        if len(prognose) != anzahl or (naechste["art"] if naechste else None) != fall.naechste_art:
            fehler.append(f"{len(prognose)} Prognosepreise statt {anzahl}, nächste Preisänderung {naechste} "
                          f"statt {fall.naechste_art}")
        ab = [date.fromisoformat(preis["ab"]) for preis in prognose]
        if fall.prognose_ab is not None and ab != fall.prognose_ab:
            fehler.append(f"Prognose ab {[str(tag) for tag in ab]} statt {[str(tag) for tag in fall.prognose_ab]}")
        betraege = [Decimal(str(preis["betrag"])) for preis in prognose]
        if fall.prognose_betraege is not None and betraege != fall.prognose_betraege:
            fehler.append(f"Prognosebeträge {betraege} statt {fall.prognose_betraege}")
    elif prognose:
        fehler.append(f"{len(prognose)} Prognosepreise ohne Preissteigerung")
    if (berechnet["eigenerAnteil"] is not None) != geteilt(fall):
        fehler.append(f"eigenerAnteil {berechnet['eigenerAnteil']} bei anteilProzent {fall.felder.get('anteilProzent')}")
    if fehler:
        raise Abbruch(f"Fall „{fall.anbieter[:60]}“: {', '.join(fehler)}")
    return art, status


def katalog(sitzung, konto):
    status, kategorien = sitzung.anfrage("GET", "/api/kategorien")
    erwarte(status, 200, f"{konto.email}: Kategorienkatalog", kategorien)
    return kategorien


def kategorie_aendern(sitzung, konto, kategorie, **neu):
    """PUT mit den Angaben aus dem Katalog, geändert um neu; schluessel und name wie geliefert, außer neu sagt anders."""
    felder = ("version", "schluessel", "name", "art", "fuerBuchungen", "fuerVertraege", "farbe", "ausgeblendet")
    daten = {feld: kategorie[feld] for feld in felder} | neu
    status, antwort = sitzung.anfrage("PUT", f"/api/kategorien/{kategorie['id']}", daten)
    erwarte(status, 200, f"{konto.email}: Kategorie {kategorie['schluessel'] or kategorie['name']} ändern", antwort)


def kategorien_einrichten(sitzung, konto):
    """Die eigene, die umbenannte und die ausgeblendete Kategorie; vorhandene bekommen wieder die Angaben des Skripts."""
    kategorien = katalog(sitzung, konto)
    eigene = {"name": EIGENE_KATEGORIE, "art": "AUSGABE", "fuerBuchungen": True, "fuerVertraege": True,
              "farbe": "BRAUN"}
    vorhanden = next((kategorie for kategorie in kategorien
                      if (kategorie["name"] or "").casefold() == EIGENE_KATEGORIE.casefold()), None)
    if vorhanden:
        kategorie_aendern(sitzung, konto, vorhanden, schluessel=None, ausgeblendet=False, **eigene)
    else:
        status, antwort = sitzung.anfrage("POST", "/api/kategorien", eigene)
        erwarte(status, 201, f"{konto.email}: Kategorie {EIGENE_KATEGORIE} anlegen", antwort)
    schluessel, name = UMBENANNT
    umbenannt = next(kategorie for kategorie in kategorien
                     if kategorie["schluessel"] == schluessel or kategorie["name"] == name)
    kategorie_aendern(sitzung, konto, umbenannt, schluessel=None, name=name, ausgeblendet=False)
    ausgeblendet = next(kategorie for kategorie in kategorien if kategorie["schluessel"] == AUSGEBLENDET)
    kategorie_aendern(sitzung, konto, ausgeblendet, ausgeblendet=True)


def pruefe_kategorien(sitzung, konto):
    """Nach den Verträgen: die drei Kategorien wie eingerichtet, die eigene mit ihren Verträgen in nutzung."""
    kategorien = katalog(sitzung, konto)
    namen = {kategorie["name"]: kategorie for kategorie in kategorien if kategorie["name"]}
    schluessel = {kategorie["schluessel"]: kategorie for kategorie in kategorien if kategorie["schluessel"]}
    vertraege = sum(fall.kategorie == EIGENE_KATEGORIE for fall in konto.faelle)
    fehler = []
    if EIGENE_KATEGORIE not in namen or namen[EIGENE_KATEGORIE]["nutzung"]["vertraege"] != vertraege:
        fehler.append(f"{EIGENE_KATEGORIE} fehlt oder hat nicht {vertraege} Vertrag/Verträge")
    if UMBENANNT[0] in schluessel or UMBENANNT[1] not in namen:
        fehler.append(f"{UMBENANNT[0]} heißt nicht {UMBENANNT[1]}")
    if AUSGEBLENDET not in schluessel or not schluessel[AUSGEBLENDET]["ausgeblendet"]:
        fehler.append(f"{AUSGEBLENDET} ist nicht ausgeblendet")
    if fehler:
        raise Abbruch(f"{konto.email}: Kategorien: {', '.join(fehler)}")


def vertraege_anlegen(sitzung, konto, heute):
    kategorie_ids = {kategorie["schluessel"] or kategorie["name"]: kategorie["id"]
                     for kategorie in katalog(sitzung, konto)
                     if kategorie["fuerVertraege"] and not kategorie["ausgeblendet"]}
    zeilen = []
    for fall in konto.faelle:
        anfrage = anfrage_zu(fall, kategorie_ids, heute)
        status, antwort = sitzung.anfrage("POST", "/api/vertraege", anfrage)
        erwarte(status, 201, f"Fall „{fall.anbieter[:60]}“: Anlegen", antwort)
        if fall.wiederaufnahme:
            anfrage, antwort = wieder_aufnehmen(sitzung, fall, anfrage, antwort)
        art, vertragsstatus = pruefe_berechnung(fall, anfrage, antwort)
        zeilen.append((fall.anbieter[:50], art, "ja" if fall.dringend else "", vertragsstatus))
    return zeilen


def wieder_aufnehmen(sitzung, fall, anfrage, antwort):
    """Nimmt den angelegten Vertrag wieder auf; gibt die Angaben danach (wie eine Anfrage) und die Antwort zurück."""
    daten = {"version": antwort["version"], "laufzeitende": None, "verlaengerung": anfrage["verlaengerung"],
             "kuendigungsfristMonate": anfrage["kuendigungsfristMonate"], "betrag": None} | fall.wiederaufnahme
    daten = {schluessel: wert.isoformat() if isinstance(wert, date) else wert for schluessel, wert in daten.items()}
    status, antwort = sitzung.anfrage("POST", f"/api/vertraege/{antwort['id']}/wiederaufnahme", daten)
    erwarte(status, 200, f"Fall „{fall.anbieter[:60]}“: Wieder aufnehmen", antwort)
    nachher = anfrage | {"gekuendigtZum": None, "laufzeitende": daten["laufzeitende"]}
    if anfrage["kuendbar"]:
        nachher |= {"verlaengerung": daten["verlaengerung"], "kuendigungsfristMonate": daten["kuendigungsfristMonate"]}
    return nachher, antwort


def geteilt(fall):
    """Mit Anteil unter 100 %: Dann gibt es berechnet.eigenerAnteil."""
    anteil = fall.felder.get("anteilProzent")
    return anteil is not None and Decimal(anteil) < 100


def in_fremdwaehrung(fall):
    return fall.felder.get("waehrung", "EUR") != "EUR"


def einmalkosten_im_jahr(faelle, jahr):
    """Wie das Backend: je Vertrag der Anteil ungerundet, erst die Summe gerundet; 0 ohne Einträge im Jahr.

    Nur Verträge in EUR, der Währung der Testhaushalte; Fälle in Fremdwährung haben keine Einmalkosten.
    """
    summe = Decimal(0)
    for fall in faelle:
        anteil = Decimal(str(fall.felder.get("anteilProzent") or 100)) / 100
        for eintrag in fall.felder.get("einmalkosten", []):
            if date.fromisoformat(eintrag["faelligAm"]).year == jahr:
                if in_fremdwaehrung(fall):
                    raise Abbruch(f"{fall.anbieter}: Einmalkosten in Fremdwährung prüft das Skript nicht.")
                summe += Decimal(str(eintrag["betrag"])) * anteil
    return summe.quantize(Decimal("0.01"), ROUND_HALF_UP)


def laeuft(vertrag):
    """Wie das Backend: zählt in laufendeVertraege und kostenProMonat."""
    return vertrag["berechnet"]["status"] in ("AKTIV", "GEKUENDIGT")


def im_jahr(vertrag):
    """Wie das Backend: zählt in kostenImJahr, laufend oder mit Abbuchungen im Jahr (Preise sind größer 0)."""
    return laeuft(vertrag) or Decimal(str(vertrag["berechnet"]["kostenImJahr"])) != 0


def anteil(vertrag):
    return Decimal(str(vertrag["anteilProzent"] or 100)) / 100


def summen(vertraege):
    """kostenProMonat und kostenImJahr wie das Backend aus den Werten je Vertrag: der Anteil ungerundet je Vertrag,
    erst die Summe gerundet; der Monat aus der Summe der exakten Jahreswerte. Nur für Verträge in EUR."""
    monate = {"MONATLICH": 1, "VIERTELJAEHRLICH": 3, "HALBJAEHRLICH": 6, "JAEHRLICH": 12}
    pro_jahr = sum((Decimal(str(vertrag["betrag"])) * (12 // monate[vertrag["zahlweise"]]) * anteil(vertrag)
                    for vertrag in vertraege if laeuft(vertrag)), Decimal(0))
    im_jahr_summe = sum((Decimal(str(vertrag["berechnet"]["kostenImJahr"])) * anteil(vertrag)
                         for vertrag in vertraege if im_jahr(vertrag)), Decimal(0))
    cent = Decimal("0.01")
    return (pro_jahr / 12).quantize(cent, ROUND_HALF_UP), im_jahr_summe.quantize(cent, ROUND_HALF_UP)


def pruefe_uebersicht(sitzung, konto, heute):
    status, vertraege = sitzung.anfrage("GET", "/api/vertraege")
    erwarte(status, 200, f"{konto.email}: Liste", vertraege)
    status, antwort = sitzung.anfrage("GET", "/api/vertraege/uebersicht")
    erwarte(status, 200, f"{konto.email}: Übersicht", antwort)
    erwartet = einmalkosten_im_jahr(konto.faelle, heute.year)
    einmal = antwort["einmalkostenImJahr"]
    if (Decimal(str(einmal["wert"])), einmal["waehrung"]) != (erwartet, "EUR"):
        raise Abbruch(f"{konto.email}: einmalkostenImJahr {einmal} statt {erwartet} EUR")
    # Die Kurse kommen von der EZB; ohne sie (offline) fehlen die Verträge in Fremdwährung.
    if antwort["unvollstaendig"]:
        raise Abbruch(f"{konto.email}: Übersicht unvollständig, die EZB war für das Backend nicht erreichbar.")
    umgerechnet = any(in_fremdwaehrung(fall) for fall in konto.faelle)
    if antwort["umgerechnet"] != umgerechnet or (antwort["kursVom"] is not None) != umgerechnet:
        raise Abbruch(f"{konto.email}: umgerechnet {antwort['umgerechnet']}, kursVom {antwort['kursVom']} "
                      f"statt umgerechnet {umgerechnet}")
    laufende = sum(1 for vertrag in vertraege if laeuft(vertrag))
    if antwort["laufendeVertraege"] != laufende:
        raise Abbruch(f"{konto.email}: laufendeVertraege {antwort['laufendeVertraege']} statt {laufende}")
    mit_prognose = any(vertrag["berechnet"]["kostenImJahrMitPrognose"] for vertrag in vertraege if im_jahr(vertrag))
    if antwort["kostenImJahrMitPrognose"] != mit_prognose:
        raise Abbruch(f"{konto.email}: kostenImJahrMitPrognose {antwort['kostenImJahrMitPrognose']} "
                      f"statt {mit_prognose}")
    # Umgerechnete Summen rechnet das Skript nicht nach, dafür bräuchte es die Kurse der EZB; das Konto „nur-euro“
    # prüft sie ohne Fremdwährung.
    if not umgerechnet:
        for name, erwartet in zip(("kostenProMonat", "kostenImJahr"), summen(vertraege)):
            summe = antwort[name]
            if (Decimal(str(summe["wert"])), summe["waehrung"]) != (erwartet, "EUR"):
                raise Abbruch(f"{konto.email}: {name} {summe} statt {erwartet} EUR")
    # Die Testfälle mit Anteil laufen alle noch.
    hat_anteile = any(geteilt(fall) for fall in konto.faelle)
    if antwort["hatAnteile"] != hat_anteile:
        raise Abbruch(f"{konto.email}: hatAnteile {antwort['hatAnteile']} statt {hat_anteile}")
    hat_nicht_begonnene = any(fall.erwarteter_status == "NICHT_BEGONNEN" for fall in konto.faelle)
    if antwort["hatNichtBegonnene"] != hat_nicht_begonnene:
        raise Abbruch(f"{konto.email}: hatNichtBegonnene {antwort['hatNichtBegonnene']} statt {hat_nicht_begonnene}")
    fristen = len(antwort["naechsteKuendigungsfristen"])
    if fristen != konto.fristen_in_uebersicht:
        raise Abbruch(f"{konto.email}: {fristen} Fristen in der Übersicht statt {konto.fristen_in_uebersicht}")


def einrichten(url, konto, heute):
    sitzung = Sitzung(url)
    zustand = anmelden(sitzung, konto)
    # Vor den Verträgen: Ohne VERTRAGSUEBERSICHT ließen sie sich nicht ersetzen. Ein neuer Haushalt hat sie schon.
    if haushalt_einrichten(sitzung, konto):
        if zustand == "vorhanden":
            zustand += ", Haushalt eingerichtet"
    elif komponenten_zuruecksetzen(sitzung, konto):
        zustand += ", Komponenten zurückgesetzt"
    zeilen = []
    if konto.fristen_in_uebersicht is None:
        status, antwort = sitzung.anfrage("GET", "/api/vertraege")
        erwarte(status, 403, f"{konto.email}: Vertragsbereich ohne Komponente", antwort)
    else:
        vertraege_loeschen(sitzung, konto)
        kategorien_einrichten(sitzung, konto)
        zeilen = vertraege_anlegen(sitzung, konto, heute)
        pruefe_kategorien(sitzung, konto)
        pruefe_uebersicht(sitzung, konto, heute)
    bankzeilen = []
    buchungszeilen = []
    if "FINANZUEBERSICHT" in konto.komponenten:
        bankzeilen, ids = bankkonten_ersetzen(sitzung, konto)
        if konto.bankkonten:
            buchungszeilen = buchungen_erfassen(sitzung, konto, heute, ids)
    else:
        status, antwort = sitzung.anfrage("GET", "/api/finanzen/bankkonten")
        erwarte(status, 403, f"{konto.email}: Finanzübersicht ohne Komponente", antwort)
    status, antwort = sitzung.anfrage("POST", "/api/abmeldung")
    erwarte(status, 204, f"{konto.email}: Abmeldung", antwort)
    return zustand, zeilen, bankzeilen, buchungszeilen


def plus_monate(tag, monate):
    """Wie LocalDate.plusMonths: Gibt es den Tag im Zielmonat nicht, der Monatsletzte."""
    jahr, monat = divmod(tag.month - 1 + monate, 12)
    jahr += tag.year
    return tag.replace(year=jahr, month=monat + 1, day=min(tag.day, calendar.monthrange(jahr, monat + 1)[1]))


def termine(anker, monate, nach):
    """Die drei Termine der Prognose: vom Anker aus im Rhythmus, nur die nach dem Tag „nach“ (Garantie, letzter Preis
    oder heute; ein Termin bis heute ist fällig und wird beim Speichern als Preis angelegt)."""
    k = 0
    while plus_monate(anker, k * monate) <= nach:
        k += 1
    return [plus_monate(anker, (k + i) * monate) for i in range(3)]


def monatsletzter(tag):
    return tag.replace(day=calendar.monthrange(tag.year, tag.month)[1])


def ende_nach(beginn, monate):
    """Wie das Backend: letzter Tag einer Laufzeit ab Beginn, der Tag vor dem Beginn-Tag, sonst der Monatsletzte."""
    tag = plus_monate(beginn, monate)
    return tag if tag.day < beginn.day else tag - timedelta(days=1)


def kuendigen_bis(ende, frist_monate):
    """Wie das Backend: Ende minus Frist; liegt das Ende auf einem Monatsende, auch „kündigen bis“."""
    tag = plus_monate(ende, -frist_monate)
    return monatsletzter(tag) if ende == monatsletzter(ende) else tag


def monatsende_am_30(ab):
    """Der erste 30. ab „ab“, der ein Monatsende ist und auf einen Monat mit 31 Tagen folgt (30.04., 30.06., 30.09.,
    30.11.); „kündigen bis“ muss dann auf den 31. fallen, nicht auf den 30."""
    tag = monatsletzter(ab)
    while not (tag.day == 30 and tag.month in (4, 6, 9, 11)):
        tag = monatsletzter(tag + timedelta(days=1))
    return tag


def ende_bei_beginn_am_31(heute):
    """Das nächste Vertragsende ab heute bei Beginn am 31. und monatlicher Verlängerung: der Tag vor dem 31., also der
    30., im Februar der Monatsletzte (§ 188 Abs. 3 BGB)."""
    jahr, monat = heute.year, heute.month
    while True:
        termin = date(jahr, monat, min(30, calendar.monthrange(jahr, monat)[1]))
        if termin >= heute:
            return termin
        jahr, monat = (jahr + 1, 1) if monat == 12 else (jahr, monat + 1)


def abbuchungen_im_jahr(beginn, monate, jahr):
    """Wie das Backend ohne Ende und Unterbrechung: ab Beginn im Takt der Zahlweise, immer vom Beginn aus gezählt."""
    tage, k = [], 0
    while (tag := plus_monate(beginn, k * monate)).year <= jahr:
        if tag.year == jahr:
            tage.append(tag)
        k += 1
    return tage


def erhoehung_morgen(heute):
    """Monatlich, Erhöhung um 1 € ab morgen, Abbuchungen im Raster von übermorgen: Bis zum 29.12. rechnet eine
    Abbuchung im Jahr mit dem prognostizierten Preis (kostenImJahrMitPrognose), danach liegt keine mehr im Jahr."""
    morgen = heute + timedelta(days=1)
    beginn = vor_einem_jahr(heute + timedelta(days=2))
    abbuchungen = abbuchungen_im_jahr(beginn, 1, heute.year)
    erhoeht = sum(1 for tag in abbuchungen if tag >= morgen)
    return Fall("Kosten im Jahr – Erhöhung ab morgen (inkl. Prognose bis 29.12.)", "KEINE_LAUFZEIT",
                kosten_im_jahr=Decimal("9.99") * len(abbuchungen) + erhoeht, mit_prognose=erhoeht > 0,
                prognose_ab=termine(morgen, 12, nach=heute),
                prognose_betraege=[Decimal("10.99"), Decimal("11.99"), Decimal("12.99")],
                felder={"beginn": beginn,
                        "preissteigerung": {"art": "BETRAG", "prozent": None, "betrag": "1.00", "rhythmus": "JAEHRLICH",
                                            "naechsteAm": morgen.isoformat()}})


def faelle_alles(heute):
    """Jeder Fall aus #77. Abstände mit Reserve zu den 45 Tagen, damit kurze Monate nichts kippen."""

    def tage(anzahl):
        return heute + timedelta(days=anzahl)

    # Fünf Jahre und zehn Tage zurück: fünf vergangene jährliche Erhöhungen, die letzte vor zehn Tagen.
    seit_fuenf_jahren = plus_monate(heute, -60) - timedelta(days=10)

    return [
        # Kündigungsart KUENDIGEN_BIS; mehr als FRISTEN_IN_UEBERSICHT, damit die Übersicht kürzt.
        Fall("Kündigen bis – dringend", "KUENDIGEN_BIS", dringend=True, kategorie="VERSICHERUNG",
             felder={"laufzeitende": tage(60), "verlaengerung": "ZWOELF_MONATE", "kuendigungsfristMonate": 1,
                     "zahlungsweg": "LASTSCHRIFT"}),
        Fall("Kündigen bis – nicht dringend", "KUENDIGEN_BIS", kategorie="MOBILFUNK_INTERNET",
             felder={"laufzeitende": tage(200), "verlaengerung": "ZWOELF_MONATE", "kuendigungsfristMonate": 1,
                     "zahlungsweg": "KREDITKARTE"}),
        Fall("Kündigen bis – Frist 0 Monate", "KUENDIGEN_BIS", kategorie="MITGLIEDSCHAFTEN",
             felder={"laufzeitende": tage(100), "verlaengerung": "ZWOELF_MONATE", "kuendigungsfristMonate": 0,
                     "zahlungsweg": "PAYPAL"}),
        Fall("Kündigen bis – Frist 3 Monate", "KUENDIGEN_BIS", kategorie="GEBUEHREN_BEITRAEGE",
             felder={"laufzeitende": tage(150), "verlaengerung": "ZWOELF_MONATE", "kuendigungsfristMonate": 3,
                     "zahlungsweg": "UEBERWEISUNG"}),
        Fall("Kündigen bis – ohne Frist", "KUENDIGEN_BIS", kategorie="SOFTWARE_APPS",
             felder={"laufzeitende": tage(120), "verlaengerung": "ZWOELF_MONATE", "zahlungsweg": "DAUERAUFTRAG"}),
        Fall("Kündigen bis – ohne Angabe zur Verlängerung", "KUENDIGEN_BIS", kategorie="STREAMING_ABOS",
             felder={"laufzeitende": tage(90), "kuendigungsfristMonate": 1, "zahlungsweg": "WERO"}),
        Fall("Kündigen bis – vierteljährlich", "KUENDIGEN_BIS", zahlweise="VIERTELJAEHRLICH", dringend=True,
             felder={"laufzeitende": tage(40), "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": 1,
                     "bezeichnung": "Mit Bezeichnung"}),
        # Endet der Vertrag am Monatsende, ist auch „kündigen bis“ eins: 30.11. mit einem Monat → 31.10.
        Fall("Kündigen bis – Laufzeitende am Monatsende", "KUENDIGEN_BIS", zum=monatsende_am_30(tage(80)),
             kuendigen_bis=kuendigen_bis(monatsende_am_30(tage(80)), 1),
             felder={"laufzeitende": monatsende_am_30(tage(80)), "verlaengerung": "ZWOELF_MONATE",
                     "kuendigungsfristMonate": 1}),
        # Ohne Laufzeitende zählen die Verlängerungen vom Beginn aus; die erste Laufzeit ist schon vorbei.
        Fall("Kündigen bis – ohne Laufzeitende, 12 Monate vom Beginn", "KUENDIGEN_BIS",
             zum=ende_nach(tage(-500), 24), kuendigen_bis=kuendigen_bis(ende_nach(tage(-500), 24), 1),
             felder={"beginn": tage(-500), "verlaengerung": "ZWOELF_MONATE", "kuendigungsfristMonate": 1}),
        # Monatliche Verlängerung erst nach dem Laufzeitende: bis dahin KUENDIGEN_BIS.
        Fall("Kündigen bis – monatlich, Laufzeitende kommt noch", "KUENDIGEN_BIS", zum=tage(120),
             felder={"laufzeitende": tage(120), "verlaengerung": "MONATLICH", "kuendigungsfristMonate": 1}),
        Fall("Kündigen bis – halbjährlich", "KUENDIGEN_BIS", zahlweise="HALBJAEHRLICH",
             felder={"laufzeitende": tage(180), "verlaengerung": "ZAHLUNGSINTERVALL"}),
        Fall("Kündigen bis – jährlich", "KUENDIGEN_BIS", zahlweise="JAEHRLICH",
             felder={"laufzeitende": tage(300), "verlaengerung": "ZAHLUNGSINTERVALL"}),
        # Kündigungsart MONATLICH_KUENDBAR
        Fall("Monatlich kündbar – ohne Laufzeitende", "MONATLICH_KUENDBAR",
             felder={"verlaengerung": "MONATLICH", "kuendigungsfristMonate": 1, "beginn": tage(-400)}),
        Fall("Monatlich kündbar – Laufzeitende vorbei", "MONATLICH_KUENDBAR",
             felder={"laufzeitende": tage(-30), "verlaengerung": "ZAHLUNGSINTERVALL"}),
        # Vertragsenden vom Beginn aus: 30., im Februar der Monatsletzte, nicht abgerutscht.
        Fall("Monatlich kündbar – Beginn am 31.", "MONATLICH_KUENDBAR", zum=ende_bei_beginn_am_31(heute),
             felder={"beginn": date(heute.year - 1, 1, 31), "verlaengerung": "MONATLICH", "kuendigungsfristMonate": 0}),
        # Kündigungsart ENDET
        Fall("Endet – in 100 Tagen", "ENDET", felder={"laufzeitende": tage(100), "verlaengerung": "KEINE"}),
        Fall("Endet – in 5 Tagen", "ENDET", felder={"laufzeitende": tage(5), "verlaengerung": "KEINE"}),
        # Kündigungsart KEINE_LAUFZEIT
        Fall("Keine Laufzeit – optionale Felder alle leer", "KEINE_LAUFZEIT"),
        Fall("Keine Laufzeit – Laufzeitende ohne Verlängerung, Frist abgelaufen", "KEINE_LAUFZEIT",
             felder={"laufzeitende": tage(10), "kuendigungsfristMonate": 3}),
        Fall("Keine Laufzeit – Beginn am 31. (Abbuchung am 31. bzw. Monatsletzten)", "KEINE_LAUFZEIT",
             felder={"beginn": date(heute.year - 1, 1, 31)}),
        # Beginn im laufenden Jahr: Abbuchungen erst ab heute, je am heutigen Tag des Monats.
        Fall("Kosten im Jahr – Beginn heute", "KEINE_LAUFZEIT", felder={"beginn": heute},
             kosten_im_jahr=Decimal("9.99") * (13 - heute.month)),
        erhoehung_morgen(heute),
        # Fremdwährungen (#30): Beträge am Vertrag in seiner Währung, die Übersicht rechnet in EUR um.
        Fall("Fremdwährung – USD", "KEINE_LAUFZEIT", felder={"waehrung": "USD"},
             aktueller_preis=Decimal("9.99")),
        Fall("Fremdwährung – ISK ohne Nachkommastellen", "KEINE_LAUFZEIT",
             felder={"waehrung": "ISK", "preise": [{"gueltigAb": standardbeginn(heute).isoformat(), "betrag": "1500"}]},
             aktueller_preis=Decimal("1500.00")),
        # Kündigungsart NICHT_KUENDBAR
        Fall("Nicht kündbar", "NICHT_KUENDBAR", kuendbar=False, felder={"beginn": tage(-1000)}),
        # Kündigungsart GEKUENDIGT
        Fall("Gekündigt – optionale Felder alle gefüllt", "GEKUENDIGT", kategorie="VERSICHERUNG",
             felder={"bezeichnung": "Alle Felder", "vertragsnummer": "TEST-4711", "zahlungsweg": "LASTSCHRIFT",
                     "beginn": tage(-200), "laufzeitende": tage(165), "verlaengerung": "ZWOELF_MONATE",
                     "kuendigungsfristMonate": 3, "gekuendigtZum": tage(165), "notiz": "Alle optionalen Felder gesetzt."}),
        Fall("Gekündigt – in 5 Tagen", "GEKUENDIGT", felder={"gekuendigtZum": tage(5)}),
        # Kündigungsart BEENDET
        Fall("Beendet – Kündigungsdatum vorbei", "BEENDET", felder={"gekuendigtZum": tage(-1)}),
        Fall("Beendet – Laufzeitende vorbei, Verlängerung KEINE", "BEENDET",
             felder={"laufzeitende": tage(-1), "verlaengerung": "KEINE"}),
        Fall("Beendet – nicht kündbar, wieder aufnehmbar", "BEENDET", kuendbar=False, kategorie="GEBUEHREN_BEITRAEGE",
             zahlweise="VIERTELJAEHRLICH", felder={"beginn": tage(-1500), "gekuendigtZum": tage(-200)}),
        # Wieder aufgenommen (#166): Die Zeit dazwischen ist eine Unterbrechung ohne Abbuchungen.
        Fall("Wiederaufnahme – über den Sommer gekündigt", "MONATLICH_KUENDBAR", unterbrechungen=1,
             felder={"beginn": tage(-400), "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": 0,
                     "gekuendigtZum": tage(-120)},
             wiederaufnahme={"datum": tage(-30)}),
        Fall("Wiederaufnahme – nahtlos, ohne Unterbrechung", "MONATLICH_KUENDBAR",
             felder={"beginn": tage(-400), "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": 0,
                     "gekuendigtZum": tage(-60)},
             wiederaufnahme={"datum": tage(-59)}),
        Fall("Wiederaufnahme – unterbrochen, wieder ab in 30 Tagen", "WIEDER_AB", zum=tage(30), unterbrechungen=1,
             preis_arten=["AKTUELL", "ANGEKUENDIGT"],
             felder={"beginn": tage(-400), "verlaengerung": "ZAHLUNGSINTERVALL", "kuendigungsfristMonate": 0,
                     "gekuendigtZum": tage(-30)},
             wiederaufnahme={"datum": tage(30), "betrag": "11.99"}),
        Fall("Wiederaufnahme – nicht kündbar, nach einer Trennung", "NICHT_KUENDBAR", kuendbar=False,
             kategorie="GEBUEHREN_BEITRAEGE", zahlweise="VIERTELJAEHRLICH", unterbrechungen=1,
             felder={"beginn": tage(-2000), "gekuendigtZum": tage(-600)},
             wiederaufnahme={"datum": tage(-60)}),
        # Noch nicht begonnen: zählt nicht pro Monat, lässt sich aber schon kündigen.
        Fall("Noch nicht begonnen – Beginn in 20 Tagen", "KUENDIGEN_BIS", status="NICHT_BEGONNEN",
             felder={"beginn": tage(20), "verlaengerung": "ZWOELF_MONATE", "kuendigungsfristMonate": 1}),
        Fall("Noch nicht begonnen – schon gekündigt", "GEKUENDIGT", status="NICHT_BEGONNEN",
             felder={"beginn": tage(20), "gekuendigtZum": tage(120)}),
        # Storniert: vor dem Beginn gekündigt, läuft nie; die Gebühr fällt trotzdem an.
        # Gekündigt genau zum Beginn: läuft einen Tag, also nicht storniert.
        Fall("Gekündigt zum Beginn", "GEKUENDIGT", status="NICHT_BEGONNEN",
             felder={"beginn": tage(25), "gekuendigtZum": tage(25)}),
        Fall("Storniert – vor dem Beginn gekündigt", "STORNIERT",
             felder={"beginn": tage(30), "gekuendigtZum": tage(29), "einmalkosten": [
                 {"bezeichnung": "Stornogebühr", "betrag": "15.00",
                  "faelligAm": heute.isoformat()}]}),
        # Preisliste: früherer Preis, aktueller und angekündigte Erhöhung.
        Fall("Preise – Erhöhung angekündigt", "KEINE_LAUFZEIT", kategorie="STREAMING_ABOS",
             preis_arten=["FRUEHER", "AKTUELL", "ANGEKUENDIGT"], aktueller_preis=Decimal("9.99"),
             felder={"beginn": tage(-400), "preise": [
                 {"gueltigAb": tage(-400).isoformat(), "betrag": "7.99"},
                 {"gueltigAb": tage(-100).isoformat(), "betrag": "9.99"},
                 {"gueltigAb": tage(30).isoformat(), "betrag": "11.99"}]}),
        # Eine Erhöhung am letzten Vertragstag gilt noch (danach wäre sie ungültig: PreisNichtNachVertragsende).
        Fall("Preise – Erhöhung am letzten Tag", "GEKUENDIGT", preis_arten=["AKTUELL", "ANGEKUENDIGT"],
             felder={"gekuendigtZum": tage(60), "preise": [
                 {"gueltigAb": standardbeginn(heute).isoformat(), "betrag": "9.99"},
                 {"gueltigAb": tage(60).isoformat(), "betrag": "11.99"}]}),
        # Beendet: aktuell ist der Preis am letzten Tag, auch wenn er erst an diesem Tag gilt.
        Fall("Preise – beendet mit Erhöhung am letzten Tag", "BEENDET", preis_arten=["FRUEHER", "FRUEHER", "AKTUELL"],
             aktueller_preis=Decimal("11.99"),
             felder={"beginn": tage(-400), "gekuendigtZum": tage(-30), "preise": [
                 {"gueltigAb": tage(-400).isoformat(), "betrag": "7.99"},
                 {"gueltigAb": tage(-100).isoformat(), "betrag": "9.99"},
                 {"gueltigAb": tage(-30).isoformat(), "betrag": "11.99"}]}),
        # Geteilte Verträge: Übersichten zählen nur den Anteil; 100 % zählt wie ohne Anteil.
        Fall("Geteilt – 50 %", "KEINE_LAUFZEIT", kategorie="STREAMING_ABOS", felder={"anteilProzent": "50"}),
        Fall("Geteilt – 33,3 %", "KEINE_LAUFZEIT", kategorie="MOBILFUNK_INTERNET", zahlweise="VIERTELJAEHRLICH",
             felder={"anteilProzent": "33.3"}),
        Fall("Geteilt – 100 %", "KEINE_LAUFZEIT", kategorie=EIGENE_KATEGORIE, felder={"anteilProzent": "100"}),
        # Preissteigerung: Prognose der nächsten drei Preise, auch mit Garantie und vergangenem Anker.
        Fall("Preissteigerung – 2,5 % jährlich", "KEINE_LAUFZEIT", kategorie="VERSICHERUNG", zahlweise="JAEHRLICH",
             felder={"preissteigerung": {"art": "PROZENT", "prozent": "2.5", "betrag": None, "rhythmus": "JAEHRLICH",
                                         "naechsteAm": tage(60).isoformat()}}),
        Fall("Preissteigerung – 1 € vierteljährlich mit Preisgarantie", "KEINE_LAUFZEIT", kategorie="STREAMING_ABOS",
             prognose_ab=termine(tage(20), 3, nach=tage(100)),
             felder={"preisgarantieBis": tage(100),
                     "preissteigerung": {"art": "BETRAG", "prozent": None, "betrag": "1.00",
                                         "rhythmus": "VIERTELJAEHRLICH", "naechsteAm": tage(20).isoformat()}}),
        Fall("Preissteigerung – nächste Erhöhung vergangen, ohne Erinnerung", "KEINE_LAUFZEIT",
             felder={"erinnerungSonderkuendigung": False,
                     "preissteigerung": {"art": "PROZENT", "prozent": "3", "betrag": None, "rhythmus": "ZWEIJAEHRLICH",
                                         "naechsteAm": tage(-400).isoformat()}}),
        # Alle Rhythmen; die Termine zählen vom Anker aus.
        Fall("Preissteigerung – 2 % halbjährlich", "KEINE_LAUFZEIT", prognose_ab=termine(tage(50), 6, nach=tage(0)),
             felder={"preissteigerung": {"art": "PROZENT", "prozent": "2", "betrag": None, "rhythmus": "HALBJAEHRLICH",
                                         "naechsteAm": tage(50).isoformat()}}),
        Fall("Preissteigerung – 5 € dreijährlich", "KEINE_LAUFZEIT", zahlweise="JAEHRLICH",
             prognose_ab=termine(tage(200), 36, nach=tage(0)),
             felder={"preissteigerung": {"art": "BETRAG", "prozent": None, "betrag": "5.00",
                                         "rhythmus": "DREIJAEHRLICH", "naechsteAm": tage(200).isoformat()}}),
        # Vergangene Erhöhungen (#159): Beim Speichern legt das Backend die fälligen Stufen als automatische Preise an
        # (je Schritt gerundet), die Prognose rechnet auf der letzten weiter.
        Fall("Preissteigerung – seit fünf Jahren, vergangene Erhöhungen", "KEINE_LAUFZEIT", kategorie="VERSICHERUNG",
             preis_arten=["FRUEHER"] * 5 + ["AKTUELL"], automatische=5, aktueller_preis=Decimal("110.40"),
             prognose_ab=termine(plus_monate(seit_fuenf_jahren, 12), 12, nach=heute),
             prognose_betraege=[Decimal("112.61"), Decimal("114.86"), Decimal("117.16")],
             felder={"beginn": seit_fuenf_jahren, "preise": [
                 {"gueltigAb": seit_fuenf_jahren.isoformat(), "betrag": "100.00"}],
                     "preissteigerung": {"art": "PROZENT", "prozent": "2", "betrag": None, "rhythmus": "JAEHRLICH",
                                         "naechsteAm": plus_monate(seit_fuenf_jahren, 12).isoformat()}}),
        # Angekündigter Preis und Prognose: Die Erhöhung kommt zuerst, der Termin der Regel davor wird übersprungen,
        # die Prognose rechnet vom angekündigten Preis aus weiter (je Schritt auf Cent gerundet).
        Fall("Preissteigerung – mit angekündigter Erhöhung", "KEINE_LAUFZEIT", kategorie="STREAMING_ABOS",
             naechste_art="ANGEKUENDIGT", prognose_ab=termine(tage(10), 12, nach=tage(30)),
             preis_arten=["AKTUELL", "ANGEKUENDIGT"],
             prognose_betraege=[Decimal("13.19"), Decimal("14.51"), Decimal("15.96")],
             felder={"beginn": tage(-400), "preise": [
                 {"gueltigAb": tage(-400).isoformat(), "betrag": "9.99"},
                 {"gueltigAb": tage(30).isoformat(), "betrag": "11.99"}],
                     "preissteigerung": {"art": "PROZENT", "prozent": "10", "betrag": None, "rhythmus": "JAEHRLICH",
                                         "naechsteAm": tage(10).isoformat()}}),
        # Preisgarantie: abgelaufen ändert nichts; laufend verschiebt sie die Prognose, auch bei Prozent.
        Fall("Preisgarantie – abgelaufen", "KEINE_LAUFZEIT", prognose_ab=termine(tage(40), 12, nach=tage(0)),
             felder={"preisgarantieBis": tage(-30),
                     "preissteigerung": {"art": "PROZENT", "prozent": "2", "betrag": None, "rhythmus": "JAEHRLICH",
                                         "naechsteAm": tage(40).isoformat()}}),
        Fall("Preisgarantie – Steigerung in Prozent", "KEINE_LAUFZEIT", kategorie="VERSICHERUNG",
             prognose_ab=termine(tage(20), 3, nach=tage(200)),
             felder={"preisgarantieBis": tage(200),
                     "preissteigerung": {"art": "PROZENT", "prozent": "3", "betrag": None, "rhythmus": "VIERTELJAEHRLICH",
                                         "naechsteAm": tage(20).isoformat()}}),
        # Mit Vertragsende: Die Prognose hört am letzten Tag auf; beendet oder storniert gibt es keine.
        Fall("Preissteigerung – gekündigt, Prognose bis zum Ende", "GEKUENDIGT", prognose_ab=[tage(20)],
             felder={"gekuendigtZum": tage(100),
                     "preissteigerung": {"art": "PROZENT", "prozent": "2", "betrag": None, "rhythmus": "VIERTELJAEHRLICH",
                                         "naechsteAm": tage(20).isoformat()}}),
        Fall("Preissteigerung – beendet", "BEENDET", prognose_ab=[], naechste_art=None,
             felder={"gekuendigtZum": tage(-1),
                     "preissteigerung": {"art": "PROZENT", "prozent": "2", "betrag": None, "rhythmus": "VIERTELJAEHRLICH",
                                         "naechsteAm": tage(20).isoformat()}}),
        Fall("Preissteigerung – storniert", "STORNIERT", prognose_ab=[], naechste_art=None,
             felder={"beginn": tage(30), "gekuendigtZum": tage(29),
                     "preissteigerung": {"art": "PROZENT", "prozent": "2", "betrag": None, "rhythmus": "JAEHRLICH",
                                         "naechsteAm": tage(10).isoformat()}}),
        # Geteilt: Die Prognose zeigt die vollen Beträge, nur eigenerAnteil zählt den Anteil.
        Fall("Preissteigerung – geteilt 50 %", "KEINE_LAUFZEIT", kategorie="MOBILFUNK_INTERNET",
             prognose_betraege=[Decimal("10.49"), Decimal("11.01"), Decimal("11.56")],
             felder={"anteilProzent": "50",
                     "preissteigerung": {"art": "PROZENT", "prozent": "5", "betrag": None, "rhythmus": "JAEHRLICH",
                                         "naechsteAm": tage(60).isoformat()}}),
        # Einmalkosten: im Jahr und im Vorjahr; in der Übersicht nur die im Jahr, beim geteilten nur der Anteil.
        Fall("Einmalkosten – im Jahr und im Vorjahr", "KEINE_LAUFZEIT", kategorie="MOBILFUNK_INTERNET",
             felder={"einmalkosten": [
                 {"bezeichnung": "Anschlussgebühr", "betrag": "49.00",
                  "faelligAm": date(heute.year - 1, 6, 1).isoformat()},
                 {"bezeichnung": "Router", "betrag": "99.99",
                  "faelligAm": date(heute.year, 6, 1).isoformat()}]}),
        Fall("Einmalkosten – im nächsten Jahr", "KEINE_LAUFZEIT",
             felder={"einmalkosten": [
                 {"bezeichnung": "Wechselprämie zurück", "betrag": "25.00",
                  "faelligAm": date(heute.year + 1, 3, 1).isoformat()}]}),
        Fall("Einmalkosten – geteilt 50 %", "KEINE_LAUFZEIT", kategorie="STREAMING_ABOS",
             felder={"anteilProzent": "50", "einmalkosten": [
                 {"bezeichnung": "Aufnahmegebühr", "betrag": "10.01",
                  "faelligAm": date(heute.year, 2, 1).isoformat()}]}),
        # Felder: Höchstlängen wie in VertragAnfrage.
        Fall("Sehr lange Namen – " + "Langer Anbietername " * 9, "KEINE_LAUFZEIT",
             felder={"bezeichnung": "Lange Bezeichnung " * 11, "vertragsnummer": "1234567890" * 10,
                     "notiz": "Lange Notiz. " * 76}),
    ]


def faelle_ohne_fristen(heute):
    """Nichts, das in der Übersicht oder der Liste eine Frist zeigt, also auch kein MONATLICH_KUENDBAR."""
    return [fall for fall in faelle_alles(heute) if fall.art not in ("KUENDIGEN_BIS", "MONATLICH_KUENDBAR")]


def faelle_nur_euro(heute):
    """Ohne Fremdwährung, damit das Skript die Summen der Übersicht nachrechnen kann."""
    return [fall for fall in faelle_alles(heute) if not in_fremdwaehrung(fall)]


def konten(heute):
    return [
        Konto("alles", ALLE_KOMPONENTEN, faelle_alles(heute), FRISTEN_IN_UEBERSICHT, BANKKONTEN),
        Konto("leer", {"VERTRAGSUEBERSICHT"}, [], 0),
        Konto("ohne-fristen", {"VERTRAGSUEBERSICHT"}, faelle_ohne_fristen(heute), 0),
        Konto("nur-euro", {"VERTRAGSUEBERSICHT"}, faelle_nur_euro(heute), FRISTEN_IN_UEBERSICHT),
        Konto("ohne-vertragsbereich", {"PORTFOLIO"}, [], None),
    ]


def pruefe_abdeckung(faelle):
    """Hält fest, dass das Konto „alles“ jede geforderte Feldvariante enthält."""
    frist = {fall.felder.get("kuendigungsfristMonate") for fall in faelle}
    rhythmen = {fall.felder["preissteigerung"]["rhythmus"] for fall in faelle if fall.felder.get("preissteigerung")}
    fehlend = {
        "Rhythmen der Preissteigerung": ALLE_RHYTHMEN - rhythmen,
        "Zahlweisen": ALLE_ZAHLWEISEN - {fall.zahlweise for fall in faelle},
        "Kategorien": ALLE_KATEGORIEN - {fall.kategorie for fall in faelle},
        "Zahlungswege": ALLE_ZAHLUNGSWEGE - {fall.felder.get("zahlungsweg") for fall in faelle},
        "Fristen": {None, 0, 1, 3} - frist,
    }
    for was, werte in fehlend.items():
        if werte:
            raise Abbruch(f"Im Konto „alles“ fehlen {was}: {sorted(map(str, werte))}")
    if sum(fall.art == "KUENDIGEN_BIS" for fall in faelle) <= FRISTEN_IN_UEBERSICHT:
        raise Abbruch(f"Im Konto „alles“ müssen mehr als {FRISTEN_IN_UEBERSICHT} Fristen anstehen.")


def ausgeben(konto, zustand, zeilen, bankzeilen, buchungszeilen):
    print(f"\n{konto.email} ({zustand}; {', '.join(sorted(konto.komponenten))})")
    for anbieter, art, dringend, status in zeilen:
        print(f"  {anbieter:<50}  {art:<18}  {dringend:<2}  {status}")
    for bank, name, kontotyp, iban in bankzeilen:
        print(f"  {bank:<20}  {name:<28}  {kontotyp:<18}  {iban}")
    for name, buchungen, monate, waehlbar, kontostand in buchungszeilen:
        print(f"  {name:<28}  {buchungen:>4} Buchung(en) in {monate:>2} Monat(en), {waehlbar:>2} wählbar, "
              f"Kontostand {kontostand}")


def main():
    parser = argparse.ArgumentParser(description="Legt lokal Testkonten mit Testdaten an.")
    parser.add_argument("--url", default=STANDARD_URL, help=f"Adresse des lokalen Backends (Standard: {STANDARD_URL})")
    url = parser.parse_args().url.rstrip("/")
    # Wie die Clock-Bean des Backends, sonst kippen Fälle rund um Mitternacht.
    heute = datetime.now(ZoneInfo("Europe/Berlin")).date()
    try:
        pruefe_lokale_umgebung(url)
        alle = konten(heute)
        pruefe_abdeckung(alle[0].faelle)
        for konto in alle:
            ausgeben(konto, *einrichten(url, konto, heute))
    except Abbruch as abbruch:
        print(f"Abbruch: {abbruch}", file=sys.stderr)
        return 1
    print(f"\nFertig. Passwort aller Konten: {PASSWORT}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
