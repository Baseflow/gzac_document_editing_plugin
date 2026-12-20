-- Configurations GZAC pushes to the app; one per Documenten API. GZAC re-pushes every ~60 s with a
-- fresh service token, so a row is always at most one poll old.
create table configuration (
    id                   uuid primary key,
    plugin_id            text        not null,
    plugin_version       text        not null,
    owner_id             text,
    title                text,
    gzac_base_url        text        not null,
    service_token        text        not null,
    properties           jsonb       not null,
    granted_capabilities text[]      not null,
    updated_at           timestamptz not null
);
