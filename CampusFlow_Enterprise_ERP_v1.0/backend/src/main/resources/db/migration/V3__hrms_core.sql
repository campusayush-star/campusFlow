-- =====================================================================
-- CampusFlow V3: employees, shifts, geofences, staff attendance, leave
-- =====================================================================

CREATE TABLE employee (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    campus_id       uuid NOT NULL REFERENCES campus(id),
    employee_code   varchar(40) NOT NULL,
    first_name      varchar(100) NOT NULL,
    last_name       varchar(100) NOT NULL,
    email           varchar(200),
    phone           varchar(30),
    date_of_birth   date,
    gender          varchar(12),
    staff_category  varchar(30) NOT NULL CHECK (staff_category IN
        ('LEADERSHIP','TEACHING','ADMINISTRATIVE','FINANCE','TRANSPORT','SUPPORT','SECURITY','HOUSEKEEPING','LIBRARY','LABORATORY','IT','MAINTENANCE','HOSTEL','OTHER')),
    department_id   uuid REFERENCES department(id),
    designation_id  uuid REFERENCES designation(id),
    reporting_manager_id uuid REFERENCES employee(id),
    employment_type varchar(20) NOT NULL DEFAULT 'PERMANENT' CHECK (employment_type IN ('PERMANENT','CONTRACT','VISITING','PROBATION')),
    joining_date    date NOT NULL,
    exit_date       date,
    status          varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ONBOARDING','ACTIVE','ON_NOTICE','EXITED')),
    work_location   varchar(120),
    photo_key       varchar(300),
    bank_account_enc text,                               -- AES-GCM, employee.sensitive.read
    bank_ifsc       varchar(15),
    pan_masked      varchar(12),
    emergency_contact_name  varchar(200),
    emergency_contact_phone varchar(30),
    user_id         uuid REFERENCES app_user(id),
    is_sample       boolean NOT NULL DEFAULT false,
    created_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (institution_id, employee_code)
);
CREATE INDEX ix_employee_dept ON employee(institution_id, department_id);
CREATE INDEX ix_employee_user ON employee(user_id);

ALTER TABLE department ADD CONSTRAINT fk_department_head FOREIGN KEY (head_employee_id) REFERENCES employee(id);
ALTER TABLE section ADD CONSTRAINT fk_section_class_teacher FOREIGN KEY (class_teacher_employee_id) REFERENCES employee(id);

CREATE TABLE teaching_assignment (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    section_id      uuid NOT NULL REFERENCES section(id),
    subject_id      uuid NOT NULL REFERENCES subject(id),
    UNIQUE (section_id, subject_id, employee_id)
);
CREATE INDEX ix_teaching_emp ON teaching_assignment(employee_id);

CREATE TABLE timetable_slot (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    section_id      uuid NOT NULL REFERENCES section(id),
    subject_id      uuid NOT NULL REFERENCES subject(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    day_of_week     smallint NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    period_no       smallint NOT NULL,
    start_time      time NOT NULL,
    end_time        time NOT NULL,
    room            varchar(40),
    UNIQUE (section_id, day_of_week, period_no)
);
CREATE INDEX ix_timetable_emp ON timetable_slot(employee_id, day_of_week);

CREATE TABLE shift (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    name            varchar(80) NOT NULL,
    start_time      time NOT NULL,
    end_time        time NOT NULL,
    grace_minutes   integer NOT NULL DEFAULT 10,
    break_minutes   integer NOT NULL DEFAULT 30,
    half_day_minutes integer NOT NULL DEFAULT 240,
    weekly_offs     varchar(30) NOT NULL DEFAULT 'SUN',
    UNIQUE (institution_id, name)
);

CREATE TABLE employee_shift (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    shift_id        uuid NOT NULL REFERENCES shift(id),
    effective_from  date NOT NULL,
    effective_to    date
);
CREATE INDEX ix_employee_shift ON employee_shift(employee_id, effective_from DESC);

CREATE TABLE geofence (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    campus_id       uuid NOT NULL REFERENCES campus(id),
    name            varchar(120) NOT NULL,
    latitude        numeric(9,6) NOT NULL,
    longitude       numeric(9,6) NOT NULL,
    radius_m        integer NOT NULL CHECK (radius_m BETWEEN 20 AND 5000),
    active          boolean NOT NULL DEFAULT true
);

CREATE TABLE attendance_qr_token (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    campus_id       uuid NOT NULL REFERENCES campus(id),
    token_hash      varchar(128) NOT NULL UNIQUE,
    valid_from      timestamptz NOT NULL,
    valid_until     timestamptz NOT NULL,
    created_by      uuid REFERENCES app_user(id)
);

CREATE TABLE holiday (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    holiday_date    date NOT NULL,
    name            varchar(150) NOT NULL,
    UNIQUE (institution_id, holiday_date)
);

CREATE TABLE staff_attendance (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    work_date       date NOT NULL,
    check_in_at     timestamptz,
    check_out_at    timestamptz,
    method          varchar(20) NOT NULL CHECK (method IN ('GEOFENCE','QR','MANUAL','FACE','BIOMETRIC','SYSTEM')),
    check_in_lat    numeric(9,6),                        -- captured only at the check-in event
    check_in_lng    numeric(9,6),
    distance_m      integer,
    status          varchar(20) NOT NULL CHECK (status IN ('PRESENT','LATE','HALF_DAY','ABSENT','ON_LEAVE','WEEKLY_OFF','HOLIDAY')),
    late_minutes    integer NOT NULL DEFAULT 0,
    early_exit_minutes integer NOT NULL DEFAULT 0,
    overtime_minutes integer NOT NULL DEFAULT 0,
    break_minutes   integer NOT NULL DEFAULT 0,
    approval_status varchar(20) NOT NULL DEFAULT 'AUTO' CHECK (approval_status IN ('AUTO','PENDING','APPROVED','REJECTED')),
    approved_by     uuid REFERENCES app_user(id),
    remarks         varchar(300),
    UNIQUE (employee_id, work_date)
);
CREATE INDEX ix_staff_att_date ON staff_attendance(institution_id, work_date);

CREATE TABLE attendance_correction_request (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    work_date       date NOT NULL,
    requested_status varchar(20) NOT NULL,
    reason          varchar(300) NOT NULL,
    status          varchar(20) NOT NULL DEFAULT 'PENDING',
    decided_by      uuid REFERENCES app_user(id),
    created_at      timestamptz NOT NULL DEFAULT now()
);

-- Optional facial verification: consent + encrypted templates only, never raw images
CREATE TABLE biometric_consent (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    subject_type    varchar(20) NOT NULL CHECK (subject_type IN ('EMPLOYEE','STUDENT')),
    subject_id      uuid NOT NULL,
    consent_by      varchar(20) NOT NULL CHECK (consent_by IN ('SELF','GUARDIAN')),
    policy_version  varchar(20) NOT NULL,
    consented_at    timestamptz NOT NULL DEFAULT now(),
    withdrawn_at    timestamptz,
    retention_until date NOT NULL
);
CREATE TABLE biometric_template (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    consent_id      uuid NOT NULL REFERENCES biometric_consent(id) ON DELETE CASCADE,
    provider        varchar(40) NOT NULL,
    template_enc    text NOT NULL,
    created_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE leave_type (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    code            varchar(20) NOT NULL,
    name            varchar(80) NOT NULL,
    annual_quota    numeric(5,1) NOT NULL,
    paid            boolean NOT NULL DEFAULT true,
    carry_forward   boolean NOT NULL DEFAULT false,
    UNIQUE (institution_id, code)
);

CREATE TABLE leave_balance (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    leave_type_id   uuid NOT NULL REFERENCES leave_type(id),
    year            integer NOT NULL,
    allocated       numeric(5,1) NOT NULL,
    used            numeric(5,1) NOT NULL DEFAULT 0,
    UNIQUE (employee_id, leave_type_id, year),
    CHECK (used >= 0)
);

CREATE TABLE leave_request (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    leave_type_id   uuid NOT NULL REFERENCES leave_type(id),
    from_date       date NOT NULL,
    to_date         date NOT NULL,
    days            numeric(5,1) NOT NULL,
    half_day        boolean NOT NULL DEFAULT false,
    reason          varchar(500) NOT NULL,
    status          varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    approver_employee_id uuid REFERENCES employee(id),
    decided_by      uuid REFERENCES app_user(id),
    decided_at      timestamptz,
    decision_note   varchar(300),
    created_at      timestamptz NOT NULL DEFAULT now(),
    CHECK (to_date >= from_date)
);
CREATE INDEX ix_leave_emp ON leave_request(employee_id, from_date);
CREATE INDEX ix_leave_status ON leave_request(institution_id, status);

-- Recruitment pipeline
CREATE TABLE job_opening (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    department_id   uuid REFERENCES department(id),
    designation_id  uuid REFERENCES designation(id),
    title           varchar(200) NOT NULL,
    positions       integer NOT NULL DEFAULT 1,
    status          varchar(20) NOT NULL DEFAULT 'OPEN',
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE job_applicant (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    job_opening_id  uuid NOT NULL REFERENCES job_opening(id),
    full_name       varchar(200) NOT NULL,
    email           varchar(200),
    phone           varchar(30),
    stage           varchar(20) NOT NULL DEFAULT 'APPLIED' CHECK (stage IN ('APPLIED','SCREENING','INTERVIEW','SELECTED','OFFERED','JOINED','REJECTED')),
    created_at      timestamptz NOT NULL DEFAULT now()
);
