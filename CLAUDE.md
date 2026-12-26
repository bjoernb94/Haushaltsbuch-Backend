# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Backend of a household-budget app ("Haushaltsbuch"): Spring Boot, Spring Modulith modular monolith, PostgreSQL,
Keycloak. Docs, comments and the README are in German; keep it that way.

## Documentation

This file only lists commands, environment traps and the one pitfall per topic; the rules live in the docs. Read the
linked section before working on a topic.

- `README.md`: setup, start, release, map of the repo.
- `docs/architektur.md`: overview on one page (containers, modules with the generated diagram, data storage,
  login in short), links to the details.
- `docs/api.md`: contract for the SPA (login, session, errors and codes, field rules, money/date format, household,
  account). Endpoints of each business module in `docs/api/<modul>.md`.
- `docs/entwicklung.md`: code conventions (modules, household separation, entities, OpenAPI, errors, logs, money,
  DB, tests, Git, names, formatting).
- `docs/glossar.md`: each domain term with its name in code, API and database.
- `docs/betrieb.md`: Docker Compose, Keycloak setup, configuration, personal data ("personenbezogene Daten": where,
  when deleted) and secrets, prod, system status, "Fehlerbilder" (look up an error by its symptom or log message).
- `docs/entscheidungen/`: ADRs (also the frontend's). Add a new ADR for an architecture decision instead of
  rewriting an old one.

Each topic lives in exactly one place; link instead of repeating, also here. Update the docs with the code.
Open follow-ups are GitHub issues, not notes in the docs.

## Commands

```bash
./mvnw verify                                                # full build incl. tests
./mvnw test -Dtest=ModularityTests                           # single test class (needs no containers)
./mvnw test -Dtest=SecurityConfigTests#healthIstOeffentlich  # single test method
./mvnw spring-boot:run                                       # run locally (dev profile, Postgres/Keycloak from compose.yaml)
python3 scripts/testdaten.py                                 # local test accounts, see docs/entwicklung.md "Testkonten"
```

Workflow scripts (`scripts/`, `--help` on each); use them instead of the individual steps:

```bash
scripts/ticket-starten.sh <typ> [<issue>] <kurzname>  # branch from fresh main (no upstream), show issue and references
scripts/ticket-starten.sh --zeigen <issue>            # only show the issue with comments and referenced issues/PRs
scripts/alles-pruefen.sh [-- <maven-args>]            # verify as in CI + generated docs committed, log in target/pruefen
scripts/pr-anlegen.sh [-x <stichwort>]… <datei>       # push, PR with label, milestone, Closes #n, checklist
                                                      # (`--help`: `-t`, `-m`, `-n`, `--trocken`, `--claude`)
scripts/ci-fehler.sh [<pr>|<branch>] [-l <lauf-id>]   # why CI failed: failed steps and relevant log lines per job
```

Generated files are checked in and CI fails if they are stale: `docs/module` and the module diagram in
`docs/architektur.md` (`ModularityTests`; only between the `module:anfang`/`module:ende` markers, the rest of the
file is written by hand), `docs/openapi.json` (`OpenApiExportTests`), `docs/datenmodell.md`
(`DatenmodellExportTests`). Run the tests and commit the result; `alles-pruefen.sh` checks it.
`DokuTests` checks links, anchors, referenced classes/tests/paths and ADR status; `OpenApiExportTests` checks the
endpoint table and per-module API docs. Write qualified names from the module on (`vertraege.vertrag.regeln`).

## Environment

- JDK version from `java.version` in `pom.xml`. No `java` on PATH, set `JAVA_HOME`: Linux
  `~/.jdks/graalvm-jdk-<version>`, macOS `$(/usr/libexec/java_home -v <version>)`.
- Podman, not Docker. Linux: rootless Podman, Testcontainers needs
  `DOCKER_HOST=unix:///run/user/1000/podman/podman.sock` (IntelliJ: `docker.host` in `~/.testcontainers.properties`).
  macOS: `podman machine` with `podman-mac-helper`
  (provides `/var/run/docker.sock`); don't set `DOCKER_HOST` there. Without it Spring-context tests fail with
  "Could not find a valid Docker environment".
- Dev DB and Keycloak run from `compose.yaml`, started separately (run configs "Umgebung starten"/"Umgebung stoppen"
  in `.run/`, not `.idea/`); tests use Testcontainers. See `docs/betrieb.md` "Docker Compose".
- Scripts must run on macOS too: Bash 3.2 (no `declare -A`, empty arrays under `set -u` only as
  `${a[@]+"${a[@]}"}`, no `sed -i`), BSD sed/grep, Python 3.9 (`from __future__ import annotations` for `X | None`).
- Formatting lives in `.editorconfig` (tabs in Java, no wildcard imports, continuation lines two tabs, not aligned to
  brackets, `else`/`catch`/`finally` on their own line); no build check. `docs/entwicklung.md` "Formatierung".

## Git workflow

Never commit to `main`; branch `feature|fix|docs|chore/<issue>-<kurzname>` via `ticket-starten.sh`, PR via
`pr-anlegen.sh` with `Closes #<n>` (label follows the prefix, release notes group by it), merge only with green
build. Release and Git workflow of both repos (backend first): README "Veröffentlichen", `docs/entwicklung.md`
"Arbeitsweise mit Git".

## Pitfalls by topic

Each line is the trap that is easy to miss; the rules are in the linked section of `docs/entwicklung.md` unless
another file is named.

- **Modules** ("Module", "Aufbau eines Fachmoduls"): only a module's root package is public; `shared` subpackages
  only if `@NamedInterface`. Split business modules by topic, never by layer (`dto`, `validierung`); a large topic
  splits into core, `ansicht` and `bearbeitung` (ADR 0049, `PaketaufbauArchitekturTests`). New business module: follow
  the checklist "Neues Fachmodul anlegen".
- **Names** ("Namen und Sprache"): domain terms in German as in `docs/glossar.md` (also test methods); English only
  for technical suffixes. "Konto" is the user account.
- **Events** ("Ereignisse zwischen Modulen"): synchronous `@EventListener` in the publisher's transaction; no
  `@TransactionalEventListener`, `@ApplicationModuleListener`, `@Async`. Events carry only IDs.
- **Login and session** ("Anmeldung und Keycloak im Code", `docs/api.md` "Anmeldung und Zugriffsschutz"): session
  login only, no bearer tokens, no redirect to Keycloak. Any `getSession` extends the session, so no endpoint may only
  read it. Every Keycloak call goes through `KeycloakNichtErreichbarException.beiAufruf(...)` (→ 503). Keycloak is on
  in every profile and test; realm changes go into `docker/keycloak/import/haushaltsbuch-realm.json` and
  `docs/betrieb.md`.
- **Access** ("Zugriffsschutz in Modulen"): new endpoints of a business module must live under its API path,
  otherwise any logged-in user reaches them. User ID only via `@NutzerId UUID` / `AngemeldeterNutzer`.
- **Households** ("Haushalte", "Trennung der Haushalte"): business data belongs to the household (`haushalt_id`,
  never `nutzer_id` as owner) and is filtered by Hibernate `@TenantId`; never filter by hand. Native SQL and mixed
  tables are not filtered. `HaushaltKontext.fuer` only in classes with `@WechseltHaushalt`, with the transaction
  started inside. Another household's IDs give 404; each business module needs that test.
- **Endpoints and entities** ("Fachendpunkte und Fach-Entities", `docs/api.md` "Fachendpunkte"): records in and out,
  never entities. `versionPruefen` before changing, `flush()` before building the response. No setters; entity method
  names follow "Methodennamen der Entities". Field meaning only in `docs/api/<modul>.md`, not in Javadoc.
- **OpenAPI** ("OpenAPI-Beschreibung"): nullable DTO fields need JSpecify `@Nullable`. No `@ApiResponse`; endpoint
  specific error codes via `@Fehlerantwort`. `POST` with `ResponseEntity.created` also needs `@ResponseStatus(CREATED)`.
  DTO and controller method names must be unique app-wide.
- **Errors** ("Fehler im Code", "Aggregatregeln"): `ProblemDetail` with a German `code`; a field code means one rule
  app-wide, check `docs/api.md` and `docs/api/*.md` before adding one and document new codes there. Request DTOs carry
  only single-field constraints; rules over several fields are aggregate rules.
- **Texts** ("Fachendpunkte und Fach-Entities"): strings are trimmed centrally, so required texts use `@NotNull`,
  never `@NotBlank`.
- **Money and dates** ("Geldbeträge und Datum im Code"): never assume one currency; amounts are `BigDecimal` with the
  currency once per object. "Today" only via the `Clock` bean.
- **Logs** ("Logs"): no personal data, also not in exception messages; name users by Keycloak ID.
- **Mails** ("Mails", `docs/betrieb.md` "Mailversand"): only via `shared.mail.Mailversand`, never inside a transaction;
  every template needs all languages (`de`, `en`), each as `.txt` and `.html` with the same wording.
- **Jobs and data export** ("Jobs", "Datenexport"): work is stored in a table, no `@Async`; tests call the job directly.
  Every module with household data needs an `Exportquelle`; add new fields of a domain object there too.
- **Database** ("Datenbank", "Regeln in der Datenbank"): schema only via Flyway (`ddl-auto: validate`), every entity
  needs a migration, shipped migrations are never changed. Commit `docs/datenmodell.md` with every migration.
- **Tests** ("Build und Tests", "Aufbau der Tests"): `@IntegrationTest`, `@ModuleTest` or `@FachmodulTest`
  (`@KeycloakTest` only for the Keycloak connection, in its two classes); no extra `@MockitoBean`s, properties or
  profiles (each is a new context). Tests log in with `oidcLogin()`, not `jwt()`, and pass the session cookie
  with `TestSitzung`, never `MockHttpSession`. `@FachmodulTest`s are not `@Transactional`.
- **Configuration** (`docs/betrieb.md` "Konfiguration"): YAML only, profiles `dev` (default) and `prod`; `prod` has
  no defaults.
- **CI and image scan** ("Build und Tests", "Schwachstellen im Image"): every action is pinned by commit SHA with a
  version comment (`@<sha> # v1.2.3`, checked by `ActionsTests`), never by tag. A Trivy finding is fixed (new build or
  update), not ignored; a `.trivyignore` entry needs reason, issue, date and `exp:`.
