-- The UI and the Resource state-change notification body render label, so a State without one
-- would put nulls into a live notification.
CREATE TABLE state
(
    id                      BIGSERIAL PRIMARY KEY,
    lifecycle_definition_id BIGINT       NOT NULL,
    name                    VARCHAR(255) NOT NULL,
    label                   VARCHAR(255) NOT NULL,
    initial                 BOOLEAN      NOT NULL DEFAULT FALSE,
    terminal                BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_state_lifecycle_definition FOREIGN KEY (lifecycle_definition_id)
        REFERENCES lifecycle_definition (id) ON DELETE RESTRICT
);

-- A live state string resolves through the Definition Version Pin and the state name, so the name
-- is a natural key. A duplicate within one definition would make that lookup ambiguous.
ALTER TABLE state
    ADD CONSTRAINT uq_state_name_per_definition UNIQUE (lifecycle_definition_id, name);

-- At most one State per definition is initial. This index cannot require one, so Definition
-- Compilation refuses a definition with none.
CREATE UNIQUE INDEX uq_state_initial_per_definition
    ON state (lifecycle_definition_id)
    WHERE initial;

-- An Event may have no Transition. The Override Event only names an admin's direct
-- state change, so nothing here assumes an Event is reachable.
CREATE TABLE event
(
    id                      BIGSERIAL PRIMARY KEY,
    lifecycle_definition_id BIGINT       NOT NULL,
    name                    VARCHAR(255) NOT NULL,
    CONSTRAINT fk_event_lifecycle_definition FOREIGN KEY (lifecycle_definition_id)
        REFERENCES lifecycle_definition (id) ON DELETE RESTRICT
);

-- An Information Requirement names its Event in for_event, so the name is a natural key for the
-- same reason a state name is.
ALTER TABLE event
    ADD CONSTRAINT uq_event_name_per_definition UNIQUE (lifecycle_definition_id, name);
