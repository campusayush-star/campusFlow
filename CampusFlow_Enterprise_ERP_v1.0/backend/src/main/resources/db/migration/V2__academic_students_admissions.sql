-- =====================================================================
-- CampusFlow V2: academic structure, students, guardians, admissions
-- =====================================================================

CREATE TABLE program (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    department_id   uuid REFERENCES department(id),
    code            varchar(40) NOT NULL,
    name            varchar(200) NOT NULL,
    level           varchar(20) NOT NULL CHECK (level IN ('SCHOOL','UG','PG','DIPLOMA','COACHING','CERTIFICATE')),
    duration_terms  integer NOT NULL DEFAULT 1,
    UNIQUE (institution_id, code)
);

CREATE TABLE class_group (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    program_id      uuid NOT NULL REFERENCES program(id),
    name            varchar(120) NOT NULL,
    sequence        integer NOT NULL DEFAULT 0,
    UNIQUE (institution_id, program_id, name)
);

CREATE TABLE section (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    campus_id       uuid NOT NULL REFERENCES campus(id),
    class_group_id  uuid NOT NULL REFERENCES class_group(id),
    academic_year_id uuid NOT NULL REFERENCES academic_year(id),
    name            varchar(40) NOT NULL,
    capacity        integer NOT NULL DEFAULT 40,
    room            varchar(40),
    class_teacher_employee_id uuid,
    UNIQUE (class_group_id, academic_year_id, name)
);
CREATE INDEX ix_section_inst ON section(institution_id);

CREATE TABLE subject (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    code            varchar(40) NOT NULL,
    name            varchar(150) NOT NULL,
    subject_type    varchar(20) NOT NULL DEFAULT 'THEORY' CHECK (subject_type IN ('THEORY','PRACTICAL','PROJECT','ACTIVITY')),
    UNIQUE (institution_id, code)
);

-- ---------------------------------------------------------------------
-- Students
-- ---------------------------------------------------------------------
CREATE TABLE student (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    campus_id       uuid NOT NULL REFERENCES campus(id),
    admission_no    varchar(40) NOT NULL,
    student_code    varchar(40) NOT NULL,
    first_name      varchar(100) NOT NULL,
    last_name       varchar(100) NOT NULL,
    date_of_birth   date NOT NULL,
    gender          varchar(12) NOT NULL CHECK (gender IN ('FEMALE','MALE','OTHER','UNDISCLOSED')),
    email           varchar(200),
    phone           varchar(30),
    address         text,
    city            varchar(100),
    blood_group     varchar(5),
    house           varchar(40),
    photo_key       varchar(300),
    medical_info_enc text,                               -- AES-GCM, requires student.sensitive.read
    previous_school varchar(200),
    lifecycle_status varchar(20) NOT NULL DEFAULT 'ENROLLED'
        CHECK (lifecycle_status IN ('APPLICANT','ADMITTED','ENROLLED','GRADUATED','WITHDRAWN','TRANSFERRED','ALUMNI')),
    admission_date  date NOT NULL DEFAULT current_date,
    is_hosteller    boolean NOT NULL DEFAULT false,
    uses_transport  boolean NOT NULL DEFAULT false,
    user_id         uuid REFERENCES app_user(id),
    is_sample       boolean NOT NULL DEFAULT false,      -- fictional demonstration identity
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (institution_id, admission_no),
    UNIQUE (institution_id, student_code)
);
CREATE INDEX ix_student_inst_status ON student(institution_id, lifecycle_status);
CREATE INDEX ix_student_name ON student(institution_id, lower(first_name || ' ' || last_name));

CREATE TABLE guardian (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    full_name       varchar(200) NOT NULL,
    relation        varchar(30) NOT NULL,
    email           varchar(200),
    phone           varchar(30) NOT NULL,
    occupation      varchar(120),
    user_id         uuid REFERENCES app_user(id),
    consent_email   boolean NOT NULL DEFAULT true,
    consent_sms     boolean NOT NULL DEFAULT false,
    consent_whatsapp boolean NOT NULL DEFAULT false,
    data_consent_at timestamptz,                         -- DPDP guardian consent for minor's data
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_guardian_user ON guardian(user_id);

CREATE TABLE student_guardian (
    student_id      uuid NOT NULL REFERENCES student(id) ON DELETE CASCADE,
    guardian_id     uuid NOT NULL REFERENCES guardian(id) ON DELETE CASCADE,
    institution_id  uuid NOT NULL REFERENCES institution(id),
    is_primary      boolean NOT NULL DEFAULT false,
    is_emergency_contact boolean NOT NULL DEFAULT true,
    can_pickup      boolean NOT NULL DEFAULT true,
    PRIMARY KEY (student_id, guardian_id)
);
CREATE INDEX ix_student_guardian_g ON student_guardian(guardian_id);

CREATE TABLE enrolment (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    student_id      uuid NOT NULL REFERENCES student(id),
    section_id      uuid NOT NULL REFERENCES section(id),
    academic_year_id uuid NOT NULL REFERENCES academic_year(id),
    roll_no         integer,
    status          varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','PROMOTED','WITHDRAWN','COMPLETED','DETAINED')),
    start_date      date NOT NULL DEFAULT current_date,
    end_date        date,
    UNIQUE (student_id, academic_year_id)
);
CREATE INDEX ix_enrolment_section ON enrolment(section_id, status);

CREATE TABLE student_photo_history (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    student_id      uuid NOT NULL REFERENCES student(id) ON DELETE CASCADE,
    object_key      varchar(300) NOT NULL,
    uploaded_by     uuid REFERENCES app_user(id),
    replaced_at     timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE document_object (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    owner_type      varchar(40) NOT NULL,
    owner_id        uuid NOT NULL,
    doc_type        varchar(60) NOT NULL,
    object_key      varchar(300) NOT NULL UNIQUE,
    file_name       varchar(250) NOT NULL,
    content_type    varchar(120) NOT NULL,
    size_bytes      bigint NOT NULL,
    sha256          char(64) NOT NULL,
    uploaded_by     uuid REFERENCES app_user(id),
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_document_owner ON document_object(owner_type, owner_id);

CREATE TABLE lifecycle_event (
    id              bigserial PRIMARY KEY,
    institution_id  uuid NOT NULL REFERENCES institution(id),
    student_id      uuid NOT NULL REFERENCES student(id) ON DELETE CASCADE,
    from_status     varchar(20),
    to_status       varchar(20) NOT NULL,
    reason          varchar(300),
    certificate_no  varchar(60),
    actor_user_id   uuid,
    created_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE admission_enquiry (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    campus_id       uuid REFERENCES campus(id),
    program_id      uuid REFERENCES program(id),
    student_name    varchar(200) NOT NULL,
    guardian_name   varchar(200),
    phone           varchar(30) NOT NULL,
    email           varchar(200),
    source          varchar(40) NOT NULL DEFAULT 'WALK_IN',
    stage           varchar(20) NOT NULL DEFAULT 'NEW' CHECK (stage IN ('NEW','CONTACTED','VISIT_SCHEDULED','APPLICATION','ADMITTED','LOST')),
    assigned_to     uuid REFERENCES app_user(id),
    notes           text,
    external_ref    varchar(120),                        -- e.g. Zoho CRM lead id
    created_at      timestamptz NOT NULL DEFAULT now(),
    updated_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_enquiry_stage ON admission_enquiry(institution_id, stage);
