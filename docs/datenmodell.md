# Datenmodell

Erzeugt von `DatenmodellExportTests` aus dem Schema der Flyway-Migrationen
(`src/main/resources/db/migration`), nicht von Hand ändern. Ändert sich das Schema, die Datei mit
`./mvnw test -Dtest=DatenmodellExportTests` neu erzeugen und mit committen; die CI prüft, ob sie
aktuell ist. Konventionen für das Schema stehen unter [Entwicklung](entwicklung.md#datenbank).

- **Durchgezogene Linie:** Fremdschlüssel, nur innerhalb eines Moduls.
- **Gestrichelte Linie:** Verweis über eine Modulgrenze ohne Fremdschlüssel
  ([ADR 0005](entscheidungen/0005-keine-fremdschluessel-ueber-module.md)), erkannt an einer Spalte
  `<tabelle>_id`. Audit-Spalten wie `angelegt_von` verweisen auch auf einen Nutzer, haben aber keine Linie.
- `PK`, `FK`, `UK`: Primärschlüssel, Fremdschlüssel, eindeutig (nur einspaltig). `NULL`: Spalte darf leer sein.

```mermaid
erDiagram
    bankkonto {
        uuid id PK
        uuid haushalt_id
        varchar(40) bank_schluessel "NULL"
        varchar(100) bank_name "NULL"
        varchar(100) name
        varchar(40) kontotyp
        varchar(40) waehrung
        varchar(34) iban
        numeric zinssatz "(5,2), NULL"
        uuid inhaber_nutzer_id "NULL"
        boolean sichtbar_fuer_haushalt
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
        bigint buchungsstand
    }
    bankkonto_saldo {
        uuid id PK
        uuid haushalt_id
        uuid bankkonto_id FK
        date datum
        numeric betrag "(19,2)"
        varchar(40) quelle
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
        uuid kontoauszug_id FK "NULL"
        varchar(40) art "NULL"
    }
    buchung {
        uuid id PK
        uuid haushalt_id
        uuid bankkonto_id FK
        date datum
        numeric betrag "(19,2)"
        varchar(200) name "NULL"
        varchar(200) name_laut_bank "NULL"
        varchar(500) verwendungszweck "NULL"
        varchar(40) herkunft
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
        date urspruengliches_datum "NULL"
        varchar(500) urspruenglicher_verwendungszweck "NULL"
        varchar(200) urspruenglicher_name "NULL"
        varchar(100) buchungstext "NULL"
        varchar(100) mandat "NULL"
        varchar(200) referenz "NULL"
        varchar(34) gegen_iban "NULL"
        uuid kategorie_id "NULL"
        varchar(40) kategorie_herkunft "NULL"
    }
    buchung_kontoauszug {
        uuid buchung_id PK, FK
        uuid kontoauszug_id PK, FK
    }
    buchung_sammelzuordnung {
        uuid id PK
        uuid haushalt_id
        uuid bankkonto_id FK
        uuid kategorie_id "NULL"
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
    }
    buchung_sammelzuordnung_vorher {
        uuid buchung_sammelzuordnung_id PK, FK
        uuid buchung_id PK, FK
        uuid kategorie_id "NULL"
        varchar(40) kategorie_herkunft "NULL"
    }
    haushalt {
        uuid id PK
        varchar(100) name "NULL"
        timestamptz angelegt_am
        bigint version
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
        varchar(40) waehrung
    }
    haushalt_komponente {
        uuid haushalt_id PK, FK
        varchar(40) komponente PK
    }
    haushalt_mitglied {
        uuid haushalt_id PK, FK
        uuid nutzer_id PK, UK
    }
    kategorie {
        uuid id PK
        uuid haushalt_id
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
        varchar(40) schluessel "NULL"
        varchar(100) name "NULL"
        varchar(40) art
        boolean fuer_buchungen
        boolean fuer_vertraege
        varchar(40) farbe
        boolean ausgeblendet
        uuid oberkategorie_id FK "NULL"
    }
    kontoauszug {
        uuid id PK
        uuid haushalt_id
        uuid kontoimport_datei_id FK
        varchar(34) iban "NULL"
        varchar(40) waehrung "NULL"
        date von "NULL"
        date bis "NULL"
        numeric anfangssaldo "(19,2), NULL"
        numeric endsaldo "(19,2), NULL"
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
    }
    kontoauszug_zeile {
        uuid kontoauszug_id PK, FK
        integer position PK
        date datum
        numeric betrag "(19,2)"
        varchar(200) name "NULL"
        varchar(500) verwendungszweck "NULL"
        varchar(100) buchungstext "NULL"
        varchar(100) mandat "NULL"
        varchar(200) referenz "NULL"
        varchar(34) gegen_iban "NULL"
    }
    kontoimport {
        uuid id PK
        uuid haushalt_id
        uuid bankkonto_id FK
        varchar(40) zustand
        uuid gestartet_von "NULL"
        integer fehlversuche
        timestamptz naechster_versuch_am "NULL"
        timestamptz letzte_aenderung_am
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
        varchar(40) kontostand_antwort "NULL"
        numeric kontostand_betrag "(19,2), NULL"
        timestamptz uebernommen_am "NULL"
    }
    kontoimport_datei {
        uuid id PK
        uuid haushalt_id
        uuid kontoimport_id FK
        varchar(255) name
        bigint groesse
        varchar(64) pruefsumme
        varchar(40) format "NULL"
        varchar(40) ergebnis "NULL"
        integer leseversuche
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
    }
    kontoimport_dateiauswahl {
        uuid kontoimport_id PK, FK
        uuid kontoimport_datei_id PK, FK
        varchar(40) auswahl
    }
    kontoimport_dateiinhalt {
        uuid id PK
        uuid haushalt_id
        uuid kontoimport_datei_id FK
        bytea inhalt
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
    }
    kontoimport_einzelauswahl {
        uuid kontoimport_id PK, FK
        uuid kontoimport_datei_id PK, FK
        integer position PK
        varchar(40) auswahl
    }
    kontoimport_nicht_gefunden {
        uuid kontoimport_id PK, FK
        uuid buchung_id PK
        varchar(40) auswahl
    }
    nutzer {
        uuid id PK
        timestamptz angelegt_am
        bigint version
        varchar(40) sprache
        varchar(40) format
    }
    nutzer_datenexport {
        uuid nutzer_id PK, FK
        varchar(40) status
        timestamptz angefordert_am
        integer versuche
        timestamptz naechster_versuch_am
        timestamptz versendet_am "NULL"
    }
    spring_session {
        character(36) primary_id PK
        character(36) session_id UK
        bigint creation_time
        bigint last_access_time
        integer max_inactive_interval
        bigint expiry_time
        varchar(100) principal_name "NULL"
    }
    spring_session_attributes {
        character(36) session_primary_id PK, FK
        varchar(200) attribute_name PK
        bytea attribute_bytes
    }
    vertrag {
        uuid id PK
        uuid haushalt_id
        bigint version
        timestamptz angelegt_am
        uuid angelegt_von "NULL"
        timestamptz geaendert_am
        uuid geaendert_von "NULL"
        varchar(200) anbieter
        varchar(200) bezeichnung "NULL"
        uuid kategorie_id
        varchar(100) vertragsnummer "NULL"
        varchar(40) zahlweise
        varchar(40) zahlungsweg "NULL"
        boolean kuendbar
        date beginn
        date laufzeitende "NULL"
        varchar(40) verlaengerung "NULL"
        smallint kuendigungsfrist_monate "NULL"
        date gekuendigt_zum "NULL"
        varchar(1000) notiz "NULL"
        numeric anteil_prozent "(4,1), NULL"
        varchar(40) preissteigerung_art "NULL"
        numeric preissteigerung_prozent "(5,2), NULL"
        numeric preissteigerung_betrag "(19,2), NULL"
        varchar(40) preissteigerung_rhythmus "NULL"
        date preissteigerung_naechste_am "NULL"
        date preisgarantie_bis "NULL"
        boolean erinnerung_sonderkuendigung
        date preissteigerung_betrachtet_bis "NULL"
        varchar(40) waehrung
    }
    vertrag_einmalkosten {
        uuid vertrag_id FK
        varchar(200) bezeichnung
        date faellig_am
        numeric betrag "(19,2)"
    }
    vertrag_preis {
        uuid vertrag_id FK
        date gueltig_ab
        numeric betrag "(19,2)"
        boolean automatisch
    }
    vertrag_unterbrechung {
        uuid id PK
        uuid vertrag_id FK
        date von
        date bis
        varchar(40) art
    }
    bankkonto ||--o{ bankkonto_saldo : "bankkonto_id"
    bankkonto ||--o{ buchung : "bankkonto_id"
    bankkonto ||--o{ buchung_sammelzuordnung : "bankkonto_id"
    bankkonto ||--o{ kontoimport : "bankkonto_id"
    buchung ||--o{ buchung_kontoauszug : "buchung_id"
    buchung ||--o{ buchung_sammelzuordnung_vorher : "buchung_id"
    buchung ||..o{ kontoimport_nicht_gefunden : "buchung_id"
    buchung_sammelzuordnung ||--o{ buchung_sammelzuordnung_vorher : "buchung_sammelzuordnung_id"
    haushalt ||..o{ bankkonto : "haushalt_id"
    haushalt ||..o{ bankkonto_saldo : "haushalt_id"
    haushalt ||..o{ buchung : "haushalt_id"
    haushalt ||..o{ buchung_sammelzuordnung : "haushalt_id"
    haushalt ||--o{ haushalt_komponente : "haushalt_id"
    haushalt ||--o{ haushalt_mitglied : "haushalt_id"
    haushalt ||..o| kategorie : "haushalt_id"
    haushalt ||..o{ kontoauszug : "haushalt_id"
    haushalt ||..o{ kontoimport : "haushalt_id"
    haushalt ||..o{ kontoimport_datei : "haushalt_id"
    haushalt ||..o{ kontoimport_dateiinhalt : "haushalt_id"
    haushalt ||..o{ vertrag : "haushalt_id"
    kategorie |o..o{ buchung : "kategorie_id"
    kategorie |o..o{ buchung_sammelzuordnung : "kategorie_id"
    kategorie |o..o{ buchung_sammelzuordnung_vorher : "kategorie_id"
    kategorie |o--o{ kategorie : "oberkategorie_id"
    kategorie ||..o{ vertrag : "kategorie_id"
    kontoauszug |o--o{ bankkonto_saldo : "kontoauszug_id"
    kontoauszug ||--o{ buchung_kontoauszug : "kontoauszug_id"
    kontoauszug ||--o{ kontoauszug_zeile : "kontoauszug_id"
    kontoimport ||--o{ kontoimport_datei : "kontoimport_id"
    kontoimport ||--o{ kontoimport_dateiauswahl : "kontoimport_id"
    kontoimport ||--o{ kontoimport_einzelauswahl : "kontoimport_id"
    kontoimport ||--o{ kontoimport_nicht_gefunden : "kontoimport_id"
    kontoimport_datei ||--o{ kontoauszug : "kontoimport_datei_id"
    kontoimport_datei ||--o{ kontoimport_dateiauswahl : "kontoimport_datei_id"
    kontoimport_datei ||--o{ kontoimport_dateiinhalt : "kontoimport_datei_id"
    kontoimport_datei ||--o{ kontoimport_einzelauswahl : "kontoimport_datei_id"
    nutzer ||..o| haushalt_mitglied : "nutzer_id"
    nutzer ||--o| nutzer_datenexport : "nutzer_id"
    spring_session ||--o{ spring_session_attributes : "session_primary_id"
    vertrag ||--o{ vertrag_einmalkosten : "vertrag_id"
    vertrag ||--o{ vertrag_preis : "vertrag_id"
    vertrag ||--o{ vertrag_unterbrechung : "vertrag_id"
```

## Tabellen je Modul

| Modul | Tabellen |
|-------|----------|
| `anmeldung` | `spring_session`, `spring_session_attributes` |
| `finanzen` | `bankkonto`, `bankkonto_saldo`, `buchung`, `buchung_kontoauszug`, `buchung_sammelzuordnung`, `buchung_sammelzuordnung_vorher`, `kontoauszug`, `kontoauszug_zeile`, `kontoimport`, `kontoimport_datei`, `kontoimport_dateiauswahl`, `kontoimport_dateiinhalt`, `kontoimport_einzelauswahl`, `kontoimport_nicht_gefunden` |
| `haushalt` | `haushalt`, `haushalt_komponente`, `haushalt_mitglied` |
| `kategorien` | `kategorie` |
| `nutzer` | `nutzer`, `nutzer_datenexport` |
| `vertraege` | `vertrag`, `vertrag_einmalkosten`, `vertrag_preis`, `vertrag_unterbrechung` |

## Regeln in der Datenbank

Letzte Absicherung der Regeln der Anwendung ([ADR 0024](entscheidungen/0024-validierung.md)): `CHECK` und
`UNIQUE` über mehrere Spalten.

| Tabelle | Name | Regel |
|---------|------|-------|
| `bankkonto` | `bankkonto_bank_name_nicht_leer` | `CHECK ((btrim((bank_name)::text) <> ''::text))` |
| `bankkonto` | `bankkonto_gemeinsam_sichtbar` | `CHECK (((inhaber_nutzer_id IS NOT NULL) OR sichtbar_fuer_haushalt))` |
| `bankkonto` | `bankkonto_genau_eine_bank` | `CHECK (((bank_schluessel IS NULL) <> (bank_name IS NULL)))` |
| `bankkonto` | `bankkonto_iban_bereinigt` | `CHECK (((iban)::text ~ '^[A-Z]{2}[0-9]{2}[A-Z0-9]{1,30}$'::text))` |
| `bankkonto` | `bankkonto_iban_eindeutig` | `UNIQUE (haushalt_id, iban)` |
| `bankkonto` | `bankkonto_name_nicht_leer` | `CHECK ((btrim((name)::text) <> ''::text))` |
| `bankkonto` | `bankkonto_zinssatz_bereich` | `CHECK (((zinssatz >= (0)::numeric) AND (zinssatz <= (100)::numeric)))` |
| `bankkonto_saldo` | `bankkonto_saldo_art_mit_auszug` | `CHECK (((kontoauszug_id IS NULL) = (art IS NULL)))` |
| `bankkonto_saldo` | `bankkonto_saldo_auszug_mit_auszug` | `CHECK ((((quelle)::text <> 'AUSZUG'::text) OR (kontoauszug_id IS NOT NULL)))` |
| `bankkonto_saldo` | `bankkonto_saldo_eingabe_nur_endsaldo` | `CHECK ((((quelle)::text <> 'EINGABE'::text) OR (art IS NULL) OR ((art)::text = 'ENDSALDO'::text)))` |
| `buchung` | `buchung_buchungstext_nicht_leer` | `CHECK ((btrim((buchungstext)::text) <> ''::text))` |
| `buchung` | `buchung_gegen_iban_nicht_leer` | `CHECK ((btrim((gegen_iban)::text) <> ''::text))` |
| `buchung` | `buchung_kategorie_mit_herkunft` | `CHECK (((kategorie_id IS NULL) = (kategorie_herkunft IS NULL)))` |
| `buchung` | `buchung_mandat_nicht_leer` | `CHECK ((btrim((mandat)::text) <> ''::text))` |
| `buchung` | `buchung_name_laut_bank_nicht_leer` | `CHECK ((btrim((name_laut_bank)::text) <> ''::text))` |
| `buchung` | `buchung_name_nicht_leer` | `CHECK ((btrim((name)::text) <> ''::text))` |
| `buchung` | `buchung_referenz_nicht_leer` | `CHECK ((btrim((referenz)::text) <> ''::text))` |
| `buchung` | `buchung_urspruenglich_nur_import` | `CHECK ((((herkunft)::text = 'IMPORT'::text) OR (urspruengliches_datum IS NULL)))` |
| `buchung` | `buchung_urspruenglich_nur_zusammengefuehrt` | `CHECK (((urspruengliches_datum IS NOT NULL) OR (urspruenglicher_verwendungszweck IS NULL)))` |
| `buchung` | `buchung_urspruenglicher_name_nicht_leer` | `CHECK ((btrim((urspruenglicher_name)::text) <> ''::text))` |
| `buchung` | `buchung_urspruenglicher_name_nur_zusammengefuehrt` | `CHECK (((urspruengliches_datum IS NULL) = (urspruenglicher_name IS NULL)))` |
| `buchung` | `buchung_urspruenglicher_verwendungszweck_nicht_leer` | `CHECK ((btrim((urspruenglicher_verwendungszweck)::text) <> ''::text))` |
| `buchung` | `buchung_verwendungszweck_nicht_leer` | `CHECK ((btrim((verwendungszweck)::text) <> ''::text))` |
| `buchung` | `buchung_von_hand_betrag_nicht_null` | `CHECK ((((herkunft)::text <> 'VON_HAND'::text) OR (betrag <> (0)::numeric)))` |
| `buchung` | `buchung_von_hand_mit_name` | `CHECK ((((herkunft)::text <> 'VON_HAND'::text) OR (name IS NOT NULL)))` |
| `buchung` | `buchung_von_hand_ohne_bankangaben` | `CHECK ((((herkunft)::text <> 'VON_HAND'::text) OR ((buchungstext IS NULL) AND (mandat IS NULL) AND (referenz IS NULL) AND (gegen_iban IS NULL))))` |
| `buchung` | `buchung_von_hand_ohne_name_laut_bank` | `CHECK ((((herkunft)::text <> 'VON_HAND'::text) OR (name_laut_bank IS NULL)))` |
| `buchung_sammelzuordnung` | `buchung_sammelzuordnung_eine_je_konto` | `UNIQUE (haushalt_id, bankkonto_id)` |
| `buchung_sammelzuordnung_vorher` | `buchung_sammelzuordnung_vorher_kategorie_mit_herkunft` | `CHECK (((kategorie_id IS NULL) = (kategorie_herkunft IS NULL)))` |
| `haushalt` | `haushalt_name_nicht_leer` | `CHECK ((btrim((name)::text) <> ''::text))` |
| `kategorie` | `kategorie_mindestens_eine_verwendung` | `CHECK ((fuer_buchungen OR fuer_vertraege))` |
| `kategorie` | `kategorie_name_nicht_leer` | `CHECK ((btrim((name)::text) <> ''::text))` |
| `kategorie` | `kategorie_schluessel_oder_name` | `CHECK (((schluessel IS NULL) <> (name IS NULL)))` |
| `kategorie` | `kategorie_vertraege_nur_ausgabe` | `CHECK (((NOT fuer_vertraege) OR ((art)::text = 'AUSGABE'::text)))` |
| `kontoauszug` | `kontoauszug_einer_je_datei` | `UNIQUE (haushalt_id, kontoimport_datei_id)` |
| `kontoauszug` | `kontoauszug_zeitraum_geordnet` | `CHECK ((bis >= von))` |
| `kontoauszug` | `kontoauszug_zeitraum_vollstaendig` | `CHECK (((von IS NULL) = (bis IS NULL)))` |
| `kontoauszug_zeile` | `kontoauszug_zeile_buchungstext_nicht_leer` | `CHECK ((btrim((buchungstext)::text) <> ''::text))` |
| `kontoauszug_zeile` | `kontoauszug_zeile_gegen_iban_nicht_leer` | `CHECK ((btrim((gegen_iban)::text) <> ''::text))` |
| `kontoauszug_zeile` | `kontoauszug_zeile_mandat_nicht_leer` | `CHECK ((btrim((mandat)::text) <> ''::text))` |
| `kontoauszug_zeile` | `kontoauszug_zeile_name_nicht_leer` | `CHECK ((btrim((name)::text) <> ''::text))` |
| `kontoauszug_zeile` | `kontoauszug_zeile_referenz_nicht_leer` | `CHECK ((btrim((referenz)::text) <> ''::text))` |
| `kontoauszug_zeile` | `kontoauszug_zeile_verwendungszweck_nicht_leer` | `CHECK ((btrim((verwendungszweck)::text) <> ''::text))` |
| `kontoimport` | `kontoimport_fehlversuche_nicht_negativ` | `CHECK ((fehlversuche >= 0))` |
| `kontoimport` | `kontoimport_uebernommen_am_nur_uebernommen` | `CHECK ((((zustand)::text = 'UEBERNOMMEN'::text) = (uebernommen_am IS NOT NULL)))` |
| `kontoimport_datei` | `kontoimport_datei_groesse_positiv` | `CHECK ((groesse > 0))` |
| `kontoimport_datei` | `kontoimport_datei_leseversuche_nicht_negativ` | `CHECK ((leseversuche >= 0))` |
| `kontoimport_datei` | `kontoimport_datei_name_nicht_leer` | `CHECK ((btrim((name)::text) <> ''::text))` |
| `kontoimport_datei` | `kontoimport_datei_pruefsumme_hex` | `CHECK (((pruefsumme)::text ~ '^[0-9a-f]{64}$'::text))` |
| `kontoimport_dateiinhalt` | `kontoimport_dateiinhalt_einer_je_datei` | `UNIQUE (haushalt_id, kontoimport_datei_id)` |
| `kontoimport_einzelauswahl` | `kontoimport_einzelauswahl_position_nicht_negativ` | `CHECK (("position" >= 0))` |
| `vertrag` | `vertrag_anbieter_nicht_leer` | `CHECK ((btrim((anbieter)::text) <> ''::text))` |
| `vertrag` | `vertrag_anteil_prozent_bereich` | `CHECK (((anteil_prozent > (0)::numeric) AND (anteil_prozent <= (100)::numeric)))` |
| `vertrag` | `vertrag_bezeichnung_nicht_leer` | `CHECK ((btrim((bezeichnung)::text) <> ''::text))` |
| `vertrag` | `vertrag_kuendigungsfrist_nicht_negativ` | `CHECK ((kuendigungsfrist_monate >= 0))` |
| `vertrag` | `vertrag_laufzeitende_nach_beginn` | `CHECK ((laufzeitende >= beginn))` |
| `vertrag` | `vertrag_nicht_kuendbar_ohne_frist` | `CHECK ((kuendbar OR ((verlaengerung IS NULL) AND (kuendigungsfrist_monate IS NULL))))` |
| `vertrag` | `vertrag_notiz_nicht_leer` | `CHECK ((btrim((notiz)::text) <> ''::text))` |
| `vertrag` | `vertrag_preissteigerung_betrag_positiv` | `CHECK ((preissteigerung_betrag > (0)::numeric))` |
| `vertrag` | `vertrag_preissteigerung_ein_wert` | `CHECK ( CASE WHEN (preissteigerung_art IS NULL) THEN ((preissteigerung_prozent IS NULL) AND (preissteigerung_betrag IS NULL)) ELSE ((preissteigerung_prozent IS NULL) <> (preissteigerung_betrag IS NULL)) END)` |
| `vertrag` | `vertrag_preissteigerung_prozent_bereich` | `CHECK (((preissteigerung_prozent > (0)::numeric) AND (preissteigerung_prozent <= (100)::numeric)))` |
| `vertrag` | `vertrag_preissteigerung_vollstaendig` | `CHECK ((((preissteigerung_art IS NULL) = (preissteigerung_rhythmus IS NULL)) AND ((preissteigerung_art IS NULL) = (preissteigerung_naechste_am IS NULL))))` |
| `vertrag` | `vertrag_vertragsnummer_nicht_leer` | `CHECK ((btrim((vertragsnummer)::text) <> ''::text))` |
| `vertrag_einmalkosten` | `vertrag_einmalkosten_betrag_positiv` | `CHECK ((betrag > (0)::numeric))` |
| `vertrag_einmalkosten` | `vertrag_einmalkosten_bezeichnung_nicht_leer` | `CHECK ((btrim((bezeichnung)::text) <> ''::text))` |
| `vertrag_preis` | `vertrag_preis_betrag_positiv` | `CHECK ((betrag > (0)::numeric))` |
| `vertrag_preis` | `vertrag_preis_vertrag_id_gueltig_ab_key` | `UNIQUE (vertrag_id, gueltig_ab)` |
| `vertrag_unterbrechung` | `vertrag_unterbrechung_bis_nicht_vor_von` | `CHECK ((bis >= von))` |
