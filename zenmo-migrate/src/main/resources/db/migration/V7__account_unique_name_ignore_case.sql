-- ZEN-030: account names are unique per user and type ignoring case and surrounding spaces, like category names.
-- The API now trims names; trim the stored ones so "Visa " and "Visa" compare equal.
-- If a user already has names that only differ by case/spaces for the same type, the index fails and the whole
-- migration rolls back; rename those rows first.
UPDATE account SET name = TRIM(name) WHERE name <> TRIM(name);

ALTER TABLE account DROP CONSTRAINT account_unique_name_type_per_user;
CREATE UNIQUE INDEX account_unique_lower_name_type_per_user ON account (user_id, LOWER(name), type);
