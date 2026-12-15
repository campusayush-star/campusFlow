-- =====================================================================
-- CampusFlow V4: class attendance, syllabus, materials, assignments, exams
-- =====================================================================

CREATE TABLE attendance_session (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    section_id      uuid NOT NULL REFERENCES section(id),
    subject_id      uuid REFERENCES subject(id),
    timetable_slot_id uuid REFERENCES timetable_slot(id),
    session_date    date NOT NULL,
    period_no       smallint NOT NULL DEFAULT 0,            -- 0 = daily register
    taken_by_employee_id uuid REFERENCES employee(id),
    status          varchar(20) NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('DRAFT','SUBMITTED')),
    submitted_at    timestamptz,
    created_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (section_id, session_date, period_no)
);
CREATE INDEX ix_att_session_date ON attendance_session(institution_id, session_date);

CREATE TABLE attendance_record (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    session_id      uuid NOT NULL REFERENCES attendance_session(id) ON DELETE CASCADE,
    student_id      uuid NOT NULL REFERENCES student(id),
    status          varchar(10) NOT NULL CHECK (status IN ('PRESENT','ABSENT','LATE','EXCUSED')),
    remark          varchar(200),
    UNIQUE (session_id, student_id)
);
CREATE INDEX ix_att_record_student ON attendance_record(student_id);

CREATE TABLE attendance_correction (
    id              bigserial PRIMARY KEY,
    institution_id  uuid NOT NULL REFERENCES institution(id),
    record_id       uuid NOT NULL REFERENCES attendance_record(id) ON DELETE CASCADE,
    old_status      varchar(10) NOT NULL,
    new_status      varchar(10) NOT NULL,
    reason          varchar(300) NOT NULL,
    corrected_by    uuid NOT NULL REFERENCES app_user(id),
    corrected_at    timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE syllabus_topic (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    section_id      uuid NOT NULL REFERENCES section(id),
    subject_id      uuid NOT NULL REFERENCES subject(id),
    unit_no         integer NOT NULL,
    chapter         varchar(200) NOT NULL,
    topic           varchar(250) NOT NULL,
    session_type    varchar(20) NOT NULL DEFAULT 'LECTURE' CHECK (session_type IN ('LECTURE','PRACTICAL','REVISION','ACTIVITY')),
    planned_date    date,
    completed_date  date,
    status          varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','IN_PROGRESS','COMPLETED')),
    objectives      text,
    updated_by      uuid REFERENCES app_user(id)
);
CREATE INDEX ix_syllabus_section_subject ON syllabus_topic(section_id, subject_id);

CREATE TABLE study_material (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    section_id      uuid NOT NULL REFERENCES section(id),
    subject_id      uuid NOT NULL REFERENCES subject(id),
    title           varchar(250) NOT NULL,
    description     text,
    material_type   varchar(20) NOT NULL CHECK (material_type IN ('PDF','DOCX','PPT','IMAGE','VIDEO','WORKSHEET','LINK','OTHER')),
    document_id     uuid REFERENCES document_object(id),
    external_url    varchar(500),
    target_student_ids uuid[],                         -- NULL = whole section
    uploaded_by     uuid REFERENCES app_user(id),
    published_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_material_section ON study_material(section_id);

CREATE TABLE assignment (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    section_id      uuid NOT NULL REFERENCES section(id),
    subject_id      uuid NOT NULL REFERENCES subject(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    title           varchar(250) NOT NULL,
    instructions    text NOT NULL,
    max_marks       numeric(6,2) NOT NULL,
    due_at          timestamptz NOT NULL,
    allow_late      boolean NOT NULL DEFAULT true,
    rubric          jsonb NOT NULL DEFAULT '[]'::jsonb,
    attachment_document_id uuid REFERENCES document_object(id),
    status          varchar(20) NOT NULL DEFAULT 'PUBLISHED' CHECK (status IN ('DRAFT','PUBLISHED','CLOSED')),
    results_published boolean NOT NULL DEFAULT false,
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_assignment_section ON assignment(section_id, due_at);

CREATE TABLE assignment_submission (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    assignment_id   uuid NOT NULL REFERENCES assignment(id) ON DELETE CASCADE,
    student_id      uuid NOT NULL REFERENCES student(id),
    submitted_at    timestamptz NOT NULL DEFAULT now(),
    text_answer     text,
    document_id     uuid REFERENCES document_object(id),
    is_late         boolean NOT NULL DEFAULT false,
    status          varchar(30) NOT NULL DEFAULT 'SUBMITTED'
        CHECK (status IN ('SUBMITTED','LATE','UNDER_REVIEW','EVALUATED','RESUBMISSION_REQUIRED')),
    marks           numeric(6,2),
    feedback        text,
    evaluated_by    uuid REFERENCES app_user(id),
    evaluated_at    timestamptz,
    UNIQUE (assignment_id, student_id)
);

CREATE TABLE grading_scheme (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    name            varchar(120) NOT NULL,
    scheme_type     varchar(20) NOT NULL CHECK (scheme_type IN ('PERCENTAGE','GRADE','GPA','CGPA')),
    max_grade_point numeric(4,2),
    UNIQUE (institution_id, name)
);
CREATE TABLE grade_band (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    grading_scheme_id uuid NOT NULL REFERENCES grading_scheme(id) ON DELETE CASCADE,
    min_percent     numeric(5,2) NOT NULL,
    max_percent     numeric(5,2) NOT NULL,
    grade           varchar(5) NOT NULL,
    grade_point     numeric(4,2),
    CHECK (max_percent >= min_percent)
);

CREATE TABLE exam (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    academic_year_id uuid NOT NULL REFERENCES academic_year(id),
    class_group_id  uuid NOT NULL REFERENCES class_group(id),
    grading_scheme_id uuid NOT NULL REFERENCES grading_scheme(id),
    name            varchar(150) NOT NULL,
    exam_type       varchar(20) NOT NULL DEFAULT 'TERM' CHECK (exam_type IN ('UNIT_TEST','TERM','MIDTERM','FINAL','PRACTICAL','INTERNAL')),
    start_date      date NOT NULL,
    end_date        date NOT NULL,
    status          varchar(20) NOT NULL DEFAULT 'SCHEDULED' CHECK (status IN ('DRAFT','SCHEDULED','MARKS_ENTRY','UNDER_APPROVAL','APPROVED','PUBLISHED')),
    published_at    timestamptz,
    published_by    uuid REFERENCES app_user(id)
);

CREATE TABLE exam_paper (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    exam_id         uuid NOT NULL REFERENCES exam(id) ON DELETE CASCADE,
    subject_id      uuid NOT NULL REFERENCES subject(id),
    exam_date       date NOT NULL,
    start_time      time NOT NULL,
    duration_minutes integer NOT NULL,
    max_marks       numeric(6,2) NOT NULL,
    pass_marks      numeric(6,2) NOT NULL,
    component       varchar(20) NOT NULL DEFAULT 'THEORY' CHECK (component IN ('THEORY','PRACTICAL','INTERNAL','PROJECT','VIVA')),
    room            varchar(40),
    invigilator_employee_id uuid REFERENCES employee(id),
    UNIQUE (exam_id, subject_id, component)
);

CREATE TABLE exam_mark (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    exam_paper_id   uuid NOT NULL REFERENCES exam_paper(id) ON DELETE CASCADE,
    student_id      uuid NOT NULL REFERENCES student(id),
    marks_obtained  numeric(6,2),
    is_absent       boolean NOT NULL DEFAULT false,
    remarks         varchar(200),
    status          varchar(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','SUBMITTED','APPROVED')),
    entered_by      uuid REFERENCES app_user(id),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (exam_paper_id, student_id)
);

CREATE TABLE exam_result (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    exam_id         uuid NOT NULL REFERENCES exam(id) ON DELETE CASCADE,
    student_id      uuid NOT NULL REFERENCES student(id),
    section_id      uuid NOT NULL REFERENCES section(id),
    total_obtained  numeric(8,2) NOT NULL,
    total_max       numeric(8,2) NOT NULL,
    percentage      numeric(5,2) NOT NULL,
    grade           varchar(5) NOT NULL,
    grade_point     numeric(4,2),
    result_status   varchar(10) NOT NULL CHECK (result_status IN ('PASS','FAIL','ABSENT')),
    section_rank    integer,
    published_at    timestamptz NOT NULL DEFAULT now(),
    UNIQUE (exam_id, student_id)
);
