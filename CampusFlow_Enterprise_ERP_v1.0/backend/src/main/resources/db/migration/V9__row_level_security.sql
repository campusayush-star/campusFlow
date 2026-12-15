-- =====================================================================
-- CampusFlow V9: PostgreSQL row-level security (defence in depth)
--
-- The application sets `app.tenant_id` on every pooled connection it
-- hands out (see TenantAwareDataSource):
--   '<uuid>'   - a tenant request: only that institution's rows are visible
--   'PLATFORM' - platform operator: no tenant rows (except institution list)
--   '*'        - trusted system jobs (seeding, schedulers, webhooks)
--   ''         - nothing set: nothing visible
-- RLS is FORCED so it also applies to the table owner. The application
-- database role must NOT be a superuser (superusers bypass RLS).
-- =====================================================================

CREATE OR REPLACE FUNCTION cf_tenant_visible(inst uuid) RETURNS boolean
LANGUAGE sql STABLE AS $$
    SELECT coalesce(current_setting('app.tenant_id', true), '') = '*'
        OR (inst IS NOT NULL AND inst::text = coalesce(current_setting('app.tenant_id', true), ''))
$$;

DO $$
DECLARE t record;
BEGIN
    FOR t IN
        SELECT c.table_name FROM information_schema.columns c
        JOIN information_schema.tables tb ON tb.table_name = c.table_name AND tb.table_schema = c.table_schema
        WHERE c.table_schema = 'public' AND c.column_name = 'institution_id' AND tb.table_type = 'BASE TABLE'
          AND c.table_name NOT IN ('app_user','role','institution')
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t.table_name);
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', t.table_name);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I USING (cf_tenant_visible(institution_id)) WITH CHECK (cf_tenant_visible(institution_id))', t.table_name);
    END LOOP;
END $$;

-- institution: tenants see their own row; platform operator sees all rows
ALTER TABLE institution ENABLE ROW LEVEL SECURITY;
ALTER TABLE institution FORCE ROW LEVEL SECURITY;
CREATE POLICY institution_visibility ON institution
    USING (cf_tenant_visible(id) OR current_setting('app.tenant_id', true) = 'PLATFORM')
    WITH CHECK (cf_tenant_visible(id) OR current_setting('app.tenant_id', true) = 'PLATFORM');

-- users and roles: tenant rows, plus platform rows (institution_id NULL) for the platform context
ALTER TABLE app_user ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_user FORCE ROW LEVEL SECURITY;
CREATE POLICY user_visibility ON app_user
    USING (cf_tenant_visible(institution_id) OR (institution_id IS NULL AND current_setting('app.tenant_id', true) = 'PLATFORM'))
    WITH CHECK (cf_tenant_visible(institution_id) OR (institution_id IS NULL AND current_setting('app.tenant_id', true) = 'PLATFORM'));

ALTER TABLE role ENABLE ROW LEVEL SECURITY;
ALTER TABLE role FORCE ROW LEVEL SECURITY;
CREATE POLICY role_visibility ON role
    USING (cf_tenant_visible(institution_id) OR (institution_id IS NULL AND current_setting('app.tenant_id', true) = 'PLATFORM'))
    WITH CHECK (cf_tenant_visible(institution_id) OR (institution_id IS NULL AND current_setting('app.tenant_id', true) = 'PLATFORM'));
