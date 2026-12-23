-- =====================================================================
-- SSNS - One-time LOCAL database + app user setup
-- Run as the 'postgres' superuser, connected to the 'postgres' database.
-- Replace <choose-a-local-password> before running. Do NOT commit a real password.
-- =====================================================================
CREATE ROLE ssns_app WITH LOGIN PASSWORD 'postgres';
CREATE DATABASE ssns OWNER ssns_app ENCODING 'UTF8';
