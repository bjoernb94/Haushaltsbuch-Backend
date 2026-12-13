# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Backend of a household-budget app ("Haushaltsbuch"). Docs, comments and the README are in German; keep it that way.

## Documentation

`README.md` is the entry point (setup, start, module overview with the Mermaid diagram). Details live in `docs/`:
`docs/api.md` (contract for the SPA: login, endpoints, error codes, money/date format, business endpoint rules;
the endpoints of each business module in `docs/api/<modul>.md`, e.g. `docs/api/vertraege.md`),
`docs/entwicklung.md` (conventions: modules, household separation, entities, errors, DB, tests, Git),
`docs/betrieb.md` (Docker Compose, Keycloak setup, configuration, prod, system status) and
`docs/entscheidungen/` (ADRs, also those of the frontend; add a new one for architecture decisions instead of
rewriting old ones).
Each topic lives in exactly one place; link instead of repeating. Update the docs together with the code.

## Commands

```bash
./mvnw verify                                       # full build incl. tests
./mvnw test -Dtest=ModularityTests                  # single test class
./mvnw test -Dtest=SecurityConfigTests#healthIsPublic  # single test method
./mvnw spring-boot:run                              # run locally (dev profile, local Postgres on :5432)
python3 scripts/testdaten.py                        # local test accounts with contracts, see docs/entwicklung.md "Testkonten"
```

Workflow scripts (`scripts/`, `--help` on each); use them instead of the individual steps:

```bash
scripts/ticket-starten.sh <typ> [<issue>] <kurzname>  # branch from fresh main (no upstream), show issue, comments, referenced issues
scripts/ticket-starten.sh --zeigen <issue>            # only show the issue with comments and the state of referenced issues/PRs
scripts/alles-pruefen.sh [-- <maven-args>]            # verify as in CI + generated docs committed, failed tests summary, log in target/pruefen
scripts/pr-anlegen.sh [-x <stichwort>]… [-n <text>] <datei>  # push, PR with label by prefix, milestone from issue, Closes #n, checklist
scripts/ci-fehler.sh [<pr>|<branch>] [-l <lauf-id>]   # why CI failed: failed steps and only the relevant log lines per job
```

- JDK 25, no `java` on PATH, set `JAVA_HOME`: on Linux `~/.jdks/graalvm-jdk-25`, on macOS
  `$(/usr/libexec/java_home -v 25)`.
- Podman, not Docker. Linux: rootless Podman, Testcontainers and Docker Compose support need
  `DOCKER_HOST=unix:///run/user/1000/podman/podman.sock`. macOS: `podman machine` with `podman-mac-helper`, which
  provides `/var/run/docker.sock`; don't set `DOCKER_HOST` there. Spring-context tests fail with
  "Could not find a valid Docker environment" otherwise. `ModularityTests` needs no containers.
- Scripts must run on macOS too: Bash 3.2 (no `declare -A`, empty arrays under `set -u` only as
  `${a[@]+"${a[@]}"}`), BSD sed/grep, Python 3.9 (`from __future__ import annotations` for `X | None`).

- Formatting rules live in `.editorconfig` (incl. IntelliJ `ij_*` entries), see `docs/entwicklung.md` "Formatierung":
  tabs in Java, no wildcard imports, continuation lines indented by two tabs (not aligned to brackets),
  `else`/`catch`/`finally` on their own line, `new String[] {…}`, annotation arrays `{"a", "b"}`. No build check.
- Shared IntelliJ run configs live in `.run/` (not `.idea/`, which is gitignored). The local dev DB is
  `jdbc:postgresql://localhost:5432/haushaltsbuch` as user `haushaltsbuch` (see `.run/Run Backend.run.xml`), from
  `compose.yaml`, started separately via the run configs "Umgebung starten"/"Umgebung stoppen".
  `flyway-maven-plugin` is in the pom only for manual `flyway:info`/`flyway:validate` runs.

## Git workflow

- Never commit to `main` directly. Every change goes on its own branch and reaches `main` via pull request
  (build must be green). Branch names: `feature/<kurzname>`, `fix/<kurzname>`, `docs/<kurzname>`,
  `chore/<kurzname>`, prefixed with the issue number if there is one (e.g. `feature/14-haushalt`). Link the
  issue in the PR with `Closes #<n>`.
- Before starting work, create the branch from an up-to-date `main` if you are still on `main`.
- Releases come only from a tag `v<version>` on `main` that matches the `pom.xml` and the image versions in
  `betrieb/compose.yaml`, with an open milestone named exactly like the tag and no open issues
  (`.github/workflows/release.yml`, README "Veröffentlichen", ADR 0015). Release notes are grouped by PR labels,
  so label PRs (`feature/` → `enhancement`, `fix/` → `bug`, `docs/` → `documentation`, `chore/` → `technisch`).

## Architecture

- Spring Boot 4.1, Spring Modulith modular monolith. Each direct subpackage of
  `de.bochmann.haushaltsbuch` (`buchungen`, `vertraege`, `versorgung`, `portfolio`, `haushalt`, `nutzer`, `anmeldung`,
  `shared`) is a module, declared in its `package-info.java`. Only the module's root package is its public API;
  subpackages are internal. `shared` is not open (ADR 0035): others may use its root package and the subpackages
  marked `@NamedInterface` in their `package-info.java` (`eingabe`, `fachdaten`, `fehler`, `geld`, `openapi`,
  `security`, `wechselkurse`, `zeit`); `systemstatus` and new subpackages are internal until marked. Only
  cross-cutting types used by several modules belong in `shared`. Login, session, security config and all Keycloak
  code live in `anmeldung` (`anmeldung.sitzung`, `anmeldung.keycloak`; API in the root: `Anmeldung` interface,
  `Identitaetsanbieter`, their exceptions, `KeycloakNichtErreichbarException`, `NutzerAbfrage`, `KomponentenAbfrage`),
  which depends only on `shared`; `nutzer` and `haushalt` depend on it.
  `ModularityTests` (`ApplicationModules.verify()`) fails on cyclic or internal cross-module access.
- Package by business domain, not by technical layer. Business modules split into topic subpackages (e.g.
  `vertraege.vertrag`, `vertraege.kategorie`, `vertraege.berechnung` for Spring-free calculations), each with its
  entity, repository, service, controller and DTOs; what other modules may use goes into the root package. Small
  modules without topics (`haushalt`) stay flat. See `docs/entwicklung.md` "Aufbau eines Fachmoduls".
- Schema is managed only by Flyway (`src/main/resources/db/migration`); Hibernate runs with
  `ddl-auto: validate`, so every new entity needs a migration. Enums: `VARCHAR(40)` + `@Enumerated(STRING)`, no
  `CHECK` constraint. Child tables of an aggregate (e.g. `@ElementCollection` tables like `vertrag_preis`) reference
  their parent with `ON DELETE CASCADE`; references to other objects (`vertrag.kategorie_id`) don't. The DB is the last safeguard (#192): `NOT NULL`, `UNIQUE`, named `CHECK ... NOT VALID` only for
  what always holds (non-empty texts, fixed ranges, rules within one row), not for the app's chosen limits; see
  `docs/entwicklung.md` "Regeln in der Datenbank". DB-only violations: `UNIQUE` → 409 `KONFLIKT`, others → 500.
- Modules inform each other via Application Events, synchronous in the publisher's transaction (ADR 0028, `docs/entwicklung.md`
  "Ereignisse zwischen Modulen"): `@EventListener` without own transaction (no `@TransactionalEventListener`,
  `@ApplicationModuleListener`, `@Async`), a failing listener rolls everything back; no Event Publication Registry.
  Event records live in the publisher's root package and carry only IDs (e.g. `haushalt.HaushaltGeloescht(haushaltId)`,
  on which every business module deletes the household's data; `vertraege` → `haushalt` dependency).
- Config is YAML-only (`application.yml`, profiles `dev` = default, `prod`). Keycloak settings are
  centralised under `haushaltsbuch.keycloak.*` and fed from env vars; `prod` has no defaults.
- Keycloak is always on, also in dev and tests: there is no `keycloak` profile and no open (permitAll) chain.
  The realm is versioned in `docker/keycloak/import/haushaltsbuch-realm.json` (imported via `--import-realm`, only
  if the realm doesn't exist yet; client secret from `KEYCLOAK_CLIENT_SECRET`, dev default `dev-secret` on both
  sides). Changes to realm settings belong in that file (and the reference steps in `docs/betrieb.md`).
- Security (`anmeldung/sitzung/SecurityConfig`): one filter chain (plus a stateless one for `/actuator/**`), session login only (no JWT resource server,
  bearer tokens are not accepted, ADR 0009; tests log in with `oidcLogin()`, not `jwt()`). There is no redirect
  to Keycloak (no `oauth2Login`): the SPA posts
  email/password to `POST /api/anmeldung`, `Anmeldung` (impl. `Sitzungsanmeldung`)/`KeycloakTokenClient` use Keycloak's password grant
  ("Direct access grants") and store the refresh token in the HTTP session (`KeycloakSitzung`);
  `SitzungErneuernFilter` refreshes it when the access token expires and ends the session if Keycloak
  refuses. Every `/api/**` response with a session carries `Sitzung-Rest`/`Sitzung-Max-Rest` (seconds,
  `SitzungRestzeitFilter`); `POST /api/sitzung/verlaengern` renews at once; SSO Session Max comes from the realm via the
  Admin API (`KeycloakRealm`, client built by `anmeldung.keycloak.KeycloakAdminClient`, also for `KeycloakIdentitaetsanbieter`). No endpoint
  may only read the session: any `getSession` extends it (ADR 0029). Sessions live in PostgreSQL via Spring Session JDBC
  (tables `spring_session*` from Flyway, cookie `SESSION`, `anmeldung.sitzung.SitzungsspeicherConfig`, ADR 0002): own JDBC
  transactions (JPA would recurse via `HaushaltTenantResolver`), unreadable attributes after an update count as logged out.
  MockMvc tests pass the cookie with `TestSitzung` (`.with(sitzung)`), never `MockHttpSession`. `/actuator/**` has its own stateless
  chain, and flash maps and `ServletRequestHandledEvent` are off, so nothing there touches the session (test in
  `SitzungControllerTests`). `POST /api/abmeldung` returns 204 and also ends the Keycloak session. Registration logs the
  user in directly. Account deletion (`POST /api/nutzer/ich/loeschung`, `nutzer.konto.KontoLoeschungService`) checks the password via
  `Anmeldung.passwortPruefen` (wrong → field code `PasswortFalsch`, never 401), deletes our data in one transaction,
  only then the Keycloak account (404 counts as deleted; failure → `kontoGeloescht: false`, data stays deleted) and
  ends the session with `Anmeldung.beenden`. Unauthenticated requests get 401; SPA CSRF cookie (`XSRF-TOKEN`). The token endpoint
  is configured explicitly (not via issuer discovery) so the app and tests start without Keycloak running.
  Keycloak roles are deliberately not mapped to authorities (no roles needed yet; see comment there).
  Every HTTP call to Keycloak uses Boot's `ClientHttpRequestFactory` bean (timeouts `spring.http.clients.*`),
  also the clients Spring Security builds itself (JWK set, client-credentials token), and runs inside
  `anmeldung.KeycloakNichtErreichbarException.beiAufruf(...)`, so an outage becomes 503
  `KEYCLOAK_NICHT_ERREICHBAR` (`KeycloakNichtErreichbarException.CODE`, handled by `anmeldung.keycloak.KeycloakFehlerBehandlung`
  ahead of `FehlerBehandlung`) instead of a hanging request or a 500.
  Open follow-ups are tracked as GitHub issues (with milestones), not in the docs.
- Access to business areas depends on the user's booked `Komponente` (stored in our DB, not as Keycloak
  roles): `SecurityConfig` maps `/api/buchungen|vertraege|versorgung|portfolio/**` to a component and
  checks it per request via `anmeldung.KomponentenAbfrage` (implemented in `haushalt`). New module endpoints must live
  under their module's path. Controllers get the user ID (`sub`) as parameter `@NutzerId UUID nutzerId` (401
  `NICHT_ANGEMELDET` without a valid `sub`, hidden in OpenAPI), other code uses `AngemeldeterNutzer.id(...)`; use
  `AngemeldeterNutzer.claims(...)` for name/email: `GET /api/nutzer/ich` reads them from the login token,
  not from Keycloak (users don't edit their data in Keycloak; a future profile area must update the session).
- Business data belongs to a household (module `haushalt`), not to a single user, so several users can share one
  Haushaltsbuch; booked components belong to the household (`haushalt_komponente`). Registration has two steps (ADR 0032):
  `POST /api/registrierung` (`nutzer`) creates only the account and user and logs in; `POST /api/haushalt` (`haushalt`)
  then creates the household with currency and components (409 if one exists). A user without household is valid:
  login checks the user exists (`anmeldung.NutzerAbfrage`, implemented in `nutzer`, else `KONTO_UNVOLLSTAENDIG`), not the household;
  `GET /api/haushalt` (and its `PUT`s) give 404 `KEIN_HAUSHALT` (`haushalt.KeinHaushaltException`) so the SPA shows
  step 2. The household is one resource (ADR 0034): `GET /api/haushalt` returns currency, components and one `version`;
  each part changes via `PUT /api/haushalt/<teil>`, which returns the whole `HaushaltAntwort`. Business tables store `haushalt_id`
  (no FK across modules; `@ElementCollection` child tables like `vertrag_preis` don't, they're loaded only via their entity), never `nutzer_id` as owner (audit columns `angelegt_von`/`geaendert_von` are fine). Another
  household's IDs must yield 404, not 403. Household separation is automatic: `FachEntity.haushaltId` is a Hibernate
  `@TenantId`, resolved by `HaushaltTenantResolver` from `HaushaltKontext` (request: logged-in user's household via
  `HaushaltAbfrage`, implemented in `haushalt` with JDBC since it runs while Hibernate opens a session;
  `HaushaltStandAbfrage` implements it and `KomponentenAbfrage` with one query per request and user (#251),
  remembered in a request attribute, cleared by `HaushaltService` on changes, nothing remembered outside a request; jobs (listeners run in the request, ADR 0028):
  `HaushaltKontext.fuer(id, ...)` with the transaction started inside, so no `@Transactional`/`@ApplicationModuleListener` on the entry method (`fuer` warns otherwise); none: `KEIN_HAUSHALT`, reads empty, saving
  fails). Don't filter business entities by hand; native SQL and tables with mixed rows (standard rows with
  `haushalt_id IS NULL`) aren't filtered and must use `HaushaltKontext.id()`; their entity carries
  `@OhneHaushaltstrennung("reason")`. Only classes with `@WechseltHaushalt("reason")` may call `HaushaltKontext.fuer`.
  `HaushaltstrennungArchitekturTests` (ArchUnit + Flyway schema) enforces both and that every table with `haushalt_id`
  belongs to a `FachEntity` (except owner tables `haushalt_mitglied`/`haushalt_komponente`). Each business module needs a test that
  another household gets 404 (helper `TestHaushalt`).
- Errors are `ProblemDetail` with a stable German `code` property (e.g. `NICHT_GEFUNDEN`, `EMAIL_BEREITS_VERGEBEN`);
  the SPA translates by code, `detail` is English and developer-only. Build them with `shared.fehler.Probleme.problem(...)`.
  `shared.fehler.FehlerBehandlung` (`@RestControllerAdvice`, extends `ResponseEntityExceptionHandler`) handles general
  errors centrally: validation (`VALIDIERUNG` with `felder` = field, constraint name, non-default annotation attributes),
  Spring MVC errors, `NichtGefundenException`, catch-all 500, and the security chain's 401/403/CSRF (entry point and
  access-denied handler delegate to `handlerExceptionResolver`). Module-specific errors stay as `@ExceptionHandler` in
  the module's controller with their own code as a constant there, and each endpoint that can return it gets
  `@Fehlerantwort(status, code)` with the same constant. New general codes go into the table in `docs/api.md`, module codes into the "Fehlercodes" table of `docs/api/<modul>.md`. Business checks in services
  (e.g. unknown/foreign category) throw `UngueltigeEingabeException(feld, code, detail)` → same `VALIDIERUNG` +
  `felder` format; field codes are PascalCase like constraint names (`Unbekannt`). The SPA maps each field code to one
  text across all forms, so a code means exactly one rule with the same `parameter` app-wide (reuse it across modules for
  the same meaning, new name for a different one, no module prefixes). Request DTOs carry only single-field
  constraints, no class-level ones. A limit shared by several requests (contract create/update/preview/resume) lives
  once: several constraints of a field as a composed constraint (`@Constraint(validatedBy = {})`, e.g. `Preisbetrag`,
  `vertraege.vertrag.regeln.Anteil`), never `@ReportAsSingleViolation` (codes stay `Positive`, `Digits` …, expanded
  by `Regelparameter.einzelregeln`), a single length as constant (`Feldlaengen`); `VertragAnfragenTests` compares them. Rules over several fields are aggregate rules (ADR 0024, `docs/entwicklung.md` "Aggregatregeln"): a Spring-free
  rule class returns all `shared.fehler.Verstoss`es, the entity overrides `FachEntity.regelverstoesse()`, which runs
  before every insert/update (also collection-only changes) and throws `UngueltigeEingabeException` with all of them.
  Paths are aggregate paths; the saving service maps them to its request (lists by business key, e.g. `gueltigAb`).
  Rules never depend on "today" or the DB; preconditions of an action stay in the action. Field rules run first, rules only
  on an otherwise valid request. An entity that derives data while setting (contract: due price steps) calls
  `regelnPruefen()` itself before computing. Contracts: `Vertragsregeln`, paths mapped by `VertragRegelpfade`.
- Logs never contain personal data (email, names, notes, request bodies), also not in exception messages
  that may get logged; name users by their Keycloak ID (`sub`). See `docs/entwicklung.md` "Logs".
- Strings in request bodies are trimmed and empty ones become `null` centrally (`shared.eingabe.Textbereinigung`): required
  texts use `@NotNull`, never `@NotBlank`; `@Unbereinigt` exempts a field (password), which then needs `@NotEmpty`.
- Money (ADR 0030): the currency is stored once per business object (`waehrung`, enum `shared.geld.Waehrung`, column
  `VARCHAR(40)`), the household has one as default and target of sums. Amounts inside an object are plain `BigDecimal`
  (column `<feld> NUMERIC(19, 2)`, JSON number), entered and computed alike; helpers in `shared.geld.Geld`; records
  normalise them with `Geld.normiert`. Request DTOs: amounts `@Digits(integer = Geld.VORKOMMASTELLEN, fraction =
  Geld.NACHKOMMASTELLEN)`, prices `@Preisbetrag` (`@Positive` + that), currency a `String` with `@NotNull @ErlaubteWaehrung` (an enum
  would fail as `ANFRAGE_UNGUELTIG`; `Regelbeschreibung` maps it to the `Waehrung` schema). `shared.geld.Betrag`
  (`{"wert": 12.34, "waehrung": "EUR"}`) is output-only, for amounts outside an object (overviews, sums over
  objects). 13 currencies (enum order = design order); never assume one: `Betrag` arithmetic only within a currency.
  Decimal places per currency (`Waehrung.nachkommastellen()`, ISO 4217: 2, ISK 0): `Geld`'s rounding methods take
  them, calculations get them passed in (contracts: `Preisprognose.nachkommastellen`); more places than the currency
  has is the aggregate rule `shared.geld.Nachkommastellen` (code `Nachkommastellen`, parameter `stellen`). When an
  object changes its currency, the entity passes every amount through `shared.geld.Waehrungswechsel.angepasst`
  (rounded, not converted) before the rules run (ADR 0033). Compute unrounded; round (`HALF_UP`) only where an amount
  arises (price, charge) or is output (ADR 0011).
  Sums over objects are in the household currency (`HaushaltKontext.waehrung()`, via `HaushaltAbfrage.waehrungVon`):
  each amount converted unrounded with the rate of its day (future: newest), only the sum rounded; an object without
  a rate is left out and the response says `unvollstaendig` (plus `umgerechnet`, `kursVom`); pattern
  `Vertragsuebersicht` (ADR 0033).
  Exchange rates: `shared.wechselkurse.Wechselkurse` (ECB reference rates, loaded on demand, cached per month in memory,
  no table; last rate up to the date, empty result without one; ADR 0031); health indicator `ezb` in the public group
  `wechselkurse`, not in `systemstatus`. Spring tests get fixed rates from `FesteKurse` (`@Primary` `Kursquelle`,
  imported by `@IntegrationTest`/`@ModuleTest`), never the internet; `@FachmodulTest`s needing the household currency
  stub `haushaltAbfrage.waehrungVon(...)`.
  Business dates are `LocalDate`, in request DTOs with `shared.zeit.PlausiblesDatum` (1900–2199, avoids overflow/DB errors as 500); "today" is `LocalDate.now(clock)` with
  the `Clock` bean (Europe/Berlin); timestamps are `Instant`, stored as `TIMESTAMPTZ` in UTC. Test-only migrations
  live in `src/test/resources/db/migration` with versions ≥ 1000.
- Business endpoints: controllers take and return records (DTOs), never entities. `POST` → 201 + `Location` + body,
  `PUT` (whole object, no `PATCH`) → 200 + body, `DELETE` → 204; calculations without saving (`POST .../vorschau`) → 200. Business calculations live only in the backend, the SPA only formats (ADR 0010); derived values are computed on read, never stored (ADR 0014; exception: due steps of a price increase are
  stored as `automatisch` prices on save, ADR 0022). Business entities extend `shared.fachdaten.FachEntity`
  (UUID id, `@Version`, audit columns `angelegt_am/_von`, `geaendert_am/_von` filled by Spring Data auditing via
  `FachdatenConfig`; see `docs/entwicklung.md` for the SQL columns). Id, version, audit columns and `versionPruefen` come
  from `shared.fachdaten.VersionierteEntity`, which other changeable entities outside business data extend too
  (`Haushalt`); audit columns carry no business meaning (no "founder" in `angelegt_von`). Entity method names
  (`docs/entwicklung.md` "Methodennamen der Entities"): `get…`/`is…` only for stored values, unprefixed nouns build
  derived objects (`daten()`), changes as object + infinitive (`waehrungSetzen`, `versionPruefen`), no setters; many
  parameters → small domain record in the entity's package (`Wiederaufnahme`), not the DTO. DTOs expose `version`; on `PUT` call `entity.versionPruefen(dto.version())`
  before changing fields, on `DELETE` with a required `@RequestParam long version` before deleting (load first so
  unknown IDs give 404) (stale version → `KonfliktException`, 409 `KONFLIKT`, ADR 0012; concurrent flushes are mapped to 409 too)
  and `flush()` before building the response, so it carries the new version. DTO names: `<Objekt>Anfrage` (create),
  `<Objekt>Aenderung` (update: same fields plus `@NotNull Long version`, shared interface, test keeps the field lists
  equal), `<Objekt>Antwort`. Field meaning lives only in `docs/api/<modul>.md` (`docs/api.md` for `haushalt`/`nutzer`);
  DTO Javadoc names the section there and only says what matters for the code (`docs/entwicklung.md` "Fachendpunkte").
  Audit columns are stored but not exposed yet (#42). Paging only for potentially large lists (`Page` serialized
  `VIA_DTO`).
- `/actuator/health/systemstatus` (public, components without details) feeds the SPA login page. The `keycloak`
  health indicator (`anmeldung/keycloak/KeycloakConfig`) caches its result for 10 s.
  `/actuator/info` (public) gives version, build time, commit and stage (`HAUSHALTSBUCH_STAGE`, enum `Stage`, read at
  startup so a missing or wrong value stops the app); see `docs/api.md`.
- Tests: Spring tests use `@IntegrationTest` (whole app, MockMvc, shared context) for web/security and cross-module
  flows, or `@ModuleTest` (`@ApplicationModuleTest` with `extraIncludes = "shared"`: Modulith otherwise drops all
  beans outside the module, incl. `FachdatenConfig` and `Clock`; it also resets Modulith's `PER_CLASS` test instance
  lifecycle to `PER_METHOD`, #59) for a module's services/repositories. Business
  modules use `@FachmodulTest` (`@ModuleTest` + a mock for `HaushaltAbfrage`, which `haushalt`
  implements; module tests load no security config or `keycloak` health indicator, so `@ModuleTest` turns off
  `validate-group-membership`); tests set the household with `HaushaltKontext.fuer(...)` and must not be `@Transactional`. Pure
  calculations get plain unit tests. All annotations live in `src/test` root package. `@IntegrationTest` mocks all Keycloak access (`Identitaetsanbieter`,
  `KeycloakRealm` (10 h), `KeycloakTokenClient`, bean `keycloakHealthIndicator`, which `KeycloakErreichbar` stubs `UP` before each test) and
  spies on `Anmeldung`; tests `@Autowired` these and stub with `when(...)`. Don't add per-class `@MockitoBean`s,
  properties or profiles without need: each variant is a new context. Create other modules' test data via their
  public API (e.g. `HaushaltService`), not mocks. One Postgres container is shared by all contexts
  (`TestcontainersConfiguration` starts it statically, image read from `compose.yaml` via `ComposeImages`; not a `@ServiceConnection` bean, since Boot stops those when a
  context closes). `csrf()` from spring-security-test permanently swaps the CSRF repository in the cached context,
  so tests asserting the real `XSRF-TOKEN` cookie need a fresh context (see `CsrfCookieTests`).
  `@KeycloakTest` is the exception to the mocks: whole app against a real Keycloak (`KeycloakTestcontainer`, realm
  import, image from `compose.yaml`, started statically like Postgres), own context; keep these tests in
  `KeycloakAdminApiTests`/`KeycloakAnbindungTests` without extra mocks or properties, unique emails per test.
- `ModularityTests` also writes Modulith docs (PlantUML/AsciiDoc) to `docs/module` (checked in, line order normalised);
  commit regenerated files and keep the Mermaid diagram in the README in sync when modules or dependencies change.
- `DatenmodellExportTests` writes a Mermaid `erDiagram` of the Flyway schema (main migrations only, own DB in the
  shared container, no Spring context) to `docs/datenmodell.md` (checked in; CI fails if stale). Commit it with
  every migration; a new table prefix needs an entry in its `MODUL_JE_PRAEFIX`.
- `OpenApiExportTests` writes the springdoc output to `docs/openapi.json` (checked in, sorted keys; CI fails if stale; the contract with the SPA, ADR 0013).
  DTO fields that can be `null` get JSpecify `@Nullable` (requests and responses); without it a field is never `null`.
  springdoc turns that into nullable types, enums become named schemas (`ModelResolver.enumsAsRef`), and all fields of
  2xx responses are `required` (nulls are always serialized).
  Field rules are described automatically (`shared.openapi.Regelbeschreibung`): every constraint as `x-regeln`
  (code + parameter, same as in `felder` via `shared.fehler.Regelparameter`), `@Unbereinigt` as `x-unbereinigt`,
  every other `String` as `x-bereinigt` (only in request schemas, `Schemaregeln` strips it elsewhere); own
  constraints expose fixed values as attributes with defaults (`PlausiblesDatum` `von`/`bis`), since all their
  attributes become parameters. `OpenApiExportTests` checks every constraint of every request is described.
  `shared.openapi.OpenApiConfig` registers `Anmeldebeschreibung` (session/CSRF security), `Schemaregeln` (required
  response fields, `x-bereinigt`) and `Fehlerantworten`, which adds the error responses centrally, so
  no `@ApiResponse` annotations: per status all possible codes (description and `enum` of `code`), the general ones
  derived (400 body/params, 401 protected, 403 `KEIN_ZUGRIFF` under `Komponente.apiPfad()`/CSRF on writes, 404 path ID,
  409 `version` in body or param, 500 always), endpoint-specific ones (handler codes, `KEYCLOAK_NICHT_ERREICHBAR`) from
  repeatable `shared.openapi.@Fehlerantwort` on the controller method (ADR 0027). `OpenApiExportTests` checks every
  code in `openapi.json` appears in `docs/api.md` or `docs/api/*.md`; controllers only get `@Tag(name = "<Fachbereich>")`, public endpoints an empty
  `@SecurityRequirements`. Controller method names become `operationId`s and DTO class names schema names: both
  descriptive and unique app-wide. `POST` returning `ResponseEntity.created(...)` also needs `@ResponseStatus(CREATED)`.
- Dev runs PostgreSQL and Keycloak from `compose.yaml`, started separately ("Umgebung starten", `podman compose up -d`)
  so restarting the backend does not restart the database; Boot's Docker Compose support is off by default
  (`DOCKER_COMPOSE_ENABLED=true` to enable). `compose.yaml` runs PostgreSQL (app DB + separate `keycloak` DB created by
  `docker/postgres/init/`) and Keycloak on port 8180 with the realm import. Tests use Testcontainers instead
  (`TestcontainersConfiguration`), Docker Compose support is skipped in tests.
