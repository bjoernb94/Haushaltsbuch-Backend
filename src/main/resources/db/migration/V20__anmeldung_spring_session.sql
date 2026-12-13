-- Sessions in der Datenbank statt im Speicher des Backends (#5, ADR 0002): Anmeldungen überstehen Neustarts und gelten
-- für alle Instanzen. Schema von Spring Session JDBC (schema-postgresql.sql), unverändert bis auf die Schreibweise;
-- Spring Session legt es nicht selbst an (spring.session.jdbc.initialize-schema: never). Abgelaufene Sessions löscht
-- Spring Session regelmäßig selbst.
CREATE TABLE spring_session (
    primary_id            CHAR(36) NOT NULL,
    session_id            CHAR(36) NOT NULL,
    creation_time         BIGINT   NOT NULL,
    last_access_time      BIGINT   NOT NULL,
    max_inactive_interval INT      NOT NULL,
    expiry_time           BIGINT   NOT NULL,
    principal_name        VARCHAR(100),
    CONSTRAINT spring_session_pk PRIMARY KEY (primary_id)
);

CREATE UNIQUE INDEX spring_session_ix1 ON spring_session (session_id);
CREATE INDEX spring_session_ix2 ON spring_session (expiry_time);
CREATE INDEX spring_session_ix3 ON spring_session (principal_name);

-- Attribute Java-serialisiert (SecurityContext, KeycloakSitzung); lassen sie sich nach einem Update nicht mehr lesen,
-- gilt die Session als abgemeldet (SitzungsspeicherConfig).
CREATE TABLE spring_session_attributes (
    session_primary_id CHAR(36)     NOT NULL,
    attribute_name     VARCHAR(200) NOT NULL,
    attribute_bytes    BYTEA        NOT NULL,
    CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name),
    CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id)
        REFERENCES spring_session (primary_id) ON DELETE CASCADE
);
