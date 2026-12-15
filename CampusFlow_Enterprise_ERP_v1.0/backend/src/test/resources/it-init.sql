-- Integration tests connect as a NON-superuser so that row-level security is really enforced
-- (PostgreSQL superusers bypass RLS, which would make tenant-isolation tests meaningless).
CREATE ROLE cf_app LOGIN PASSWORD 'cf_app' NOSUPERUSER NOCREATEDB NOCREATEROLE;
ALTER DATABASE campusflow_it OWNER TO cf_app;
ALTER SCHEMA public OWNER TO cf_app;
