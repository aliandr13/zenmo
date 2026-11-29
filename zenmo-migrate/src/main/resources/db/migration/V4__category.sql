CREATE TABLE category
(
    id         UUID PRIMARY KEY     DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES app_user (id) ON DELETE CASCADE,
    name       TEXT        NOT NULL,
    parent_id  UUID REFERENCES category (id) ON DELETE CASCADE,
    color      TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX category_user_id_idx ON category (user_id);
-- Category names are unique per user, ignoring case (matches CategoryJdbcRepository's LOWER(name) checks).
CREATE UNIQUE INDEX category_unique_lower_name_per_user ON category (user_id, LOWER(name));
