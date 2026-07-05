-- NOT NULL with no DEFAULT only works because this runs on an empty table in
-- this project's history. Against a live table with existing rows, the safe
-- sequence is: add the column nullable, backfill every row, then add the
-- NOT NULL constraint in a separate migration.
ALTER TABLE users ADD COLUMN password VARCHAR(255) NOT NULL;
ALTER TABLE users ADD COLUMN role VARCHAR(255) NOT NULL;

ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('USER', 'ADMIN'));
