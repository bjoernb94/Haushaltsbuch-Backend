# Entscheidungen

Architekturentscheidungen (ADRs) mit Kontext, Entscheidung und Folgen. Eine Entscheidung wird
nicht nachträglich umgeschrieben: Ändert sie sich, kommt ein neuer Eintrag dazu, und der alte
bekommt den Status *ersetzt durch …*. Begriffe werden an das [Glossar](../glossar.md) angeglichen, solange die
Entscheidung dieselbe bleibt.

„(Frontend)“ kennzeichnet eine Entscheidung nur für die SPA, „(Backend und Frontend)“ eine des Backends, die der SPA
Regeln vorgibt. Ohne Zusatz ist es eine Entscheidung des Backends.

| Nr.                                                  | Entscheidung                                            | Status     |
|------------------------------------------------------|---------------------------------------------------------|------------|
| [0001](0001-modularer-monolith.md)                   | Modularer Monolith mit Spring Modulith                  | angenommen, offenes `shared` ersetzt durch [0035](0035-modul-anmeldung.md); „eine Datenbank“ meint die der Anwendung |
| [0002](0002-anmeldung-ueber-backend.md)              | Anmeldung über das Backend mit Password Grant           | angenommen |
| [0003](0003-komponenten-statt-keycloak-rollen.md)    | Gebuchte Komponenten in unserer Datenbank statt als Keycloak-Rollen | angenommen |
| [0004](0004-fachdaten-gehoeren-dem-haushalt.md)      | Fachdaten gehören dem Haushalt                          | angenommen, Anlegen des Haushalts ersetzt durch [0032](0032-registrierung-in-zwei-schritten.md) |
| [0005](0005-keine-fremdschluessel-ueber-module.md)   | Keine Fremdschlüssel über Modulgrenzen                  | angenommen |
| [0006](0006-haushaltstrennung-per-tenantid.md)       | Trennung der Haushalte per Hibernate-`@TenantId`        | angenommen |
| [0007](0007-fehler-als-problemdetail-mit-code.md)    | Fehler als `ProblemDetail` mit stabilem Code            | angenommen |
| [0008](0008-modultests-mit-shared.md)                | Modultests binden `shared` ein                          | angenommen, Mock für `KomponentenAbfrage` entfällt mit [0035](0035-modul-anmeldung.md) |
| [0009](0009-nur-session-anmeldung.md)                | Nur Session-Anmeldung, keine Bearer-Tokens              | angenommen |
| [0010](0010-berechnungen-nur-im-backend.md)          | Fachliche Berechnungen nur im Backend                   | angenommen |
| [0011](0011-rundung-von-geldbetraegen.md)            | Ungerundet rechnen, erst bei der Ausgabe runden         | angenommen |
| [0012](0012-konflikterkennung-per-version.md)        | Konflikterkennung per `version`, auch beim Löschen      | angenommen |
| [0013](0013-openapi-als-vertrag-mit-der-spa.md)      | OpenAPI-Beschreibung als Vertrag mit der SPA            | angenommen |
| [0014](0014-abgeleitete-werte-nicht-speichern.md)    | Abgeleitete Werte nicht speichern                       | angenommen, Ignorieren mitgeschickter Werte ersetzt durch [0038](0038-datum-als-string-und-strenges-lesen.md) |
| [0015](0015-release-prozess.md)                      | Release nur per Tag mit passendem Milestone             | angenommen |
| [0016](0016-oberflaeche-ohne-ui-bibliothek.md)       | Eigene Oberfläche ohne UI-Bibliothek (Frontend)         | angenommen |
| [0017](0017-standalone-signals-onpush-zoneless.md)   | Standalone, Signals, `OnPush` und zoneless (Frontend)   | angenommen |
| [0018](0018-services-halten-keine-fachdaten.md)      | Services halten keine Fachdaten (Frontend)              | angenommen, ergänzt um das Laden mit `rxResource` und den Zustand in Services |
| [0019](0019-auslieferung-ueber-nginx.md)             | Auslieferung über nginx auf demselben Origin (Frontend) | angenommen |
| [0020](0020-design-zuerst.md)                        | Design zuerst: Der Canvas ist maßgeblich (Frontend)     | angenommen |
| [0021](0021-doku-im-repo.md)                         | Dokumentation im Repo, kein Wiki                        | angenommen |
| [0022](0022-automatische-preiserhoehungen-speichern.md) | Automatische Preiserhöhungen als Preise speichern     | angenommen |
| [0023](0023-unterbrechungen-statt-pausen-status.md)  | Unterbrechungen statt Pausen-Status                   | angenommen |
| [0024](0024-validierung.md)                          | Validierung: Nur gültige Daten in der Datenbank       | angenommen |
| [0025](0025-validierung-in-der-spa.md)               | Validierung in der SPA aus der OpenAPI (Frontend)     | angenommen |
| [0026](0026-passwortrichtlinie-aus-keycloak.md)      | Passwortrichtlinie aus Keycloak (Backend und Frontend) | angenommen |
| [0027](0027-fehlercodes-in-der-openapi.md)           | Fehlercodes je Endpunkt in der OpenAPI                | angenommen |
| [0028](0028-ereignisse-synchron.md)                  | Ereignisse zwischen Modulen synchron in der Transaktion | angenommen |
| [0029](0029-restzeit-der-sitzung-als-header.md)      | Restzeit der Sitzung als Header, `/actuator` ohne Session (Backend und Frontend) | angenommen |
| [0030](0030-waehrung-je-haushalt.md)                 | Währung je Haushalt, Ausnahmen je Fachobjekt (Backend und Frontend) | angenommen, Beträge als JSON-Zahl ersetzt durch [0037](0037-dezimalwerte-als-string.md) |
| [0031](0031-wechselkurse-nur-im-cache.md)            | Wechselkurse der EZB nur im Cache                     | angenommen |
| [0032](0032-registrierung-in-zwei-schritten.md)      | Registrierung in zwei Schritten, Nutzer ohne Haushalt (Backend und Frontend) | angenommen, Erkennen von Schritt 2 ersetzt durch [0034](0034-haushalt-als-eine-ressource.md) |
| [0033](0033-summen-in-der-haushaltswaehrung.md)      | Summen in der Haushaltswährung, Anpassung beim Währungswechsel | angenommen |
| [0034](0034-haushalt-als-eine-ressource.md)         | Haushalt als eine Ressource mit einer Version (Backend und Frontend) | angenommen |
| [0035](0035-modul-anmeldung.md)                      | Modul `anmeldung`, `shared` mit benannten Schnittstellen | angenommen |
| [0036](0036-sprache-und-format-am-nutzer.md)         | Sprache und Format am Nutzer (Backend und Frontend)   | angenommen |
| [0037](0037-dezimalwerte-als-string.md)              | Dezimalwerte in der API als String (Backend und Frontend) | angenommen |
| [0038](0038-datum-als-string-und-strenges-lesen.md)  | Datum in Anfragen als String, Request-Bodys streng lesen (Backend und Frontend) | angenommen |
| [0039](0039-uebersetzung-zur-laufzeit.md)           | Übersetzung zur Laufzeit mit Transloco (Frontend)       | angenommen |
| [0040](0040-mailversand.md)                         | Mailversand über SMTP mit eigenen Textvorlagen          | angenommen, reiner Text ersetzt durch [0042](0042-mails-als-html.md) |
| [0041](0041-datenexport-im-hintergrund.md)          | Datenexport im Hintergrund, als Anhang einer Mail       | angenommen, Frage nach großen Beständen beantwortet in [0046](0046-datenexport-mit-buchungen-als-anhang.md) |
| [0042](0042-mails-als-html.md)                      | Mails als HTML mit Textfassung                          | angenommen |
| [0043](0043-kontoauszuege-in-kotlin-bibliothek.md) | Kontoauszüge in einer eigenen Kotlin-Bibliothek lesen   | angenommen, Aufruf des Bankkatalogs ersetzt durch [0044](0044-bankkonten-bank-und-sichtbarkeit.md) |
| [0044](0044-bankkonten-bank-und-sichtbarkeit.md)   | Bankkonten: Bank aus dem Bankkatalog, Sichtbarkeit an einer Stelle | angenommen |
| [0045](0045-kontostand-aus-bekanntem-kontostand.md) | Kontostand aus einem bekannten Kontostand berechnen   | angenommen, Ausgleiche ergänzt durch [0050](0050-salden-der-auszuege-als-kette.md), Teil ersetzt durch [0052](0052-salden-in-einer-tabelle.md) |
| [0046](0046-datenexport-mit-buchungen-als-anhang.md) | Datenexport mit Buchungen bleibt ein Anhang           | angenommen |
| [0047](0047-buchungen-nach-monaten-blaettern.md)    | Buchungen nach ganzen Monaten blättern                | ersetzt durch [0056](0056-buchungen-monatsweise-abrufen.md) |
| [0048](0048-fortschritt-des-kontoimports-abfragen.md) | Fortschritt des Kontoimports abfragen               | angenommen |
| [0049](0049-themen-nach-lesen-und-aendern.md)       | Große Themen nach Lesen und Ändern teilen           | angenommen |
| [0050](0050-salden-der-auszuege-als-kette.md)      | Salden der Auszüge als Kette prüfen                 | angenommen, Übergangsregel bei Überschneidung ersetzt durch [0051](0051-dubletten-beim-kontoimport.md) |
| [0051](0051-dubletten-beim-kontoimport.md)          | Dubletten beim Kontoimport nach Rangfolge der Dateien erkennen | angenommen, ergänzt um die Angaben der Bank und das Vervollständigen vorhandener Buchungen |
| [0052](0052-salden-in-einer-tabelle.md)             | Alle Salden eines Kontos in einer Tabelle           | angenommen, KS-12 beim Speichern ersetzt durch [0053](0053-import-als-ganzes-loeschen.md) |
| [0053](0053-import-als-ganzes-loeschen.md)          | Einen übernommenen Import als Ganzes löschen        | angenommen |
| [0054](0054-trace-id-nach-w3c-trace-context.md)     | Trace-ID nach W3C Trace Context in Log und Fehlerantwort (Backend und Frontend) | angenommen |
| [0055](0055-https-im-betriebspaket-mit-caddy.md)    | HTTPS im Betriebspaket mit Caddy                        | angenommen |
| [0056](0056-buchungen-monatsweise-abrufen.md)       | Buchungen monatsweise abrufen                           | angenommen |
| [0057](0057-ein-kategorienkatalog-je-haushalt.md)  | Ein Kategorienkatalog je Haushalt                       | angenommen |
| [0058](0058-kategoriezuordnung-an-der-buchung-speichern.md) | Kategoriezuordnung an der Buchung speichern     | angenommen |
| [0059](0059-gemeinsames-zuordnen-rueckgaengig-im-backend.md) | Gemeinsames Zuordnen im Backend rückgängig machen (Backend und Frontend) | angenommen |

Vorlage für neue Einträge: Datei `NNNN-kurzname.md` mit den Abschnitten *Kontext*,
*Entscheidung* und *Folgen*, Status mit Datum und Issue/PR.
