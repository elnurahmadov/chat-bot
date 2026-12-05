-- Runs once, on the first start of an empty volume.
-- Only bootstraps the schema so Liquibase can keep its changelog tables there.
-- Everything else (CREATE EXTENSION vector, tables, indexes) is done by Liquibase changesets.
CREATE SCHEMA IF NOT EXISTS chatbot AUTHORIZATION CURRENT_USER;
