-- =====================================================================
-- CampusFlow V1: platform, tenancy, identity and access control
-- Every tenant-owned table carries institution_id. Row-level security
-- policies are added in V10 once all tables exist.
-- =====================================================================

CREATE TABLE subscription_plan (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code            varchar(40)  NOT NULL UNIQUE,
    name            varchar(120) NOT NULL,
    max_students    integer      NOT NULL,
    max_employees   integer      NOT NULL,
    max_campuses    integer      NOT NULL DEFAULT 1,
    monthly_price   numeric(12,2) NOT NULL DEFAULT 0,
    features        jsonb        NOT NULL DEFAULT '[]'::jsonb,
    created_at      timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE institution (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code            varchar(40)  NOT NULL UNIQUE,
    name            varchar(200) NOT NULL,
    legal_name      varchar(250),
    institution_type varchar(30) NOT NULL CHECK (institution_type IN ('SCHOOL','COLLEGE','UNIVERSITY','COACHING','TRAINING','GROUP')),
    plan_id         uuid NOT NULL REFERENCES subscription_plan(id),
    status          varchar(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ONBOARDING','ACTIVE','SUSPENDED','ARCHIVED')),
    address         text,
    city            varchar(100),
    state           varchar(100),
    phone           varchar(30),
    email           varchar(200),
    website         varchar(200),
    logo_url        varchar(400),
    brand_color     varchar(9)   NOT NULL DEFAULT '#762D45',
    timezone        varchar(60)  NOT NULL DEFAULT 'Asia/Kolkata',
    currency        char(3)      NOT NULL DEFAULT 'INR',
    settings        jsonb        NOT NULL DEFAULT '{}'::jsonb,
    created_at      timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE campus (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    code            varchar(40)  NOT NULL,
    name            varchar(200) NOT NULL,
    address         text,
    latitude        numeric(9,6),
    longitude       numeric(9,6),
    created_at      timestamptz  NOT NULL DEFAULT now(),
    UNIQUE (institution_id, code)
);
CREATE INDEX ix_campus_inst ON campus(institution_id);

CREATE TABLE academic_year (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    name            varchar(40) NOT NULL,
    start_date      date NOT NULL,
    end_date        date NOT NULL,
    is_current      boolean NOT NULL DEFAULT false,
    UNIQUE (institution_id, name),
    CHECK (end_date > start_date)
);
CREATE UNIQUE INDEX ux_academic_year_current ON academic_year(institution_id) WHERE is_current;

CREATE TABLE department (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    campus_id       uuid REFERENCES campus(id),
    code            varchar(40) NOT NULL,
    name            varchar(150) NOT NULL,
    head_employee_id uuid,
    UNIQUE (institution_id, code)
);

CREATE TABLE designation (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    name            varchar(120) NOT NULL,
    staff_category  varchar(30) NOT NULL,
    UNIQUE (institution_id, name)
);

-- ---------------------------------------------------------------------
-- Identity
-- ---------------------------------------------------------------------
CREATE TABLE app_user (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid REFERENCES institution(id),          -- NULL = platform operator
    email           varchar(200) NOT NULL,
    password_hash   varchar(200) NOT NULL,
    full_name       varchar(200) NOT NULL,
    phone           varchar(30),
    status          varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','SUSPENDED','DEACTIVATED','LOCKED')),
    failed_attempts integer NOT NULL DEFAULT 0,
    locked_until    timestamptz,
    mfa_enabled     boolean NOT NULL DEFAULT false,
    mfa_secret_enc  text,
    must_change_password boolean NOT NULL DEFAULT false,
    last_login_at   timestamptz,
    password_changed_at timestamptz NOT NULL DEFAULT now(),
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_app_user_email ON app_user (lower(email));
CREATE INDEX ix_app_user_inst ON app_user(institution_id);

CREATE TABLE permission (
    code            varchar(60) PRIMARY KEY,
    module          varchar(40) NOT NULL,
    action          varchar(40) NOT NULL,
    description     varchar(250) NOT NULL,
    sensitive       boolean NOT NULL DEFAULT false,
    financial       boolean NOT NULL DEFAULT false
);

CREATE TABLE role (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid REFERENCES institution(id),          -- NULL = platform role
    code            varchar(60) NOT NULL,
    name            varchar(120) NOT NULL,
    description     varchar(300),
    portal          varchar(30) NOT NULL DEFAULT 'ADMIN',
    is_system       boolean NOT NULL DEFAULT false,
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_role_code ON role (coalesce(institution_id, '00000000-0000-0000-0000-000000000000'::uuid), code);

-- scope gives record-level (attribute) restriction for the permission
CREATE TABLE role_permission (
    role_id         uuid NOT NULL REFERENCES role(id) ON DELETE CASCADE,
    permission_code varchar(60) NOT NULL REFERENCES permission(code),
    institution_id  uuid REFERENCES institution(id),
    scope           varchar(20) NOT NULL DEFAULT 'ALL' CHECK (scope IN ('ALL','CAMPUS','DEPARTMENT','ASSIGNED','OWN','CHILDREN')),
    PRIMARY KEY (role_id, permission_code)
);

CREATE TABLE user_role (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         uuid NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    role_id         uuid NOT NULL REFERENCES role(id),
    institution_id  uuid REFERENCES institution(id),
    campus_id       uuid REFERENCES campus(id),               -- campus-level restriction
    valid_from      timestamptz NOT NULL DEFAULT now(),
    valid_until     timestamptz,                              -- temporary access
    granted_by      uuid REFERENCES app_user(id),
    created_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, role_id, campus_id)
);
CREATE INDEX ix_user_role_user ON user_role(user_id);

CREATE TABLE permission_change_log (
    id              bigserial PRIMARY KEY,
    institution_id  uuid REFERENCES institution(id),
    role_id         uuid NOT NULL REFERENCES role(id),
    permission_code varchar(60) NOT NULL,
    old_scope       varchar(20),
    new_scope       varchar(20),
    changed_by      uuid REFERENCES app_user(id),
    changed_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE login_history (
    id              bigserial PRIMARY KEY,
    institution_id  uuid REFERENCES institution(id),
    user_id         uuid REFERENCES app_user(id),
    email           varchar(200) NOT NULL,
    success         boolean NOT NULL,
    reason          varchar(60),
    ip_address      varchar(64),
    user_agent      varchar(300),
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_login_history_user ON login_history(user_id, created_at DESC);

CREATE TABLE user_session (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid REFERENCES institution(id),
    user_id         uuid NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    refresh_token_hash varchar(128) NOT NULL UNIQUE,
    ip_address      varchar(64),
    user_agent      varchar(300),
    created_at      timestamptz NOT NULL DEFAULT now(),
    last_used_at    timestamptz NOT NULL DEFAULT now(),
    expires_at      timestamptz NOT NULL,
    revoked_at      timestamptz
);
CREATE INDEX ix_user_session_user ON user_session(user_id);

CREATE TABLE password_reset_token (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid REFERENCES institution(id),
    user_id         uuid NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    token_hash      varchar(128) NOT NULL UNIQUE,
    expires_at      timestamptz NOT NULL,
    used_at         timestamptz
);

CREATE TABLE audit_log (
    id              bigserial PRIMARY KEY,
    institution_id  uuid REFERENCES institution(id),
    actor_user_id   uuid,
    actor_email     varchar(200),
    action          varchar(80)  NOT NULL,
    entity_type     varchar(60)  NOT NULL,
    entity_id       varchar(80),
    before_state    jsonb,
    after_state     jsonb,
    ip_address      varchar(64),
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_inst_time ON audit_log(institution_id, created_at DESC);
CREATE INDEX ix_audit_entity ON audit_log(entity_type, entity_id);

-- Per-tenant counters for receipt / voucher / admission numbering
CREATE TABLE institution_counter (
    institution_id  uuid NOT NULL REFERENCES institution(id),
    counter_key     varchar(40) NOT NULL,
    current_value   bigint NOT NULL DEFAULT 0,
    PRIMARY KEY (institution_id, counter_key)
);

CREATE TABLE user_dashboard_layout (
    user_id         uuid PRIMARY KEY REFERENCES app_user(id) ON DELETE CASCADE,
    institution_id  uuid REFERENCES institution(id),
    widgets         jsonb NOT NULL,
    updated_at      timestamptz NOT NULL DEFAULT now()
);

-- Permission catalogue (global, not tenant-owned)
INSERT INTO permission (code, module, action, description, sensitive, financial) VALUES
 ('platform.manage','platform','manage','Onboard institutions, manage plans and platform settings',false,false),
 ('institution.manage','institution','manage','Edit institution profile, campuses, academic years and settings',false,false),
 ('users.manage','access','manage','Create, suspend, deactivate users and reset passwords',false,false),
 ('access.manage','access','manage','Edit roles and the permission matrix',true,false),
 ('audit.read','audit','read','View audit, login and permission history',true,false),
 ('dashboard.admin','dashboard','read','View the institution command centre',false,false),
 ('student.read','student','read','View student records',false,false),
 ('student.create','student','create','Admit and create student records',false,false),
 ('student.update','student','edit','Edit student records',false,false),
 ('student.delete','student','delete','Withdraw or archive student records',false,false),
 ('student.export','student','export','Export student data',true,false),
 ('student.sensitive.read','student','sensitive','Read medical and accessibility information',true,false),
 ('admission.manage','admission','manage','Manage admission enquiries and applications',false,false),
 ('academic.manage','academic','manage','Configure programmes, classes, sections, subjects and timetable',false,false),
 ('academic.read','academic','read','View classes, timetable and syllabus',false,false),
 ('syllabus.manage','academic','edit','Update syllabus progress and lesson plans',false,false),
 ('material.manage','academic','create','Upload and assign study materials',false,false),
 ('assignment.manage','academic','create','Create and evaluate assignments',false,false),
 ('assignment.submit','academic','submit','Submit assignments as a student',false,false),
 ('attendance.mark','attendance','create','Mark class attendance',false,false),
 ('attendance.read','attendance','read','View attendance registers and reports',false,false),
 ('attendance.correct','attendance','edit','Correct submitted attendance (audited)',false,false),
 ('exam.manage','examination','manage','Create examinations and schedules',false,false),
 ('marks.enter','examination','create','Enter examination marks',false,false),
 ('marks.approve','examination','approve','Approve submitted marks',false,false),
 ('results.publish','examination','approve','Publish approved results',false,false),
 ('results.read','examination','read','View published results',false,false),
 ('fees.read','fees','read','View fee ledgers and dues',false,true),
 ('fees.configure','fees','manage','Configure fee structures, instalments and fine policies',false,true),
 ('fees.collect','fees','create','Record collections and issue receipts',false,true),
 ('fees.waive','fees','approve','Approve concessions, scholarships and fine waivers',false,true),
 ('payment.initiate','fees','create','Start an online fee payment',false,true),
 ('finance.read','finance','read','View income, expenses and budgets',false,true),
 ('expense.create','finance','create','Raise expense vouchers',false,true),
 ('expense.approve','finance','approve','Approve expense vouchers',false,true),
 ('budget.manage','finance','manage','Allocate budgets',false,true),
 ('employee.read','hrms','read','View employee directory and records',false,false),
 ('employee.manage','hrms','manage','Create and edit employee records',false,false),
 ('employee.sensitive.read','hrms','sensitive','View bank and identity details of employees',true,true),
 ('staff_attendance.self','hrms','create','Check in and out',false,false),
 ('staff_attendance.manage','hrms','manage','Manage shifts, geofences and attendance exceptions',false,false),
 ('leave.apply','hrms','create','Apply for leave',false,false),
 ('leave.approve','hrms','approve','Approve or reject leave',false,false),
 ('payroll.read','payroll','read','View payslips',false,true),
 ('payroll.prepare','payroll','create','Prepare and calculate payroll runs',false,true),
 ('payroll.approve','payroll','approve','Approve and lock payroll runs',true,true),
 ('hostel.read','hostel','read','View hostel allocation',false,false),
 ('hostel.manage','hostel','manage','Manage rooms and allocations',false,false),
 ('transport.read','transport','read','View transport allocation',false,false),
 ('transport.manage','transport','manage','Manage vehicles, routes and allocations',false,false),
 ('library.read','library','read','View library catalogue and own issues',false,false),
 ('library.manage','library','manage','Issue, return and catalogue books',false,false),
 ('operations.manage','operations','manage','Manage assets, maintenance and vendors',false,false),
 ('wellbeing.manage','wellbeing','manage','Handle restricted counselling and grievance cases',true,false),
 ('automation.manage','automation','manage','Build, enable and pause automation workflows',false,false),
 ('communication.send','communication','create','Send messages and notices',false,false),
 ('notice.read','communication','read','Read notices',false,false),
 ('integrations.manage','integrations','manage','Configure third-party integrations',true,false),
 ('reports.read','reports','read','View analytics and reports',false,false),
 ('reports.export','reports','export','Export reports to CSV/Excel',false,false);

INSERT INTO subscription_plan (code, name, max_students, max_employees, max_campuses, monthly_price, features) VALUES
 ('STARTER','Starter',500,60,1,9900,'["students","attendance","fees","notices"]'),
 ('PROFESSIONAL','Professional',3000,400,3,34900,'["students","attendance","fees","payments","exams","hrms","payroll","automation","hostel","transport","library"]'),
 ('ENTERPRISE','Enterprise',50000,5000,50,0,'["students","attendance","fees","payments","exams","hrms","payroll","automation","hostel","transport","library","integrations","sso","analytics"]');
