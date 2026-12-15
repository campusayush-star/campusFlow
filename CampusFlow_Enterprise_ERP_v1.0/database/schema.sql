--
-- PostgreSQL database dump
--

\restrict Wd9DNkmnz0tYokv02zCUROObdzYnXW8toKthA0StRfA30d6F3X4ZF66nDbHHRO8

-- Dumped from database version 16.15 (Ubuntu 16.15-0ubuntu0.24.04.1)
-- Dumped by pg_dump version 16.15 (Ubuntu 16.15-0ubuntu0.24.04.1)

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: public; Type: SCHEMA; Schema: -; Owner: -
--

-- *not* creating schema, since initdb creates it


--
-- Name: SCHEMA public; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON SCHEMA public IS '';


--
-- Name: cf_ledger_immutable(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.cf_ledger_immutable() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'fee_ledger_entry is append-only; post a REVERSAL entry instead';
END $$;


--
-- Name: cf_tenant_visible(uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.cf_tenant_visible(inst uuid) RETURNS boolean
    LANGUAGE sql STABLE
    AS $$
    SELECT coalesce(current_setting('app.tenant_id', true), '') = '*'
        OR (inst IS NOT NULL AND inst::text = coalesce(current_setting('app.tenant_id', true), ''))
$$;


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: academic_year; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.academic_year (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    name character varying(40) NOT NULL,
    start_date date NOT NULL,
    end_date date NOT NULL,
    is_current boolean DEFAULT false NOT NULL,
    CONSTRAINT academic_year_check CHECK ((end_date > start_date))
);

ALTER TABLE ONLY public.academic_year FORCE ROW LEVEL SECURITY;


--
-- Name: activity; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.activity (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    category character varying(20) NOT NULL,
    coordinator_employee_id uuid,
    fee_amount numeric(10,2) DEFAULT 0 NOT NULL,
    CONSTRAINT activity_category_check CHECK (((category)::text = ANY ((ARRAY['SPORTS'::character varying, 'CULTURAL'::character varying, 'CLUB'::character varying, 'COMPETITION'::character varying, 'EVENT'::character varying])::text[])))
);

ALTER TABLE ONLY public.activity FORCE ROW LEVEL SECURITY;


--
-- Name: activity_participation; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.activity_participation (
    activity_id uuid NOT NULL,
    student_id uuid NOT NULL,
    institution_id uuid NOT NULL,
    achievement character varying(200)
);

ALTER TABLE ONLY public.activity_participation FORCE ROW LEVEL SECURITY;


--
-- Name: admission_enquiry; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.admission_enquiry (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    campus_id uuid,
    program_id uuid,
    student_name character varying(200) NOT NULL,
    guardian_name character varying(200),
    phone character varying(30) NOT NULL,
    email character varying(200),
    source character varying(40) DEFAULT 'WALK_IN'::character varying NOT NULL,
    stage character varying(20) DEFAULT 'NEW'::character varying NOT NULL,
    assigned_to uuid,
    notes text,
    external_ref character varying(120),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT admission_enquiry_stage_check CHECK (((stage)::text = ANY ((ARRAY['NEW'::character varying, 'CONTACTED'::character varying, 'VISIT_SCHEDULED'::character varying, 'APPLICATION'::character varying, 'ADMITTED'::character varying, 'LOST'::character varying])::text[])))
);

ALTER TABLE ONLY public.admission_enquiry FORCE ROW LEVEL SECURITY;


--
-- Name: app_user; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.app_user (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid,
    email character varying(200) NOT NULL,
    password_hash character varying(200) NOT NULL,
    full_name character varying(200) NOT NULL,
    phone character varying(30),
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    failed_attempts integer DEFAULT 0 NOT NULL,
    locked_until timestamp with time zone,
    mfa_enabled boolean DEFAULT false NOT NULL,
    mfa_secret_enc text,
    must_change_password boolean DEFAULT false NOT NULL,
    last_login_at timestamp with time zone,
    password_changed_at timestamp with time zone DEFAULT now() NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT app_user_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'SUSPENDED'::character varying, 'DEACTIVATED'::character varying, 'LOCKED'::character varying])::text[])))
);

ALTER TABLE ONLY public.app_user FORCE ROW LEVEL SECURITY;


--
-- Name: asset; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.asset (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    tag character varying(40) NOT NULL,
    name character varying(200) NOT NULL,
    category character varying(60) NOT NULL,
    location character varying(120),
    status character varying(20) DEFAULT 'IN_USE'::character varying NOT NULL
);

ALTER TABLE ONLY public.asset FORCE ROW LEVEL SECURITY;


--
-- Name: assignment; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignment (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    section_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    title character varying(250) NOT NULL,
    instructions text NOT NULL,
    max_marks numeric(6,2) NOT NULL,
    due_at timestamp with time zone NOT NULL,
    allow_late boolean DEFAULT true NOT NULL,
    rubric jsonb DEFAULT '[]'::jsonb NOT NULL,
    attachment_document_id uuid,
    status character varying(20) DEFAULT 'PUBLISHED'::character varying NOT NULL,
    results_published boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT assignment_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'PUBLISHED'::character varying, 'CLOSED'::character varying])::text[])))
);

ALTER TABLE ONLY public.assignment FORCE ROW LEVEL SECURITY;


--
-- Name: assignment_submission; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.assignment_submission (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    assignment_id uuid NOT NULL,
    student_id uuid NOT NULL,
    submitted_at timestamp with time zone DEFAULT now() NOT NULL,
    text_answer text,
    document_id uuid,
    is_late boolean DEFAULT false NOT NULL,
    status character varying(30) DEFAULT 'SUBMITTED'::character varying NOT NULL,
    marks numeric(6,2),
    feedback text,
    evaluated_by uuid,
    evaluated_at timestamp with time zone,
    CONSTRAINT assignment_submission_status_check CHECK (((status)::text = ANY ((ARRAY['SUBMITTED'::character varying, 'LATE'::character varying, 'UNDER_REVIEW'::character varying, 'EVALUATED'::character varying, 'RESUBMISSION_REQUIRED'::character varying])::text[])))
);

ALTER TABLE ONLY public.assignment_submission FORCE ROW LEVEL SECURITY;


--
-- Name: attendance_correction; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.attendance_correction (
    id bigint NOT NULL,
    institution_id uuid NOT NULL,
    record_id uuid NOT NULL,
    old_status character varying(10) NOT NULL,
    new_status character varying(10) NOT NULL,
    reason character varying(300) NOT NULL,
    corrected_by uuid NOT NULL,
    corrected_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.attendance_correction FORCE ROW LEVEL SECURITY;


--
-- Name: attendance_correction_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.attendance_correction_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: attendance_correction_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.attendance_correction_id_seq OWNED BY public.attendance_correction.id;


--
-- Name: attendance_correction_request; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.attendance_correction_request (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    work_date date NOT NULL,
    requested_status character varying(20) NOT NULL,
    reason character varying(300) NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    decided_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.attendance_correction_request FORCE ROW LEVEL SECURITY;


--
-- Name: attendance_qr_token; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.attendance_qr_token (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    campus_id uuid NOT NULL,
    token_hash character varying(128) NOT NULL,
    valid_from timestamp with time zone NOT NULL,
    valid_until timestamp with time zone NOT NULL,
    created_by uuid
);

ALTER TABLE ONLY public.attendance_qr_token FORCE ROW LEVEL SECURITY;


--
-- Name: attendance_record; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.attendance_record (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    session_id uuid NOT NULL,
    student_id uuid NOT NULL,
    status character varying(10) NOT NULL,
    remark character varying(200),
    CONSTRAINT attendance_record_status_check CHECK (((status)::text = ANY ((ARRAY['PRESENT'::character varying, 'ABSENT'::character varying, 'LATE'::character varying, 'EXCUSED'::character varying])::text[])))
);

ALTER TABLE ONLY public.attendance_record FORCE ROW LEVEL SECURITY;


--
-- Name: attendance_session; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.attendance_session (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    section_id uuid NOT NULL,
    subject_id uuid,
    timetable_slot_id uuid,
    session_date date NOT NULL,
    period_no smallint DEFAULT 0 NOT NULL,
    taken_by_employee_id uuid,
    status character varying(20) DEFAULT 'SUBMITTED'::character varying NOT NULL,
    submitted_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT attendance_session_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'SUBMITTED'::character varying])::text[])))
);

ALTER TABLE ONLY public.attendance_session FORCE ROW LEVEL SECURITY;


--
-- Name: audit_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.audit_log (
    id bigint NOT NULL,
    institution_id uuid,
    actor_user_id uuid,
    actor_email character varying(200),
    action character varying(80) NOT NULL,
    entity_type character varying(60) NOT NULL,
    entity_id character varying(80),
    before_state jsonb,
    after_state jsonb,
    ip_address character varying(64),
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.audit_log FORCE ROW LEVEL SECURITY;


--
-- Name: audit_log_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.audit_log_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: audit_log_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.audit_log_id_seq OWNED BY public.audit_log.id;


--
-- Name: automation_execution; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.automation_execution (
    id bigint NOT NULL,
    institution_id uuid NOT NULL,
    workflow_id uuid NOT NULL,
    workflow_version integer NOT NULL,
    event_key character varying(200) NOT NULL,
    status character varying(20) NOT NULL,
    detail character varying(500),
    notifications_created integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT automation_execution_status_check CHECK (((status)::text = ANY ((ARRAY['COMPLETED'::character varying, 'SKIPPED'::character varying, 'FAILED'::character varying])::text[])))
);

ALTER TABLE ONLY public.automation_execution FORCE ROW LEVEL SECURITY;


--
-- Name: automation_execution_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.automation_execution_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: automation_execution_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.automation_execution_id_seq OWNED BY public.automation_execution.id;


--
-- Name: automation_workflow; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.automation_workflow (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    code character varying(60) NOT NULL,
    name character varying(200) NOT NULL,
    description character varying(500),
    trigger_type character varying(50) NOT NULL,
    trigger_config jsonb DEFAULT '{}'::jsonb NOT NULL,
    conditions jsonb DEFAULT '[]'::jsonb NOT NULL,
    actions jsonb DEFAULT '[]'::jsonb NOT NULL,
    enabled boolean DEFAULT false NOT NULL,
    paused_until timestamp with time zone,
    version integer DEFAULT 1 NOT NULL,
    created_by uuid,
    updated_by uuid,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.automation_workflow FORCE ROW LEVEL SECURITY;


--
-- Name: automation_workflow_version; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.automation_workflow_version (
    id bigint NOT NULL,
    institution_id uuid NOT NULL,
    workflow_id uuid NOT NULL,
    version integer NOT NULL,
    snapshot jsonb NOT NULL,
    changed_by uuid,
    changed_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.automation_workflow_version FORCE ROW LEVEL SECURITY;


--
-- Name: automation_workflow_version_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.automation_workflow_version_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: automation_workflow_version_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.automation_workflow_version_id_seq OWNED BY public.automation_workflow_version.id;


--
-- Name: biometric_consent; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.biometric_consent (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    subject_type character varying(20) NOT NULL,
    subject_id uuid NOT NULL,
    consent_by character varying(20) NOT NULL,
    policy_version character varying(20) NOT NULL,
    consented_at timestamp with time zone DEFAULT now() NOT NULL,
    withdrawn_at timestamp with time zone,
    retention_until date NOT NULL,
    CONSTRAINT biometric_consent_consent_by_check CHECK (((consent_by)::text = ANY ((ARRAY['SELF'::character varying, 'GUARDIAN'::character varying])::text[]))),
    CONSTRAINT biometric_consent_subject_type_check CHECK (((subject_type)::text = ANY ((ARRAY['EMPLOYEE'::character varying, 'STUDENT'::character varying])::text[])))
);

ALTER TABLE ONLY public.biometric_consent FORCE ROW LEVEL SECURITY;


--
-- Name: biometric_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.biometric_template (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    consent_id uuid NOT NULL,
    provider character varying(40) NOT NULL,
    template_enc text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.biometric_template FORCE ROW LEVEL SECURITY;


--
-- Name: budget; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.budget (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    academic_year_id uuid NOT NULL,
    expense_category_id uuid NOT NULL,
    department_id uuid,
    amount numeric(14,2) NOT NULL,
    CONSTRAINT budget_amount_check CHECK ((amount >= (0)::numeric))
);

ALTER TABLE ONLY public.budget FORCE ROW LEVEL SECURITY;


--
-- Name: calendar_event; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.calendar_event (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    title character varying(250) NOT NULL,
    location character varying(200),
    starts_at timestamp with time zone NOT NULL,
    audience character varying(20) DEFAULT 'ALL'::character varying NOT NULL
);

ALTER TABLE ONLY public.calendar_event FORCE ROW LEVEL SECURITY;


--
-- Name: campus; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.campus (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    code character varying(40) NOT NULL,
    name character varying(200) NOT NULL,
    address text,
    latitude numeric(9,6),
    longitude numeric(9,6),
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.campus FORCE ROW LEVEL SECURITY;


--
-- Name: channel_config; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.channel_config (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    channel character varying(20) NOT NULL,
    provider character varying(40) NOT NULL,
    enabled boolean DEFAULT false NOT NULL,
    sandbox boolean DEFAULT true NOT NULL,
    sender_id character varying(120),
    secret_ref character varying(120),
    quiet_hours_start time without time zone,
    quiet_hours_end time without time zone,
    CONSTRAINT channel_config_channel_check CHECK (((channel)::text = ANY ((ARRAY['EMAIL'::character varying, 'SMS'::character varying, 'WHATSAPP'::character varying, 'IN_APP'::character varying, 'PUSH'::character varying])::text[])))
);

ALTER TABLE ONLY public.channel_config FORCE ROW LEVEL SECURITY;


--
-- Name: class_group; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.class_group (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    program_id uuid NOT NULL,
    name character varying(120) NOT NULL,
    sequence integer DEFAULT 0 NOT NULL
);

ALTER TABLE ONLY public.class_group FORCE ROW LEVEL SECURITY;


--
-- Name: communication_preference; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.communication_preference (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    user_id uuid NOT NULL,
    channel character varying(20) NOT NULL,
    opted_in boolean NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.communication_preference FORCE ROW LEVEL SECURITY;


--
-- Name: concession; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.concession (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    student_id uuid NOT NULL,
    fee_category_id uuid,
    concession_type character varying(20) NOT NULL,
    percent numeric(5,2) DEFAULT 0 NOT NULL,
    reason character varying(300) NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    requested_by uuid,
    approved_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT concession_concession_type_check CHECK (((concession_type)::text = ANY ((ARRAY['SCHOLARSHIP'::character varying, 'CONCESSION'::character varying, 'SIBLING'::character varying, 'STAFF_WARD'::character varying, 'WAIVER'::character varying])::text[]))),
    CONSTRAINT concession_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying])::text[])))
);

ALTER TABLE ONLY public.concession FORCE ROW LEVEL SECURITY;


--
-- Name: department; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.department (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    campus_id uuid,
    code character varying(40) NOT NULL,
    name character varying(150) NOT NULL,
    head_employee_id uuid
);

ALTER TABLE ONLY public.department FORCE ROW LEVEL SECURITY;


--
-- Name: designation; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.designation (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    name character varying(120) NOT NULL,
    staff_category character varying(30) NOT NULL
);

ALTER TABLE ONLY public.designation FORCE ROW LEVEL SECURITY;


--
-- Name: document_object; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.document_object (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    owner_type character varying(40) NOT NULL,
    owner_id uuid NOT NULL,
    doc_type character varying(60) NOT NULL,
    object_key character varying(300) NOT NULL,
    file_name character varying(250) NOT NULL,
    content_type character varying(120) NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 character(64) NOT NULL,
    uploaded_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.document_object FORCE ROW LEVEL SECURITY;


--
-- Name: employee; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    campus_id uuid NOT NULL,
    employee_code character varying(40) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    email character varying(200),
    phone character varying(30),
    date_of_birth date,
    gender character varying(12),
    staff_category character varying(30) NOT NULL,
    department_id uuid,
    designation_id uuid,
    reporting_manager_id uuid,
    employment_type character varying(20) DEFAULT 'PERMANENT'::character varying NOT NULL,
    joining_date date NOT NULL,
    exit_date date,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    work_location character varying(120),
    photo_key character varying(300),
    bank_account_enc text,
    bank_ifsc character varying(15),
    pan_masked character varying(12),
    emergency_contact_name character varying(200),
    emergency_contact_phone character varying(30),
    user_id uuid,
    is_sample boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT employee_employment_type_check CHECK (((employment_type)::text = ANY ((ARRAY['PERMANENT'::character varying, 'CONTRACT'::character varying, 'VISITING'::character varying, 'PROBATION'::character varying])::text[]))),
    CONSTRAINT employee_staff_category_check CHECK (((staff_category)::text = ANY ((ARRAY['LEADERSHIP'::character varying, 'TEACHING'::character varying, 'ADMINISTRATIVE'::character varying, 'FINANCE'::character varying, 'TRANSPORT'::character varying, 'SUPPORT'::character varying, 'SECURITY'::character varying, 'HOUSEKEEPING'::character varying, 'LIBRARY'::character varying, 'LABORATORY'::character varying, 'IT'::character varying, 'MAINTENANCE'::character varying, 'HOSTEL'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT employee_status_check CHECK (((status)::text = ANY ((ARRAY['ONBOARDING'::character varying, 'ACTIVE'::character varying, 'ON_NOTICE'::character varying, 'EXITED'::character varying])::text[])))
);

ALTER TABLE ONLY public.employee FORCE ROW LEVEL SECURITY;


--
-- Name: employee_shift; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.employee_shift (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    shift_id uuid NOT NULL,
    effective_from date NOT NULL,
    effective_to date
);

ALTER TABLE ONLY public.employee_shift FORCE ROW LEVEL SECURITY;


--
-- Name: enrolment; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.enrolment (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    student_id uuid NOT NULL,
    section_id uuid NOT NULL,
    academic_year_id uuid NOT NULL,
    roll_no integer,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    start_date date DEFAULT CURRENT_DATE NOT NULL,
    end_date date,
    CONSTRAINT enrolment_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'PROMOTED'::character varying, 'WITHDRAWN'::character varying, 'COMPLETED'::character varying, 'DETAINED'::character varying])::text[])))
);

ALTER TABLE ONLY public.enrolment FORCE ROW LEVEL SECURITY;


--
-- Name: exam; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.exam (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    academic_year_id uuid NOT NULL,
    class_group_id uuid NOT NULL,
    grading_scheme_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    exam_type character varying(20) DEFAULT 'TERM'::character varying NOT NULL,
    start_date date NOT NULL,
    end_date date NOT NULL,
    status character varying(20) DEFAULT 'SCHEDULED'::character varying NOT NULL,
    published_at timestamp with time zone,
    published_by uuid,
    CONSTRAINT exam_exam_type_check CHECK (((exam_type)::text = ANY ((ARRAY['UNIT_TEST'::character varying, 'TERM'::character varying, 'MIDTERM'::character varying, 'FINAL'::character varying, 'PRACTICAL'::character varying, 'INTERNAL'::character varying])::text[]))),
    CONSTRAINT exam_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'SCHEDULED'::character varying, 'MARKS_ENTRY'::character varying, 'UNDER_APPROVAL'::character varying, 'APPROVED'::character varying, 'PUBLISHED'::character varying])::text[])))
);

ALTER TABLE ONLY public.exam FORCE ROW LEVEL SECURITY;


--
-- Name: exam_mark; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.exam_mark (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    exam_paper_id uuid NOT NULL,
    student_id uuid NOT NULL,
    marks_obtained numeric(6,2),
    is_absent boolean DEFAULT false NOT NULL,
    remarks character varying(200),
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    entered_by uuid,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT exam_mark_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'SUBMITTED'::character varying, 'APPROVED'::character varying])::text[])))
);

ALTER TABLE ONLY public.exam_mark FORCE ROW LEVEL SECURITY;


--
-- Name: exam_paper; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.exam_paper (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    exam_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    exam_date date NOT NULL,
    start_time time without time zone NOT NULL,
    duration_minutes integer NOT NULL,
    max_marks numeric(6,2) NOT NULL,
    pass_marks numeric(6,2) NOT NULL,
    component character varying(20) DEFAULT 'THEORY'::character varying NOT NULL,
    room character varying(40),
    invigilator_employee_id uuid,
    CONSTRAINT exam_paper_component_check CHECK (((component)::text = ANY ((ARRAY['THEORY'::character varying, 'PRACTICAL'::character varying, 'INTERNAL'::character varying, 'PROJECT'::character varying, 'VIVA'::character varying])::text[])))
);

ALTER TABLE ONLY public.exam_paper FORCE ROW LEVEL SECURITY;


--
-- Name: exam_result; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.exam_result (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    exam_id uuid NOT NULL,
    student_id uuid NOT NULL,
    section_id uuid NOT NULL,
    total_obtained numeric(8,2) NOT NULL,
    total_max numeric(8,2) NOT NULL,
    percentage numeric(5,2) NOT NULL,
    grade character varying(5) NOT NULL,
    grade_point numeric(4,2),
    result_status character varying(10) NOT NULL,
    section_rank integer,
    published_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT exam_result_result_status_check CHECK (((result_status)::text = ANY ((ARRAY['PASS'::character varying, 'FAIL'::character varying, 'ABSENT'::character varying])::text[])))
);

ALTER TABLE ONLY public.exam_result FORCE ROW LEVEL SECURITY;


--
-- Name: expense_category; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.expense_category (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    code character varying(40) NOT NULL,
    name character varying(120) NOT NULL
);

ALTER TABLE ONLY public.expense_category FORCE ROW LEVEL SECURITY;


--
-- Name: expense_voucher; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.expense_voucher (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    voucher_no character varying(40) NOT NULL,
    expense_category_id uuid NOT NULL,
    department_id uuid,
    vendor_id uuid,
    description character varying(400) NOT NULL,
    bill_no character varying(60),
    amount numeric(14,2) NOT NULL,
    expense_date date NOT NULL,
    payment_mode character varying(20) DEFAULT 'BANK_TRANSFER'::character varying NOT NULL,
    status character varying(20) DEFAULT 'SUBMITTED'::character varying NOT NULL,
    attachment_document_id uuid,
    submitted_by uuid NOT NULL,
    approved_by uuid,
    approved_at timestamp with time zone,
    decision_note character varying(300),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT expense_voucher_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT expense_voucher_check CHECK (((approved_by IS NULL) OR (approved_by <> submitted_by))),
    CONSTRAINT expense_voucher_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'SUBMITTED'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying, 'PAID'::character varying])::text[])))
);

ALTER TABLE ONLY public.expense_voucher FORCE ROW LEVEL SECURITY;


--
-- Name: fee_category; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fee_category (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    code character varying(40) NOT NULL,
    name character varying(120) NOT NULL,
    income_head character varying(40) DEFAULT 'ACADEMIC'::character varying NOT NULL
);

ALTER TABLE ONLY public.fee_category FORCE ROW LEVEL SECURITY;


--
-- Name: fee_installment; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fee_installment (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    fee_structure_id uuid NOT NULL,
    label character varying(80) NOT NULL,
    due_date date NOT NULL,
    percent numeric(5,2) NOT NULL,
    CONSTRAINT fee_installment_percent_check CHECK (((percent > (0)::numeric) AND (percent <= (100)::numeric)))
);

ALTER TABLE ONLY public.fee_installment FORCE ROW LEVEL SECURITY;


--
-- Name: fee_ledger_entry; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fee_ledger_entry (
    id bigint NOT NULL,
    institution_id uuid NOT NULL,
    student_id uuid NOT NULL,
    student_fee_id uuid,
    entry_type character varying(20) NOT NULL,
    debit numeric(12,2) DEFAULT 0 NOT NULL,
    credit numeric(12,2) DEFAULT 0 NOT NULL,
    narration character varying(300) NOT NULL,
    reference character varying(120),
    reverses_entry_id bigint,
    created_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT fee_ledger_entry_check CHECK (((debit >= (0)::numeric) AND (credit >= (0)::numeric) AND ((debit > (0)::numeric) OR (credit > (0)::numeric)))),
    CONSTRAINT fee_ledger_entry_entry_type_check CHECK (((entry_type)::text = ANY ((ARRAY['CHARGE'::character varying, 'FINE'::character varying, 'CONCESSION'::character varying, 'PAYMENT'::character varying, 'REVERSAL'::character varying, 'WAIVER'::character varying, 'ADJUSTMENT'::character varying])::text[])))
);

ALTER TABLE ONLY public.fee_ledger_entry FORCE ROW LEVEL SECURITY;


--
-- Name: fee_ledger_entry_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.fee_ledger_entry_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: fee_ledger_entry_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.fee_ledger_entry_id_seq OWNED BY public.fee_ledger_entry.id;


--
-- Name: fee_structure; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.fee_structure (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    academic_year_id uuid NOT NULL,
    fee_category_id uuid NOT NULL,
    name character varying(200) NOT NULL,
    program_id uuid,
    class_group_id uuid,
    applicability character varying(20) DEFAULT 'ALL'::character varying NOT NULL,
    amount numeric(12,2) NOT NULL,
    late_fine_policy_id uuid,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT fee_structure_amount_check CHECK ((amount >= (0)::numeric)),
    CONSTRAINT fee_structure_applicability_check CHECK (((applicability)::text = ANY ((ARRAY['ALL'::character varying, 'HOSTELLER'::character varying, 'DAY_SCHOLAR'::character varying, 'TRANSPORT'::character varying, 'OPTIONAL'::character varying, 'NEW_ADMISSION'::character varying])::text[])))
);

ALTER TABLE ONLY public.fee_structure FORCE ROW LEVEL SECURITY;


--
-- Name: flyway_schema_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.flyway_schema_history (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


--
-- Name: geofence; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.geofence (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    campus_id uuid NOT NULL,
    name character varying(120) NOT NULL,
    latitude numeric(9,6) NOT NULL,
    longitude numeric(9,6) NOT NULL,
    radius_m integer NOT NULL,
    active boolean DEFAULT true NOT NULL,
    CONSTRAINT geofence_radius_m_check CHECK (((radius_m >= 20) AND (radius_m <= 5000)))
);

ALTER TABLE ONLY public.geofence FORCE ROW LEVEL SECURITY;


--
-- Name: grade_band; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.grade_band (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    grading_scheme_id uuid NOT NULL,
    min_percent numeric(5,2) NOT NULL,
    max_percent numeric(5,2) NOT NULL,
    grade character varying(5) NOT NULL,
    grade_point numeric(4,2),
    CONSTRAINT grade_band_check CHECK ((max_percent >= min_percent))
);

ALTER TABLE ONLY public.grade_band FORCE ROW LEVEL SECURITY;


--
-- Name: grading_scheme; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.grading_scheme (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    name character varying(120) NOT NULL,
    scheme_type character varying(20) NOT NULL,
    max_grade_point numeric(4,2),
    CONSTRAINT grading_scheme_scheme_type_check CHECK (((scheme_type)::text = ANY ((ARRAY['PERCENTAGE'::character varying, 'GRADE'::character varying, 'GPA'::character varying, 'CGPA'::character varying])::text[])))
);

ALTER TABLE ONLY public.grading_scheme FORCE ROW LEVEL SECURITY;


--
-- Name: guardian; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.guardian (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    full_name character varying(200) NOT NULL,
    relation character varying(30) NOT NULL,
    email character varying(200),
    phone character varying(30) NOT NULL,
    occupation character varying(120),
    user_id uuid,
    consent_email boolean DEFAULT true NOT NULL,
    consent_sms boolean DEFAULT false NOT NULL,
    consent_whatsapp boolean DEFAULT false NOT NULL,
    data_consent_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.guardian FORCE ROW LEVEL SECURITY;


--
-- Name: holiday; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.holiday (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    holiday_date date NOT NULL,
    name character varying(150) NOT NULL
);

ALTER TABLE ONLY public.holiday FORCE ROW LEVEL SECURITY;


--
-- Name: hostel; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.hostel (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    campus_id uuid NOT NULL,
    name character varying(120) NOT NULL,
    gender_policy character varying(10) DEFAULT 'MIXED'::character varying NOT NULL,
    warden_employee_id uuid,
    CONSTRAINT hostel_gender_policy_check CHECK (((gender_policy)::text = ANY ((ARRAY['BOYS'::character varying, 'GIRLS'::character varying, 'MIXED'::character varying])::text[])))
);

ALTER TABLE ONLY public.hostel FORCE ROW LEVEL SECURITY;


--
-- Name: hostel_allocation; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.hostel_allocation (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    room_id uuid NOT NULL,
    student_id uuid NOT NULL,
    bed_label character varying(10) NOT NULL,
    meal_plan character varying(20) DEFAULT 'VEG'::character varying NOT NULL,
    check_in_date date NOT NULL,
    check_out_date date,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    CONSTRAINT hostel_allocation_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'CHECKED_OUT'::character varying])::text[])))
);

ALTER TABLE ONLY public.hostel_allocation FORCE ROW LEVEL SECURITY;


--
-- Name: hostel_room; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.hostel_room (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    hostel_id uuid NOT NULL,
    room_no character varying(20) NOT NULL,
    floor integer DEFAULT 0 NOT NULL,
    capacity integer NOT NULL,
    room_type character varying(30) DEFAULT 'TWO_SHARING'::character varying NOT NULL,
    CONSTRAINT hostel_room_capacity_check CHECK ((capacity > 0))
);

ALTER TABLE ONLY public.hostel_room FORCE ROW LEVEL SECURITY;


--
-- Name: institution; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.institution (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    code character varying(40) NOT NULL,
    name character varying(200) NOT NULL,
    legal_name character varying(250),
    institution_type character varying(30) NOT NULL,
    plan_id uuid NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL,
    address text,
    city character varying(100),
    state character varying(100),
    phone character varying(30),
    email character varying(200),
    website character varying(200),
    logo_url character varying(400),
    brand_color character varying(9) DEFAULT '#762D45'::character varying NOT NULL,
    timezone character varying(60) DEFAULT 'Asia/Kolkata'::character varying NOT NULL,
    currency character(3) DEFAULT 'INR'::bpchar NOT NULL,
    settings jsonb DEFAULT '{}'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT institution_institution_type_check CHECK (((institution_type)::text = ANY ((ARRAY['SCHOOL'::character varying, 'COLLEGE'::character varying, 'UNIVERSITY'::character varying, 'COACHING'::character varying, 'TRAINING'::character varying, 'GROUP'::character varying])::text[]))),
    CONSTRAINT institution_status_check CHECK (((status)::text = ANY ((ARRAY['ONBOARDING'::character varying, 'ACTIVE'::character varying, 'SUSPENDED'::character varying, 'ARCHIVED'::character varying])::text[])))
);

ALTER TABLE ONLY public.institution FORCE ROW LEVEL SECURITY;


--
-- Name: institution_counter; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.institution_counter (
    institution_id uuid NOT NULL,
    counter_key character varying(40) NOT NULL,
    current_value bigint DEFAULT 0 NOT NULL
);

ALTER TABLE ONLY public.institution_counter FORCE ROW LEVEL SECURITY;


--
-- Name: integration_connection; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.integration_connection (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    provider character varying(30) NOT NULL,
    category character varying(20) NOT NULL,
    status character varying(20) DEFAULT 'NOT_CONFIGURED'::character varying NOT NULL,
    mode character varying(20) DEFAULT 'MOCK'::character varying NOT NULL,
    settings jsonb DEFAULT '{}'::jsonb NOT NULL,
    secret_ref character varying(120),
    record_owner character varying(20) DEFAULT 'CAMPUSFLOW'::character varying NOT NULL,
    sync_direction character varying(20) DEFAULT 'OUTBOUND'::character varying NOT NULL,
    last_sync_at timestamp with time zone,
    last_error character varying(500),
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT integration_connection_mode_check CHECK (((mode)::text = ANY ((ARRAY['MOCK'::character varying, 'SANDBOX'::character varying, 'LIVE'::character varying])::text[]))),
    CONSTRAINT integration_connection_status_check CHECK (((status)::text = ANY ((ARRAY['NOT_CONFIGURED'::character varying, 'SANDBOX'::character varying, 'CONNECTED'::character varying, 'ERROR'::character varying, 'DISCONNECTED'::character varying])::text[])))
);

ALTER TABLE ONLY public.integration_connection FORCE ROW LEVEL SECURITY;


--
-- Name: integration_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.integration_log (
    id bigint NOT NULL,
    institution_id uuid NOT NULL,
    connection_id uuid NOT NULL,
    operation character varying(60) NOT NULL,
    status character varying(20) NOT NULL,
    message character varying(500),
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.integration_log FORCE ROW LEVEL SECURITY;


--
-- Name: integration_log_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.integration_log_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: integration_log_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.integration_log_id_seq OWNED BY public.integration_log.id;


--
-- Name: integration_mapping; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.integration_mapping (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    provider character varying(30) NOT NULL,
    entity_type character varying(40) NOT NULL,
    local_id uuid NOT NULL,
    external_id character varying(120) NOT NULL
);

ALTER TABLE ONLY public.integration_mapping FORCE ROW LEVEL SECURITY;


--
-- Name: job_applicant; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.job_applicant (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    job_opening_id uuid NOT NULL,
    full_name character varying(200) NOT NULL,
    email character varying(200),
    phone character varying(30),
    stage character varying(20) DEFAULT 'APPLIED'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT job_applicant_stage_check CHECK (((stage)::text = ANY ((ARRAY['APPLIED'::character varying, 'SCREENING'::character varying, 'INTERVIEW'::character varying, 'SELECTED'::character varying, 'OFFERED'::character varying, 'JOINED'::character varying, 'REJECTED'::character varying])::text[])))
);

ALTER TABLE ONLY public.job_applicant FORCE ROW LEVEL SECURITY;


--
-- Name: job_opening; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.job_opening (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    department_id uuid,
    designation_id uuid,
    title character varying(200) NOT NULL,
    positions integer DEFAULT 1 NOT NULL,
    status character varying(20) DEFAULT 'OPEN'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.job_opening FORCE ROW LEVEL SECURITY;


--
-- Name: late_fine_policy; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.late_fine_policy (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    name character varying(120) NOT NULL,
    fine_type character varying(20) NOT NULL,
    amount numeric(12,2) DEFAULT 0 NOT NULL,
    percent numeric(6,3) DEFAULT 0 NOT NULL,
    grace_days integer DEFAULT 0 NOT NULL,
    max_amount numeric(12,2),
    CONSTRAINT late_fine_policy_fine_type_check CHECK (((fine_type)::text = ANY ((ARRAY['NONE'::character varying, 'FIXED'::character varying, 'DAILY'::character varying, 'MONTHLY'::character varying, 'PERCENT'::character varying, 'PERCENT_MONTHLY'::character varying])::text[]))),
    CONSTRAINT late_fine_policy_grace_days_check CHECK ((grace_days >= 0))
);

ALTER TABLE ONLY public.late_fine_policy FORCE ROW LEVEL SECURITY;


--
-- Name: leave_balance; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.leave_balance (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    leave_type_id uuid NOT NULL,
    year integer NOT NULL,
    allocated numeric(5,1) NOT NULL,
    used numeric(5,1) DEFAULT 0 NOT NULL,
    CONSTRAINT leave_balance_used_check CHECK ((used >= (0)::numeric))
);

ALTER TABLE ONLY public.leave_balance FORCE ROW LEVEL SECURITY;


--
-- Name: leave_request; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.leave_request (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    leave_type_id uuid NOT NULL,
    from_date date NOT NULL,
    to_date date NOT NULL,
    days numeric(5,1) NOT NULL,
    half_day boolean DEFAULT false NOT NULL,
    reason character varying(500) NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    approver_employee_id uuid,
    decided_by uuid,
    decided_at timestamp with time zone,
    decision_note character varying(300),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT leave_request_check CHECK ((to_date >= from_date)),
    CONSTRAINT leave_request_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying, 'CANCELLED'::character varying])::text[])))
);

ALTER TABLE ONLY public.leave_request FORCE ROW LEVEL SECURITY;


--
-- Name: leave_type; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.leave_type (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    code character varying(20) NOT NULL,
    name character varying(80) NOT NULL,
    annual_quota numeric(5,1) NOT NULL,
    paid boolean DEFAULT true NOT NULL,
    carry_forward boolean DEFAULT false NOT NULL
);

ALTER TABLE ONLY public.leave_type FORCE ROW LEVEL SECURITY;


--
-- Name: library_book; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.library_book (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    isbn character varying(20),
    title character varying(300) NOT NULL,
    author character varying(200) NOT NULL,
    category character varying(80) NOT NULL,
    copies_total integer NOT NULL,
    copies_available integer NOT NULL,
    is_digital boolean DEFAULT false NOT NULL,
    CONSTRAINT library_book_check CHECK ((copies_available <= copies_total)),
    CONSTRAINT library_book_copies_available_check CHECK ((copies_available >= 0)),
    CONSTRAINT library_book_copies_total_check CHECK ((copies_total >= 0))
);

ALTER TABLE ONLY public.library_book FORCE ROW LEVEL SECURITY;


--
-- Name: library_issue; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.library_issue (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    book_id uuid NOT NULL,
    student_id uuid,
    employee_id uuid,
    issued_on date NOT NULL,
    due_on date NOT NULL,
    returned_on date,
    renewals integer DEFAULT 0 NOT NULL,
    fine_amount numeric(10,2) DEFAULT 0 NOT NULL,
    CONSTRAINT library_issue_check CHECK (((student_id IS NOT NULL) OR (employee_id IS NOT NULL)))
);

ALTER TABLE ONLY public.library_issue FORCE ROW LEVEL SECURITY;


--
-- Name: lifecycle_event; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.lifecycle_event (
    id bigint NOT NULL,
    institution_id uuid NOT NULL,
    student_id uuid NOT NULL,
    from_status character varying(20),
    to_status character varying(20) NOT NULL,
    reason character varying(300),
    certificate_no character varying(60),
    actor_user_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.lifecycle_event FORCE ROW LEVEL SECURITY;


--
-- Name: lifecycle_event_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.lifecycle_event_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: lifecycle_event_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.lifecycle_event_id_seq OWNED BY public.lifecycle_event.id;


--
-- Name: login_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.login_history (
    id bigint NOT NULL,
    institution_id uuid,
    user_id uuid,
    email character varying(200) NOT NULL,
    success boolean NOT NULL,
    reason character varying(60),
    ip_address character varying(64),
    user_agent character varying(300),
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.login_history FORCE ROW LEVEL SECURITY;


--
-- Name: login_history_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.login_history_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: login_history_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.login_history_id_seq OWNED BY public.login_history.id;


--
-- Name: maintenance_request; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.maintenance_request (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    title character varying(200) NOT NULL,
    location character varying(120) NOT NULL,
    priority character varying(10) DEFAULT 'MEDIUM'::character varying NOT NULL,
    status character varying(20) DEFAULT 'OPEN'::character varying NOT NULL,
    asset_id uuid,
    reported_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT maintenance_request_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'ASSIGNED'::character varying, 'RESOLVED'::character varying, 'CLOSED'::character varying])::text[])))
);

ALTER TABLE ONLY public.maintenance_request FORCE ROW LEVEL SECURITY;


--
-- Name: message_template; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.message_template (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    code character varying(60) NOT NULL,
    name character varying(150) NOT NULL,
    channel character varying(20) NOT NULL,
    subject character varying(250),
    body text NOT NULL,
    version integer DEFAULT 1 NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.message_template FORCE ROW LEVEL SECURITY;


--
-- Name: notice; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notice (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    title character varying(250) NOT NULL,
    body text NOT NULL,
    audience character varying(20) DEFAULT 'ALL'::character varying NOT NULL,
    published_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by uuid,
    CONSTRAINT notice_audience_check CHECK (((audience)::text = ANY ((ARRAY['ALL'::character varying, 'STUDENTS'::character varying, 'PARENTS'::character varying, 'STAFF'::character varying])::text[])))
);

ALTER TABLE ONLY public.notice FORCE ROW LEVEL SECURITY;


--
-- Name: notification; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notification (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    channel character varying(20) NOT NULL,
    recipient_user_id uuid,
    recipient_name character varying(200),
    recipient_address character varying(200),
    subject character varying(250),
    body text NOT NULL,
    category character varying(40) DEFAULT 'GENERAL'::character varying NOT NULL,
    status character varying(20) DEFAULT 'QUEUED'::character varying NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    next_attempt_at timestamp with time zone DEFAULT now() NOT NULL,
    last_error character varying(500),
    provider_message_id character varying(120),
    dedupe_key character varying(250) NOT NULL,
    workflow_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    sent_at timestamp with time zone,
    read_at timestamp with time zone,
    CONSTRAINT notification_status_check CHECK (((status)::text = ANY ((ARRAY['QUEUED'::character varying, 'SENDING'::character varying, 'DEFERRED'::character varying, 'SENT'::character varying, 'FAILED'::character varying, 'SUPPRESSED'::character varying])::text[])))
);

ALTER TABLE ONLY public.notification FORCE ROW LEVEL SECURITY;


--
-- Name: optional_fee_subscription; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.optional_fee_subscription (
    student_id uuid NOT NULL,
    fee_structure_id uuid NOT NULL,
    institution_id uuid NOT NULL
);

ALTER TABLE ONLY public.optional_fee_subscription FORCE ROW LEVEL SECURITY;


--
-- Name: other_income; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.other_income (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    income_head character varying(40) NOT NULL,
    description character varying(300) NOT NULL,
    amount numeric(14,2) NOT NULL,
    income_date date NOT NULL,
    created_by uuid,
    CONSTRAINT other_income_amount_check CHECK ((amount > (0)::numeric))
);

ALTER TABLE ONLY public.other_income FORCE ROW LEVEL SECURITY;


--
-- Name: password_reset_token; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.password_reset_token (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid,
    user_id uuid NOT NULL,
    token_hash character varying(128) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone
);

ALTER TABLE ONLY public.password_reset_token FORCE ROW LEVEL SECURITY;


--
-- Name: payment_order; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payment_order (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    student_id uuid NOT NULL,
    order_ref character varying(40) NOT NULL,
    provider character varying(20) NOT NULL,
    provider_order_id character varying(80) NOT NULL,
    amount numeric(12,2) NOT NULL,
    currency character(3) DEFAULT 'INR'::bpchar NOT NULL,
    method_hint character varying(30),
    status character varying(20) DEFAULT 'CREATED'::character varying NOT NULL,
    allocations jsonb NOT NULL,
    upi_payload text,
    expires_at timestamp with time zone NOT NULL,
    created_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    paid_at timestamp with time zone,
    failure_reason character varying(300),
    CONSTRAINT payment_order_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT payment_order_provider_check CHECK (((provider)::text = ANY ((ARRAY['RAZORPAY'::character varying, 'SANDBOX'::character varying])::text[]))),
    CONSTRAINT payment_order_status_check CHECK (((status)::text = ANY ((ARRAY['CREATED'::character varying, 'PENDING'::character varying, 'PAID'::character varying, 'FAILED'::character varying, 'EXPIRED'::character varying])::text[])))
);

ALTER TABLE ONLY public.payment_order FORCE ROW LEVEL SECURITY;


--
-- Name: payment_transaction; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payment_transaction (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    payment_order_id uuid NOT NULL,
    provider_payment_id character varying(80) NOT NULL,
    amount numeric(12,2) NOT NULL,
    method character varying(30),
    status character varying(20) NOT NULL,
    verified_via character varying(20) NOT NULL,
    raw_payload jsonb,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT payment_transaction_status_check CHECK (((status)::text = ANY ((ARRAY['CAPTURED'::character varying, 'FAILED'::character varying, 'REFUNDED'::character varying])::text[]))),
    CONSTRAINT payment_transaction_verified_via_check CHECK (((verified_via)::text = ANY ((ARRAY['WEBHOOK'::character varying, 'CHECKOUT_SIGNATURE'::character varying, 'RECONCILIATION'::character varying, 'COUNTER'::character varying])::text[])))
);

ALTER TABLE ONLY public.payment_transaction FORCE ROW LEVEL SECURITY;


--
-- Name: payment_webhook_event; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payment_webhook_event (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    provider character varying(20) NOT NULL,
    event_id character varying(120) NOT NULL,
    event_type character varying(60),
    signature_valid boolean NOT NULL,
    payload jsonb NOT NULL,
    processing_result character varying(300),
    received_at timestamp with time zone DEFAULT now() NOT NULL,
    processed_at timestamp with time zone
);


--
-- Name: payroll_run; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_run (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    period_year integer NOT NULL,
    period_month integer NOT NULL,
    status character varying(20) DEFAULT 'DRAFT'::character varying NOT NULL,
    working_days integer DEFAULT 0 NOT NULL,
    employee_count integer DEFAULT 0 NOT NULL,
    total_gross numeric(14,2) DEFAULT 0 NOT NULL,
    total_deductions numeric(14,2) DEFAULT 0 NOT NULL,
    total_net numeric(14,2) DEFAULT 0 NOT NULL,
    created_by uuid,
    calculated_at timestamp with time zone,
    submitted_by uuid,
    submitted_at timestamp with time zone,
    approved_by uuid,
    approved_at timestamp with time zone,
    locked_at timestamp with time zone,
    notes character varying(300),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT payroll_run_check CHECK (((approved_by IS NULL) OR (submitted_by IS NULL) OR (approved_by <> submitted_by))),
    CONSTRAINT payroll_run_period_month_check CHECK (((period_month >= 1) AND (period_month <= 12))),
    CONSTRAINT payroll_run_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'CALCULATED'::character varying, 'SUBMITTED'::character varying, 'APPROVED'::character varying, 'LOCKED'::character varying, 'CANCELLED'::character varying])::text[])))
);

ALTER TABLE ONLY public.payroll_run FORCE ROW LEVEL SECURITY;


--
-- Name: payroll_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payroll_settings (
    institution_id uuid NOT NULL,
    pf_rate_percent numeric(5,2) DEFAULT 12 NOT NULL,
    pf_wage_ceiling numeric(12,2) DEFAULT 15000 NOT NULL,
    esi_rate_percent numeric(5,2) DEFAULT 0.75 NOT NULL,
    esi_gross_ceiling numeric(12,2) DEFAULT 21000 NOT NULL,
    professional_tax_slabs jsonb DEFAULT '[{"upTo": 10000, "amount": 0}, {"upTo": 15000, "amount": 150}, {"upTo": null, "amount": 200}]'::jsonb NOT NULL,
    approval_levels integer DEFAULT 1 NOT NULL
);

ALTER TABLE ONLY public.payroll_settings FORCE ROW LEVEL SECURITY;


--
-- Name: payslip; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payslip (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    payroll_run_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    working_days integer NOT NULL,
    payable_days numeric(5,1) NOT NULL,
    lop_days numeric(5,1) NOT NULL,
    overtime_hours numeric(6,2) DEFAULT 0 NOT NULL,
    gross numeric(12,2) NOT NULL,
    total_deductions numeric(12,2) NOT NULL,
    net_pay numeric(12,2) NOT NULL,
    lines jsonb NOT NULL,
    bank_account_masked character varying(30)
);

ALTER TABLE ONLY public.payslip FORCE ROW LEVEL SECURITY;


--
-- Name: permission; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.permission (
    code character varying(60) NOT NULL,
    module character varying(40) NOT NULL,
    action character varying(40) NOT NULL,
    description character varying(250) NOT NULL,
    sensitive boolean DEFAULT false NOT NULL,
    financial boolean DEFAULT false NOT NULL
);


--
-- Name: permission_change_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.permission_change_log (
    id bigint NOT NULL,
    institution_id uuid,
    role_id uuid NOT NULL,
    permission_code character varying(60) NOT NULL,
    old_scope character varying(20),
    new_scope character varying(20),
    changed_by uuid,
    changed_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.permission_change_log FORCE ROW LEVEL SECURITY;


--
-- Name: permission_change_log_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.permission_change_log_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: permission_change_log_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.permission_change_log_id_seq OWNED BY public.permission_change_log.id;


--
-- Name: program; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.program (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    department_id uuid,
    code character varying(40) NOT NULL,
    name character varying(200) NOT NULL,
    level character varying(20) NOT NULL,
    duration_terms integer DEFAULT 1 NOT NULL,
    CONSTRAINT program_level_check CHECK (((level)::text = ANY ((ARRAY['SCHOOL'::character varying, 'UG'::character varying, 'PG'::character varying, 'DIPLOMA'::character varying, 'COACHING'::character varying, 'CERTIFICATE'::character varying])::text[])))
);

ALTER TABLE ONLY public.program FORCE ROW LEVEL SECURITY;


--
-- Name: receipt; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.receipt (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    receipt_no character varying(40) NOT NULL,
    payment_transaction_id uuid,
    student_id uuid NOT NULL,
    amount numeric(12,2) NOT NULL,
    payment_method character varying(30) NOT NULL,
    items jsonb NOT NULL,
    issued_at timestamp with time zone DEFAULT now() NOT NULL,
    issued_by uuid
);

ALTER TABLE ONLY public.receipt FORCE ROW LEVEL SECURITY;


--
-- Name: reimbursement_claim; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.reimbursement_claim (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    category character varying(60) NOT NULL,
    description character varying(300) NOT NULL,
    amount numeric(12,2) NOT NULL,
    claim_date date NOT NULL,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    approved_by uuid,
    payroll_run_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT reimbursement_claim_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT reimbursement_claim_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying, 'PAID'::character varying])::text[])))
);

ALTER TABLE ONLY public.reimbursement_claim FORCE ROW LEVEL SECURITY;


--
-- Name: role; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.role (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid,
    code character varying(60) NOT NULL,
    name character varying(120) NOT NULL,
    description character varying(300),
    portal character varying(30) DEFAULT 'ADMIN'::character varying NOT NULL,
    is_system boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.role FORCE ROW LEVEL SECURITY;


--
-- Name: role_permission; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.role_permission (
    role_id uuid NOT NULL,
    permission_code character varying(60) NOT NULL,
    institution_id uuid,
    scope character varying(20) DEFAULT 'ALL'::character varying NOT NULL,
    CONSTRAINT role_permission_scope_check CHECK (((scope)::text = ANY ((ARRAY['ALL'::character varying, 'CAMPUS'::character varying, 'DEPARTMENT'::character varying, 'ASSIGNED'::character varying, 'OWN'::character varying, 'CHILDREN'::character varying])::text[])))
);

ALTER TABLE ONLY public.role_permission FORCE ROW LEVEL SECURITY;


--
-- Name: route_stop; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.route_stop (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    route_id uuid NOT NULL,
    name character varying(150) NOT NULL,
    sequence integer NOT NULL,
    pickup_time time without time zone NOT NULL,
    drop_time time without time zone
);

ALTER TABLE ONLY public.route_stop FORCE ROW LEVEL SECURITY;


--
-- Name: salary_component; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.salary_component (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    code character varying(30) NOT NULL,
    name character varying(120) NOT NULL,
    kind character varying(12) NOT NULL,
    calc_type character varying(30) NOT NULL,
    default_value numeric(12,4) DEFAULT 0 NOT NULL,
    prorated boolean DEFAULT true NOT NULL,
    statutory boolean DEFAULT false NOT NULL,
    sequence integer DEFAULT 100 NOT NULL,
    CONSTRAINT salary_component_calc_type_check CHECK (((calc_type)::text = ANY ((ARRAY['FIXED'::character varying, 'PERCENT_OF_BASIC'::character varying, 'PERCENT_OF_GROSS'::character varying, 'PF'::character varying, 'ESI'::character varying, 'PROFESSIONAL_TAX'::character varying])::text[]))),
    CONSTRAINT salary_component_kind_check CHECK (((kind)::text = ANY ((ARRAY['EARNING'::character varying, 'DEDUCTION'::character varying])::text[])))
);

ALTER TABLE ONLY public.salary_component FORCE ROW LEVEL SECURITY;


--
-- Name: salary_structure; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.salary_structure (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    effective_from date NOT NULL,
    monthly_basic numeric(12,2) NOT NULL,
    overtime_hourly_rate numeric(10,2) DEFAULT 0 NOT NULL,
    CONSTRAINT salary_structure_monthly_basic_check CHECK ((monthly_basic >= (0)::numeric))
);

ALTER TABLE ONLY public.salary_structure FORCE ROW LEVEL SECURITY;


--
-- Name: salary_structure_line; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.salary_structure_line (
    salary_structure_id uuid NOT NULL,
    salary_component_id uuid NOT NULL,
    institution_id uuid NOT NULL,
    value numeric(12,4) NOT NULL
);

ALTER TABLE ONLY public.salary_structure_line FORCE ROW LEVEL SECURITY;


--
-- Name: section; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.section (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    campus_id uuid NOT NULL,
    class_group_id uuid NOT NULL,
    academic_year_id uuid NOT NULL,
    name character varying(40) NOT NULL,
    capacity integer DEFAULT 40 NOT NULL,
    room character varying(40),
    class_teacher_employee_id uuid
);

ALTER TABLE ONLY public.section FORCE ROW LEVEL SECURITY;


--
-- Name: shift; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.shift (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    name character varying(80) NOT NULL,
    start_time time without time zone NOT NULL,
    end_time time without time zone NOT NULL,
    grace_minutes integer DEFAULT 10 NOT NULL,
    break_minutes integer DEFAULT 30 NOT NULL,
    half_day_minutes integer DEFAULT 240 NOT NULL,
    weekly_offs character varying(30) DEFAULT 'SUN'::character varying NOT NULL
);

ALTER TABLE ONLY public.shift FORCE ROW LEVEL SECURITY;


--
-- Name: staff_attendance; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.staff_attendance (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    work_date date NOT NULL,
    check_in_at timestamp with time zone,
    check_out_at timestamp with time zone,
    method character varying(20) NOT NULL,
    check_in_lat numeric(9,6),
    check_in_lng numeric(9,6),
    distance_m integer,
    status character varying(20) NOT NULL,
    late_minutes integer DEFAULT 0 NOT NULL,
    early_exit_minutes integer DEFAULT 0 NOT NULL,
    overtime_minutes integer DEFAULT 0 NOT NULL,
    break_minutes integer DEFAULT 0 NOT NULL,
    approval_status character varying(20) DEFAULT 'AUTO'::character varying NOT NULL,
    approved_by uuid,
    remarks character varying(300),
    CONSTRAINT staff_attendance_approval_status_check CHECK (((approval_status)::text = ANY ((ARRAY['AUTO'::character varying, 'PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying])::text[]))),
    CONSTRAINT staff_attendance_method_check CHECK (((method)::text = ANY ((ARRAY['GEOFENCE'::character varying, 'QR'::character varying, 'MANUAL'::character varying, 'FACE'::character varying, 'BIOMETRIC'::character varying, 'SYSTEM'::character varying])::text[]))),
    CONSTRAINT staff_attendance_status_check CHECK (((status)::text = ANY ((ARRAY['PRESENT'::character varying, 'LATE'::character varying, 'HALF_DAY'::character varying, 'ABSENT'::character varying, 'ON_LEAVE'::character varying, 'WEEKLY_OFF'::character varying, 'HOLIDAY'::character varying])::text[])))
);

ALTER TABLE ONLY public.staff_attendance FORCE ROW LEVEL SECURITY;


--
-- Name: student; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.student (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    campus_id uuid NOT NULL,
    admission_no character varying(40) NOT NULL,
    student_code character varying(40) NOT NULL,
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    date_of_birth date NOT NULL,
    gender character varying(12) NOT NULL,
    email character varying(200),
    phone character varying(30),
    address text,
    city character varying(100),
    blood_group character varying(5),
    house character varying(40),
    photo_key character varying(300),
    medical_info_enc text,
    previous_school character varying(200),
    lifecycle_status character varying(20) DEFAULT 'ENROLLED'::character varying NOT NULL,
    admission_date date DEFAULT CURRENT_DATE NOT NULL,
    is_hosteller boolean DEFAULT false NOT NULL,
    uses_transport boolean DEFAULT false NOT NULL,
    user_id uuid,
    is_sample boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT student_gender_check CHECK (((gender)::text = ANY ((ARRAY['FEMALE'::character varying, 'MALE'::character varying, 'OTHER'::character varying, 'UNDISCLOSED'::character varying])::text[]))),
    CONSTRAINT student_lifecycle_status_check CHECK (((lifecycle_status)::text = ANY ((ARRAY['APPLICANT'::character varying, 'ADMITTED'::character varying, 'ENROLLED'::character varying, 'GRADUATED'::character varying, 'WITHDRAWN'::character varying, 'TRANSFERRED'::character varying, 'ALUMNI'::character varying])::text[])))
);

ALTER TABLE ONLY public.student FORCE ROW LEVEL SECURITY;


--
-- Name: student_fee; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.student_fee (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    student_id uuid NOT NULL,
    fee_structure_id uuid NOT NULL,
    fee_installment_id uuid NOT NULL,
    academic_year_id uuid NOT NULL,
    description character varying(250) NOT NULL,
    due_date date NOT NULL,
    amount numeric(12,2) NOT NULL,
    concession_amount numeric(12,2) DEFAULT 0 NOT NULL,
    fine_amount numeric(12,2) DEFAULT 0 NOT NULL,
    fine_waived numeric(12,2) DEFAULT 0 NOT NULL,
    paid_amount numeric(12,2) DEFAULT 0 NOT NULL,
    status character varying(20) DEFAULT 'DUE'::character varying NOT NULL,
    fine_calculated_on date,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT student_fee_paid_amount_check CHECK ((paid_amount >= (0)::numeric)),
    CONSTRAINT student_fee_status_check CHECK (((status)::text = ANY ((ARRAY['DUE'::character varying, 'PARTIAL'::character varying, 'PAID'::character varying, 'WAIVED'::character varying, 'CANCELLED'::character varying])::text[])))
);

ALTER TABLE ONLY public.student_fee FORCE ROW LEVEL SECURITY;


--
-- Name: student_guardian; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.student_guardian (
    student_id uuid NOT NULL,
    guardian_id uuid NOT NULL,
    institution_id uuid NOT NULL,
    is_primary boolean DEFAULT false NOT NULL,
    is_emergency_contact boolean DEFAULT true NOT NULL,
    can_pickup boolean DEFAULT true NOT NULL
);

ALTER TABLE ONLY public.student_guardian FORCE ROW LEVEL SECURITY;


--
-- Name: student_photo_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.student_photo_history (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    student_id uuid NOT NULL,
    object_key character varying(300) NOT NULL,
    uploaded_by uuid,
    replaced_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.student_photo_history FORCE ROW LEVEL SECURITY;


--
-- Name: study_material; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.study_material (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    section_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    title character varying(250) NOT NULL,
    description text,
    material_type character varying(20) NOT NULL,
    document_id uuid,
    external_url character varying(500),
    target_student_ids uuid[],
    uploaded_by uuid,
    published_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT study_material_material_type_check CHECK (((material_type)::text = ANY ((ARRAY['PDF'::character varying, 'DOCX'::character varying, 'PPT'::character varying, 'IMAGE'::character varying, 'VIDEO'::character varying, 'WORKSHEET'::character varying, 'LINK'::character varying, 'OTHER'::character varying])::text[])))
);

ALTER TABLE ONLY public.study_material FORCE ROW LEVEL SECURITY;


--
-- Name: subject; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.subject (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    code character varying(40) NOT NULL,
    name character varying(150) NOT NULL,
    subject_type character varying(20) DEFAULT 'THEORY'::character varying NOT NULL,
    CONSTRAINT subject_subject_type_check CHECK (((subject_type)::text = ANY ((ARRAY['THEORY'::character varying, 'PRACTICAL'::character varying, 'PROJECT'::character varying, 'ACTIVITY'::character varying])::text[])))
);

ALTER TABLE ONLY public.subject FORCE ROW LEVEL SECURITY;


--
-- Name: subscription_plan; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.subscription_plan (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    code character varying(40) NOT NULL,
    name character varying(120) NOT NULL,
    max_students integer NOT NULL,
    max_employees integer NOT NULL,
    max_campuses integer DEFAULT 1 NOT NULL,
    monthly_price numeric(12,2) DEFAULT 0 NOT NULL,
    features jsonb DEFAULT '[]'::jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: support_case; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.support_case (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    student_id uuid,
    raised_by_user_id uuid,
    category character varying(20) NOT NULL,
    subject character varying(200) NOT NULL,
    details_enc text NOT NULL,
    restricted boolean DEFAULT false NOT NULL,
    status character varying(20) DEFAULT 'OPEN'::character varying NOT NULL,
    assigned_to uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT support_case_category_check CHECK (((category)::text = ANY ((ARRAY['COUNSELLING'::character varying, 'ACADEMIC'::character varying, 'GRIEVANCE'::character varying, 'ANTI_RAGGING'::character varying, 'COMPLAINT'::character varying, 'SERVICE_REQUEST'::character varying, 'LEAVE'::character varying])::text[]))),
    CONSTRAINT support_case_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'IN_PROGRESS'::character varying, 'RESOLVED'::character varying, 'CLOSED'::character varying])::text[])))
);

ALTER TABLE ONLY public.support_case FORCE ROW LEVEL SECURITY;


--
-- Name: syllabus_topic; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.syllabus_topic (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    section_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    unit_no integer NOT NULL,
    chapter character varying(200) NOT NULL,
    topic character varying(250) NOT NULL,
    session_type character varying(20) DEFAULT 'LECTURE'::character varying NOT NULL,
    planned_date date,
    completed_date date,
    status character varying(20) DEFAULT 'PENDING'::character varying NOT NULL,
    objectives text,
    updated_by uuid,
    CONSTRAINT syllabus_topic_session_type_check CHECK (((session_type)::text = ANY ((ARRAY['LECTURE'::character varying, 'PRACTICAL'::character varying, 'REVISION'::character varying, 'ACTIVITY'::character varying])::text[]))),
    CONSTRAINT syllabus_topic_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'IN_PROGRESS'::character varying, 'COMPLETED'::character varying])::text[])))
);

ALTER TABLE ONLY public.syllabus_topic FORCE ROW LEVEL SECURITY;


--
-- Name: teaching_assignment; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.teaching_assignment (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    section_id uuid NOT NULL,
    subject_id uuid NOT NULL
);

ALTER TABLE ONLY public.teaching_assignment FORCE ROW LEVEL SECURITY;


--
-- Name: timetable_slot; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.timetable_slot (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    section_id uuid NOT NULL,
    subject_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    day_of_week smallint NOT NULL,
    period_no smallint NOT NULL,
    start_time time without time zone NOT NULL,
    end_time time without time zone NOT NULL,
    room character varying(40),
    CONSTRAINT timetable_slot_day_of_week_check CHECK (((day_of_week >= 1) AND (day_of_week <= 7)))
);

ALTER TABLE ONLY public.timetable_slot FORCE ROW LEVEL SECURITY;


--
-- Name: transport_allocation; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.transport_allocation (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    student_id uuid NOT NULL,
    route_id uuid NOT NULL,
    stop_id uuid NOT NULL,
    from_date date NOT NULL,
    status character varying(20) DEFAULT 'ACTIVE'::character varying NOT NULL
);

ALTER TABLE ONLY public.transport_allocation FORCE ROW LEVEL SECURITY;


--
-- Name: transport_route; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.transport_route (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    code character varying(20) NOT NULL,
    name character varying(200) NOT NULL,
    vehicle_id uuid,
    driver_employee_id uuid,
    conductor_employee_id uuid
);

ALTER TABLE ONLY public.transport_route FORCE ROW LEVEL SECURITY;


--
-- Name: user_dashboard_layout; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_dashboard_layout (
    user_id uuid NOT NULL,
    institution_id uuid,
    widgets jsonb NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.user_dashboard_layout FORCE ROW LEVEL SECURITY;


--
-- Name: user_role; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_role (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    role_id uuid NOT NULL,
    institution_id uuid,
    campus_id uuid,
    valid_from timestamp with time zone DEFAULT now() NOT NULL,
    valid_until timestamp with time zone,
    granted_by uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.user_role FORCE ROW LEVEL SECURITY;


--
-- Name: user_session; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.user_session (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid,
    user_id uuid NOT NULL,
    refresh_token_hash character varying(128) NOT NULL,
    ip_address character varying(64),
    user_agent character varying(300),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    last_used_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    revoked_at timestamp with time zone
);

ALTER TABLE ONLY public.user_session FORCE ROW LEVEL SECURITY;


--
-- Name: vehicle; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vehicle (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    registration_no character varying(20) NOT NULL,
    vehicle_type character varying(20) DEFAULT 'BUS'::character varying NOT NULL,
    capacity integer NOT NULL,
    insurance_valid_until date,
    fitness_valid_until date,
    permit_valid_until date,
    tracking_device_id character varying(80)
);

ALTER TABLE ONLY public.vehicle FORCE ROW LEVEL SECURITY;


--
-- Name: vehicle_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vehicle_log (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    vehicle_id uuid NOT NULL,
    log_type character varying(20) NOT NULL,
    log_date date NOT NULL,
    amount numeric(12,2) DEFAULT 0 NOT NULL,
    odometer_km integer,
    notes character varying(300),
    CONSTRAINT vehicle_log_log_type_check CHECK (((log_type)::text = ANY ((ARRAY['FUEL'::character varying, 'MAINTENANCE'::character varying, 'INSPECTION'::character varying])::text[])))
);

ALTER TABLE ONLY public.vehicle_log FORCE ROW LEVEL SECURITY;


--
-- Name: vendor; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.vendor (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    institution_id uuid NOT NULL,
    name character varying(200) NOT NULL,
    gstin character varying(20),
    phone character varying(30),
    email character varying(200),
    service_type character varying(80)
);

ALTER TABLE ONLY public.vendor FORCE ROW LEVEL SECURITY;


--
-- Name: attendance_correction id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_correction ALTER COLUMN id SET DEFAULT nextval('public.attendance_correction_id_seq'::regclass);


--
-- Name: audit_log id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log ALTER COLUMN id SET DEFAULT nextval('public.audit_log_id_seq'::regclass);


--
-- Name: automation_execution id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_execution ALTER COLUMN id SET DEFAULT nextval('public.automation_execution_id_seq'::regclass);


--
-- Name: automation_workflow_version id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow_version ALTER COLUMN id SET DEFAULT nextval('public.automation_workflow_version_id_seq'::regclass);


--
-- Name: fee_ledger_entry id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_ledger_entry ALTER COLUMN id SET DEFAULT nextval('public.fee_ledger_entry_id_seq'::regclass);


--
-- Name: integration_log id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_log ALTER COLUMN id SET DEFAULT nextval('public.integration_log_id_seq'::regclass);


--
-- Name: lifecycle_event id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lifecycle_event ALTER COLUMN id SET DEFAULT nextval('public.lifecycle_event_id_seq'::regclass);


--
-- Name: login_history id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.login_history ALTER COLUMN id SET DEFAULT nextval('public.login_history_id_seq'::regclass);


--
-- Name: permission_change_log id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permission_change_log ALTER COLUMN id SET DEFAULT nextval('public.permission_change_log_id_seq'::regclass);


--
-- Name: academic_year academic_year_institution_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_year
    ADD CONSTRAINT academic_year_institution_id_name_key UNIQUE (institution_id, name);


--
-- Name: academic_year academic_year_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_year
    ADD CONSTRAINT academic_year_pkey PRIMARY KEY (id);


--
-- Name: activity_participation activity_participation_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity_participation
    ADD CONSTRAINT activity_participation_pkey PRIMARY KEY (activity_id, student_id);


--
-- Name: activity activity_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity
    ADD CONSTRAINT activity_pkey PRIMARY KEY (id);


--
-- Name: admission_enquiry admission_enquiry_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.admission_enquiry
    ADD CONSTRAINT admission_enquiry_pkey PRIMARY KEY (id);


--
-- Name: app_user app_user_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT app_user_pkey PRIMARY KEY (id);


--
-- Name: asset asset_institution_id_tag_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asset
    ADD CONSTRAINT asset_institution_id_tag_key UNIQUE (institution_id, tag);


--
-- Name: asset asset_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asset
    ADD CONSTRAINT asset_pkey PRIMARY KEY (id);


--
-- Name: assignment assignment_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment
    ADD CONSTRAINT assignment_pkey PRIMARY KEY (id);


--
-- Name: assignment_submission assignment_submission_assignment_id_student_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submission
    ADD CONSTRAINT assignment_submission_assignment_id_student_id_key UNIQUE (assignment_id, student_id);


--
-- Name: assignment_submission assignment_submission_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submission
    ADD CONSTRAINT assignment_submission_pkey PRIMARY KEY (id);


--
-- Name: attendance_correction attendance_correction_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_correction
    ADD CONSTRAINT attendance_correction_pkey PRIMARY KEY (id);


--
-- Name: attendance_correction_request attendance_correction_request_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_correction_request
    ADD CONSTRAINT attendance_correction_request_pkey PRIMARY KEY (id);


--
-- Name: attendance_qr_token attendance_qr_token_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_qr_token
    ADD CONSTRAINT attendance_qr_token_pkey PRIMARY KEY (id);


--
-- Name: attendance_qr_token attendance_qr_token_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_qr_token
    ADD CONSTRAINT attendance_qr_token_token_hash_key UNIQUE (token_hash);


--
-- Name: attendance_record attendance_record_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_record
    ADD CONSTRAINT attendance_record_pkey PRIMARY KEY (id);


--
-- Name: attendance_record attendance_record_session_id_student_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_record
    ADD CONSTRAINT attendance_record_session_id_student_id_key UNIQUE (session_id, student_id);


--
-- Name: attendance_session attendance_session_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_session
    ADD CONSTRAINT attendance_session_pkey PRIMARY KEY (id);


--
-- Name: attendance_session attendance_session_section_id_session_date_period_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_session
    ADD CONSTRAINT attendance_session_section_id_session_date_period_no_key UNIQUE (section_id, session_date, period_no);


--
-- Name: audit_log audit_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log
    ADD CONSTRAINT audit_log_pkey PRIMARY KEY (id);


--
-- Name: automation_execution automation_execution_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_execution
    ADD CONSTRAINT automation_execution_pkey PRIMARY KEY (id);


--
-- Name: automation_execution automation_execution_workflow_id_event_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_execution
    ADD CONSTRAINT automation_execution_workflow_id_event_key_key UNIQUE (workflow_id, event_key);


--
-- Name: automation_workflow automation_workflow_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow
    ADD CONSTRAINT automation_workflow_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: automation_workflow automation_workflow_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow
    ADD CONSTRAINT automation_workflow_pkey PRIMARY KEY (id);


--
-- Name: automation_workflow_version automation_workflow_version_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow_version
    ADD CONSTRAINT automation_workflow_version_pkey PRIMARY KEY (id);


--
-- Name: automation_workflow_version automation_workflow_version_workflow_id_version_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow_version
    ADD CONSTRAINT automation_workflow_version_workflow_id_version_key UNIQUE (workflow_id, version);


--
-- Name: biometric_consent biometric_consent_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biometric_consent
    ADD CONSTRAINT biometric_consent_pkey PRIMARY KEY (id);


--
-- Name: biometric_template biometric_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biometric_template
    ADD CONSTRAINT biometric_template_pkey PRIMARY KEY (id);


--
-- Name: budget budget_academic_year_id_expense_category_id_department_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.budget
    ADD CONSTRAINT budget_academic_year_id_expense_category_id_department_id_key UNIQUE (academic_year_id, expense_category_id, department_id);


--
-- Name: budget budget_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.budget
    ADD CONSTRAINT budget_pkey PRIMARY KEY (id);


--
-- Name: calendar_event calendar_event_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_event
    ADD CONSTRAINT calendar_event_pkey PRIMARY KEY (id);


--
-- Name: campus campus_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.campus
    ADD CONSTRAINT campus_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: campus campus_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.campus
    ADD CONSTRAINT campus_pkey PRIMARY KEY (id);


--
-- Name: channel_config channel_config_institution_id_channel_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.channel_config
    ADD CONSTRAINT channel_config_institution_id_channel_key UNIQUE (institution_id, channel);


--
-- Name: channel_config channel_config_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.channel_config
    ADD CONSTRAINT channel_config_pkey PRIMARY KEY (id);


--
-- Name: class_group class_group_institution_id_program_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_group
    ADD CONSTRAINT class_group_institution_id_program_id_name_key UNIQUE (institution_id, program_id, name);


--
-- Name: class_group class_group_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_group
    ADD CONSTRAINT class_group_pkey PRIMARY KEY (id);


--
-- Name: communication_preference communication_preference_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.communication_preference
    ADD CONSTRAINT communication_preference_pkey PRIMARY KEY (id);


--
-- Name: communication_preference communication_preference_user_id_channel_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.communication_preference
    ADD CONSTRAINT communication_preference_user_id_channel_key UNIQUE (user_id, channel);


--
-- Name: concession concession_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concession
    ADD CONSTRAINT concession_pkey PRIMARY KEY (id);


--
-- Name: department department_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department
    ADD CONSTRAINT department_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: department department_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department
    ADD CONSTRAINT department_pkey PRIMARY KEY (id);


--
-- Name: designation designation_institution_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.designation
    ADD CONSTRAINT designation_institution_id_name_key UNIQUE (institution_id, name);


--
-- Name: designation designation_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.designation
    ADD CONSTRAINT designation_pkey PRIMARY KEY (id);


--
-- Name: document_object document_object_object_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.document_object
    ADD CONSTRAINT document_object_object_key_key UNIQUE (object_key);


--
-- Name: document_object document_object_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.document_object
    ADD CONSTRAINT document_object_pkey PRIMARY KEY (id);


--
-- Name: employee employee_institution_id_employee_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee
    ADD CONSTRAINT employee_institution_id_employee_code_key UNIQUE (institution_id, employee_code);


--
-- Name: employee employee_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee
    ADD CONSTRAINT employee_pkey PRIMARY KEY (id);


--
-- Name: employee_shift employee_shift_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_shift
    ADD CONSTRAINT employee_shift_pkey PRIMARY KEY (id);


--
-- Name: enrolment enrolment_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrolment
    ADD CONSTRAINT enrolment_pkey PRIMARY KEY (id);


--
-- Name: enrolment enrolment_student_id_academic_year_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrolment
    ADD CONSTRAINT enrolment_student_id_academic_year_id_key UNIQUE (student_id, academic_year_id);


--
-- Name: exam_mark exam_mark_exam_paper_id_student_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_mark
    ADD CONSTRAINT exam_mark_exam_paper_id_student_id_key UNIQUE (exam_paper_id, student_id);


--
-- Name: exam_mark exam_mark_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_mark
    ADD CONSTRAINT exam_mark_pkey PRIMARY KEY (id);


--
-- Name: exam_paper exam_paper_exam_id_subject_id_component_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_paper
    ADD CONSTRAINT exam_paper_exam_id_subject_id_component_key UNIQUE (exam_id, subject_id, component);


--
-- Name: exam_paper exam_paper_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_paper
    ADD CONSTRAINT exam_paper_pkey PRIMARY KEY (id);


--
-- Name: exam exam_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam
    ADD CONSTRAINT exam_pkey PRIMARY KEY (id);


--
-- Name: exam_result exam_result_exam_id_student_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_result
    ADD CONSTRAINT exam_result_exam_id_student_id_key UNIQUE (exam_id, student_id);


--
-- Name: exam_result exam_result_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_result
    ADD CONSTRAINT exam_result_pkey PRIMARY KEY (id);


--
-- Name: expense_category expense_category_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_category
    ADD CONSTRAINT expense_category_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: expense_category expense_category_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_category
    ADD CONSTRAINT expense_category_pkey PRIMARY KEY (id);


--
-- Name: expense_voucher expense_voucher_institution_id_voucher_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_voucher
    ADD CONSTRAINT expense_voucher_institution_id_voucher_no_key UNIQUE (institution_id, voucher_no);


--
-- Name: expense_voucher expense_voucher_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_voucher
    ADD CONSTRAINT expense_voucher_pkey PRIMARY KEY (id);


--
-- Name: fee_category fee_category_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_category
    ADD CONSTRAINT fee_category_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: fee_category fee_category_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_category
    ADD CONSTRAINT fee_category_pkey PRIMARY KEY (id);


--
-- Name: fee_installment fee_installment_fee_structure_id_label_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_installment
    ADD CONSTRAINT fee_installment_fee_structure_id_label_key UNIQUE (fee_structure_id, label);


--
-- Name: fee_installment fee_installment_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_installment
    ADD CONSTRAINT fee_installment_pkey PRIMARY KEY (id);


--
-- Name: fee_ledger_entry fee_ledger_entry_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_ledger_entry
    ADD CONSTRAINT fee_ledger_entry_pkey PRIMARY KEY (id);


--
-- Name: fee_structure fee_structure_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structure
    ADD CONSTRAINT fee_structure_pkey PRIMARY KEY (id);


--
-- Name: flyway_schema_history flyway_schema_history_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.flyway_schema_history
    ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);


--
-- Name: geofence geofence_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.geofence
    ADD CONSTRAINT geofence_pkey PRIMARY KEY (id);


--
-- Name: grade_band grade_band_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grade_band
    ADD CONSTRAINT grade_band_pkey PRIMARY KEY (id);


--
-- Name: grading_scheme grading_scheme_institution_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grading_scheme
    ADD CONSTRAINT grading_scheme_institution_id_name_key UNIQUE (institution_id, name);


--
-- Name: grading_scheme grading_scheme_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grading_scheme
    ADD CONSTRAINT grading_scheme_pkey PRIMARY KEY (id);


--
-- Name: guardian guardian_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.guardian
    ADD CONSTRAINT guardian_pkey PRIMARY KEY (id);


--
-- Name: holiday holiday_institution_id_holiday_date_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.holiday
    ADD CONSTRAINT holiday_institution_id_holiday_date_key UNIQUE (institution_id, holiday_date);


--
-- Name: holiday holiday_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.holiday
    ADD CONSTRAINT holiday_pkey PRIMARY KEY (id);


--
-- Name: hostel_allocation hostel_allocation_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel_allocation
    ADD CONSTRAINT hostel_allocation_pkey PRIMARY KEY (id);


--
-- Name: hostel hostel_institution_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel
    ADD CONSTRAINT hostel_institution_id_name_key UNIQUE (institution_id, name);


--
-- Name: hostel hostel_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel
    ADD CONSTRAINT hostel_pkey PRIMARY KEY (id);


--
-- Name: hostel_room hostel_room_hostel_id_room_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel_room
    ADD CONSTRAINT hostel_room_hostel_id_room_no_key UNIQUE (hostel_id, room_no);


--
-- Name: hostel_room hostel_room_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel_room
    ADD CONSTRAINT hostel_room_pkey PRIMARY KEY (id);


--
-- Name: institution institution_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.institution
    ADD CONSTRAINT institution_code_key UNIQUE (code);


--
-- Name: institution_counter institution_counter_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.institution_counter
    ADD CONSTRAINT institution_counter_pkey PRIMARY KEY (institution_id, counter_key);


--
-- Name: institution institution_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.institution
    ADD CONSTRAINT institution_pkey PRIMARY KEY (id);


--
-- Name: integration_connection integration_connection_institution_id_provider_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_connection
    ADD CONSTRAINT integration_connection_institution_id_provider_key UNIQUE (institution_id, provider);


--
-- Name: integration_connection integration_connection_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_connection
    ADD CONSTRAINT integration_connection_pkey PRIMARY KEY (id);


--
-- Name: integration_log integration_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_log
    ADD CONSTRAINT integration_log_pkey PRIMARY KEY (id);


--
-- Name: integration_mapping integration_mapping_institution_id_provider_entity_type_ext_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_mapping
    ADD CONSTRAINT integration_mapping_institution_id_provider_entity_type_ext_key UNIQUE (institution_id, provider, entity_type, external_id);


--
-- Name: integration_mapping integration_mapping_institution_id_provider_entity_type_loc_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_mapping
    ADD CONSTRAINT integration_mapping_institution_id_provider_entity_type_loc_key UNIQUE (institution_id, provider, entity_type, local_id);


--
-- Name: integration_mapping integration_mapping_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_mapping
    ADD CONSTRAINT integration_mapping_pkey PRIMARY KEY (id);


--
-- Name: job_applicant job_applicant_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.job_applicant
    ADD CONSTRAINT job_applicant_pkey PRIMARY KEY (id);


--
-- Name: job_opening job_opening_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.job_opening
    ADD CONSTRAINT job_opening_pkey PRIMARY KEY (id);


--
-- Name: late_fine_policy late_fine_policy_institution_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_fine_policy
    ADD CONSTRAINT late_fine_policy_institution_id_name_key UNIQUE (institution_id, name);


--
-- Name: late_fine_policy late_fine_policy_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_fine_policy
    ADD CONSTRAINT late_fine_policy_pkey PRIMARY KEY (id);


--
-- Name: leave_balance leave_balance_employee_id_leave_type_id_year_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_balance
    ADD CONSTRAINT leave_balance_employee_id_leave_type_id_year_key UNIQUE (employee_id, leave_type_id, year);


--
-- Name: leave_balance leave_balance_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_balance
    ADD CONSTRAINT leave_balance_pkey PRIMARY KEY (id);


--
-- Name: leave_request leave_request_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_request
    ADD CONSTRAINT leave_request_pkey PRIMARY KEY (id);


--
-- Name: leave_type leave_type_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_type
    ADD CONSTRAINT leave_type_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: leave_type leave_type_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_type
    ADD CONSTRAINT leave_type_pkey PRIMARY KEY (id);


--
-- Name: library_book library_book_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_book
    ADD CONSTRAINT library_book_pkey PRIMARY KEY (id);


--
-- Name: library_issue library_issue_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_issue
    ADD CONSTRAINT library_issue_pkey PRIMARY KEY (id);


--
-- Name: lifecycle_event lifecycle_event_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lifecycle_event
    ADD CONSTRAINT lifecycle_event_pkey PRIMARY KEY (id);


--
-- Name: login_history login_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.login_history
    ADD CONSTRAINT login_history_pkey PRIMARY KEY (id);


--
-- Name: maintenance_request maintenance_request_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request
    ADD CONSTRAINT maintenance_request_pkey PRIMARY KEY (id);


--
-- Name: message_template message_template_institution_id_code_channel_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.message_template
    ADD CONSTRAINT message_template_institution_id_code_channel_key UNIQUE (institution_id, code, channel);


--
-- Name: message_template message_template_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.message_template
    ADD CONSTRAINT message_template_pkey PRIMARY KEY (id);


--
-- Name: notice notice_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notice
    ADD CONSTRAINT notice_pkey PRIMARY KEY (id);


--
-- Name: notification notification_institution_id_dedupe_key_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification
    ADD CONSTRAINT notification_institution_id_dedupe_key_key UNIQUE (institution_id, dedupe_key);


--
-- Name: notification notification_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification
    ADD CONSTRAINT notification_pkey PRIMARY KEY (id);


--
-- Name: optional_fee_subscription optional_fee_subscription_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optional_fee_subscription
    ADD CONSTRAINT optional_fee_subscription_pkey PRIMARY KEY (student_id, fee_structure_id);


--
-- Name: other_income other_income_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.other_income
    ADD CONSTRAINT other_income_pkey PRIMARY KEY (id);


--
-- Name: password_reset_token password_reset_token_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_token
    ADD CONSTRAINT password_reset_token_pkey PRIMARY KEY (id);


--
-- Name: password_reset_token password_reset_token_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_token
    ADD CONSTRAINT password_reset_token_token_hash_key UNIQUE (token_hash);


--
-- Name: payment_order payment_order_order_ref_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_order
    ADD CONSTRAINT payment_order_order_ref_key UNIQUE (order_ref);


--
-- Name: payment_order payment_order_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_order
    ADD CONSTRAINT payment_order_pkey PRIMARY KEY (id);


--
-- Name: payment_order payment_order_provider_order_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_order
    ADD CONSTRAINT payment_order_provider_order_id_key UNIQUE (provider_order_id);


--
-- Name: payment_transaction payment_transaction_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_transaction
    ADD CONSTRAINT payment_transaction_pkey PRIMARY KEY (id);


--
-- Name: payment_transaction payment_transaction_provider_payment_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_transaction
    ADD CONSTRAINT payment_transaction_provider_payment_id_key UNIQUE (provider_payment_id);


--
-- Name: payment_webhook_event payment_webhook_event_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_webhook_event
    ADD CONSTRAINT payment_webhook_event_pkey PRIMARY KEY (id);


--
-- Name: payment_webhook_event payment_webhook_event_provider_event_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_webhook_event
    ADD CONSTRAINT payment_webhook_event_provider_event_id_key UNIQUE (provider, event_id);


--
-- Name: payroll_run payroll_run_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run
    ADD CONSTRAINT payroll_run_pkey PRIMARY KEY (id);


--
-- Name: payroll_settings payroll_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_settings
    ADD CONSTRAINT payroll_settings_pkey PRIMARY KEY (institution_id);


--
-- Name: payslip payslip_payroll_run_id_employee_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslip
    ADD CONSTRAINT payslip_payroll_run_id_employee_id_key UNIQUE (payroll_run_id, employee_id);


--
-- Name: payslip payslip_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslip
    ADD CONSTRAINT payslip_pkey PRIMARY KEY (id);


--
-- Name: permission_change_log permission_change_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permission_change_log
    ADD CONSTRAINT permission_change_log_pkey PRIMARY KEY (id);


--
-- Name: permission permission_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permission
    ADD CONSTRAINT permission_pkey PRIMARY KEY (code);


--
-- Name: program program_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.program
    ADD CONSTRAINT program_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: program program_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.program
    ADD CONSTRAINT program_pkey PRIMARY KEY (id);


--
-- Name: receipt receipt_institution_id_receipt_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.receipt
    ADD CONSTRAINT receipt_institution_id_receipt_no_key UNIQUE (institution_id, receipt_no);


--
-- Name: receipt receipt_payment_transaction_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.receipt
    ADD CONSTRAINT receipt_payment_transaction_id_key UNIQUE (payment_transaction_id);


--
-- Name: receipt receipt_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.receipt
    ADD CONSTRAINT receipt_pkey PRIMARY KEY (id);


--
-- Name: reimbursement_claim reimbursement_claim_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reimbursement_claim
    ADD CONSTRAINT reimbursement_claim_pkey PRIMARY KEY (id);


--
-- Name: role_permission role_permission_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permission
    ADD CONSTRAINT role_permission_pkey PRIMARY KEY (role_id, permission_code);


--
-- Name: role role_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role
    ADD CONSTRAINT role_pkey PRIMARY KEY (id);


--
-- Name: route_stop route_stop_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.route_stop
    ADD CONSTRAINT route_stop_pkey PRIMARY KEY (id);


--
-- Name: route_stop route_stop_route_id_sequence_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.route_stop
    ADD CONSTRAINT route_stop_route_id_sequence_key UNIQUE (route_id, sequence);


--
-- Name: salary_component salary_component_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_component
    ADD CONSTRAINT salary_component_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: salary_component salary_component_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_component
    ADD CONSTRAINT salary_component_pkey PRIMARY KEY (id);


--
-- Name: salary_structure salary_structure_employee_id_effective_from_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_structure
    ADD CONSTRAINT salary_structure_employee_id_effective_from_key UNIQUE (employee_id, effective_from);


--
-- Name: salary_structure_line salary_structure_line_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_structure_line
    ADD CONSTRAINT salary_structure_line_pkey PRIMARY KEY (salary_structure_id, salary_component_id);


--
-- Name: salary_structure salary_structure_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_structure
    ADD CONSTRAINT salary_structure_pkey PRIMARY KEY (id);


--
-- Name: section section_class_group_id_academic_year_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.section
    ADD CONSTRAINT section_class_group_id_academic_year_id_name_key UNIQUE (class_group_id, academic_year_id, name);


--
-- Name: section section_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.section
    ADD CONSTRAINT section_pkey PRIMARY KEY (id);


--
-- Name: shift shift_institution_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shift
    ADD CONSTRAINT shift_institution_id_name_key UNIQUE (institution_id, name);


--
-- Name: shift shift_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shift
    ADD CONSTRAINT shift_pkey PRIMARY KEY (id);


--
-- Name: staff_attendance staff_attendance_employee_id_work_date_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_attendance
    ADD CONSTRAINT staff_attendance_employee_id_work_date_key UNIQUE (employee_id, work_date);


--
-- Name: staff_attendance staff_attendance_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_attendance
    ADD CONSTRAINT staff_attendance_pkey PRIMARY KEY (id);


--
-- Name: student_fee student_fee_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_fee
    ADD CONSTRAINT student_fee_pkey PRIMARY KEY (id);


--
-- Name: student_fee student_fee_student_id_fee_installment_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_fee
    ADD CONSTRAINT student_fee_student_id_fee_installment_id_key UNIQUE (student_id, fee_installment_id);


--
-- Name: student_guardian student_guardian_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_guardian
    ADD CONSTRAINT student_guardian_pkey PRIMARY KEY (student_id, guardian_id);


--
-- Name: student student_institution_id_admission_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student
    ADD CONSTRAINT student_institution_id_admission_no_key UNIQUE (institution_id, admission_no);


--
-- Name: student student_institution_id_student_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student
    ADD CONSTRAINT student_institution_id_student_code_key UNIQUE (institution_id, student_code);


--
-- Name: student_photo_history student_photo_history_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_photo_history
    ADD CONSTRAINT student_photo_history_pkey PRIMARY KEY (id);


--
-- Name: student student_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student
    ADD CONSTRAINT student_pkey PRIMARY KEY (id);


--
-- Name: study_material study_material_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_material
    ADD CONSTRAINT study_material_pkey PRIMARY KEY (id);


--
-- Name: subject subject_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.subject
    ADD CONSTRAINT subject_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: subject subject_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.subject
    ADD CONSTRAINT subject_pkey PRIMARY KEY (id);


--
-- Name: subscription_plan subscription_plan_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.subscription_plan
    ADD CONSTRAINT subscription_plan_code_key UNIQUE (code);


--
-- Name: subscription_plan subscription_plan_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.subscription_plan
    ADD CONSTRAINT subscription_plan_pkey PRIMARY KEY (id);


--
-- Name: support_case support_case_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_case
    ADD CONSTRAINT support_case_pkey PRIMARY KEY (id);


--
-- Name: syllabus_topic syllabus_topic_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.syllabus_topic
    ADD CONSTRAINT syllabus_topic_pkey PRIMARY KEY (id);


--
-- Name: teaching_assignment teaching_assignment_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teaching_assignment
    ADD CONSTRAINT teaching_assignment_pkey PRIMARY KEY (id);


--
-- Name: teaching_assignment teaching_assignment_section_id_subject_id_employee_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teaching_assignment
    ADD CONSTRAINT teaching_assignment_section_id_subject_id_employee_id_key UNIQUE (section_id, subject_id, employee_id);


--
-- Name: timetable_slot timetable_slot_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_slot
    ADD CONSTRAINT timetable_slot_pkey PRIMARY KEY (id);


--
-- Name: timetable_slot timetable_slot_section_id_day_of_week_period_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_slot
    ADD CONSTRAINT timetable_slot_section_id_day_of_week_period_no_key UNIQUE (section_id, day_of_week, period_no);


--
-- Name: transport_allocation transport_allocation_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_allocation
    ADD CONSTRAINT transport_allocation_pkey PRIMARY KEY (id);


--
-- Name: transport_route transport_route_institution_id_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_route
    ADD CONSTRAINT transport_route_institution_id_code_key UNIQUE (institution_id, code);


--
-- Name: transport_route transport_route_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_route
    ADD CONSTRAINT transport_route_pkey PRIMARY KEY (id);


--
-- Name: user_dashboard_layout user_dashboard_layout_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_dashboard_layout
    ADD CONSTRAINT user_dashboard_layout_pkey PRIMARY KEY (user_id);


--
-- Name: user_role user_role_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role
    ADD CONSTRAINT user_role_pkey PRIMARY KEY (id);


--
-- Name: user_role user_role_user_id_role_id_campus_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role
    ADD CONSTRAINT user_role_user_id_role_id_campus_id_key UNIQUE (user_id, role_id, campus_id);


--
-- Name: user_session user_session_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_session
    ADD CONSTRAINT user_session_pkey PRIMARY KEY (id);


--
-- Name: user_session user_session_refresh_token_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_session
    ADD CONSTRAINT user_session_refresh_token_hash_key UNIQUE (refresh_token_hash);


--
-- Name: vehicle vehicle_institution_id_registration_no_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle
    ADD CONSTRAINT vehicle_institution_id_registration_no_key UNIQUE (institution_id, registration_no);


--
-- Name: vehicle_log vehicle_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_log
    ADD CONSTRAINT vehicle_log_pkey PRIMARY KEY (id);


--
-- Name: vehicle vehicle_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle
    ADD CONSTRAINT vehicle_pkey PRIMARY KEY (id);


--
-- Name: vendor vendor_institution_id_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vendor
    ADD CONSTRAINT vendor_institution_id_name_key UNIQUE (institution_id, name);


--
-- Name: vendor vendor_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vendor
    ADD CONSTRAINT vendor_pkey PRIMARY KEY (id);


--
-- Name: flyway_schema_history_s_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX flyway_schema_history_s_idx ON public.flyway_schema_history USING btree (success);


--
-- Name: ix_app_user_inst; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_app_user_inst ON public.app_user USING btree (institution_id);


--
-- Name: ix_assignment_section; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_assignment_section ON public.assignment USING btree (section_id, due_at);


--
-- Name: ix_att_record_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_att_record_student ON public.attendance_record USING btree (student_id);


--
-- Name: ix_att_session_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_att_session_date ON public.attendance_session USING btree (institution_id, session_date);


--
-- Name: ix_audit_entity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_audit_entity ON public.audit_log USING btree (entity_type, entity_id);


--
-- Name: ix_audit_inst_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_audit_inst_time ON public.audit_log USING btree (institution_id, created_at DESC);


--
-- Name: ix_automation_exec_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_automation_exec_time ON public.automation_execution USING btree (institution_id, created_at DESC);


--
-- Name: ix_campus_inst; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_campus_inst ON public.campus USING btree (institution_id);


--
-- Name: ix_document_owner; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_document_owner ON public.document_object USING btree (owner_type, owner_id);


--
-- Name: ix_employee_dept; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_employee_dept ON public.employee USING btree (institution_id, department_id);


--
-- Name: ix_employee_shift; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_employee_shift ON public.employee_shift USING btree (employee_id, effective_from DESC);


--
-- Name: ix_employee_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_employee_user ON public.employee USING btree (user_id);


--
-- Name: ix_enquiry_stage; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_enquiry_stage ON public.admission_enquiry USING btree (institution_id, stage);


--
-- Name: ix_enrolment_section; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_enrolment_section ON public.enrolment USING btree (section_id, status);


--
-- Name: ix_expense_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_expense_date ON public.expense_voucher USING btree (institution_id, expense_date);


--
-- Name: ix_guardian_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_guardian_user ON public.guardian USING btree (user_id);


--
-- Name: ix_leave_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_leave_emp ON public.leave_request USING btree (employee_id, from_date);


--
-- Name: ix_leave_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_leave_status ON public.leave_request USING btree (institution_id, status);


--
-- Name: ix_ledger_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_ledger_student ON public.fee_ledger_entry USING btree (student_id, created_at);


--
-- Name: ix_login_history_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_login_history_user ON public.login_history USING btree (user_id, created_at DESC);


--
-- Name: ix_material_section; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_material_section ON public.study_material USING btree (section_id);


--
-- Name: ix_notice_inst; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_notice_inst ON public.notice USING btree (institution_id, published_at DESC);


--
-- Name: ix_notification_dispatch; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_notification_dispatch ON public.notification USING btree (status, next_attempt_at);


--
-- Name: ix_notification_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_notification_user ON public.notification USING btree (recipient_user_id, created_at DESC);


--
-- Name: ix_payment_order_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_order_status ON public.payment_order USING btree (status, expires_at);


--
-- Name: ix_payment_order_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_order_student ON public.payment_order USING btree (student_id, created_at DESC);


--
-- Name: ix_payslip_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payslip_emp ON public.payslip USING btree (employee_id);


--
-- Name: ix_receipt_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_receipt_student ON public.receipt USING btree (student_id);


--
-- Name: ix_section_inst; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_section_inst ON public.section USING btree (institution_id);


--
-- Name: ix_staff_att_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_staff_att_date ON public.staff_attendance USING btree (institution_id, work_date);


--
-- Name: ix_student_fee_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_student_fee_due ON public.student_fee USING btree (institution_id, status, due_date);


--
-- Name: ix_student_fee_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_student_fee_student ON public.student_fee USING btree (student_id, status);


--
-- Name: ix_student_guardian_g; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_student_guardian_g ON public.student_guardian USING btree (guardian_id);


--
-- Name: ix_student_inst_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_student_inst_status ON public.student USING btree (institution_id, lifecycle_status);


--
-- Name: ix_student_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_student_name ON public.student USING btree (institution_id, lower((((first_name)::text || ' '::text) || (last_name)::text)));


--
-- Name: ix_syllabus_section_subject; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_syllabus_section_subject ON public.syllabus_topic USING btree (section_id, subject_id);


--
-- Name: ix_teaching_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_teaching_emp ON public.teaching_assignment USING btree (employee_id);


--
-- Name: ix_timetable_emp; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_timetable_emp ON public.timetable_slot USING btree (employee_id, day_of_week);


--
-- Name: ix_user_role_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_user_role_user ON public.user_role USING btree (user_id);


--
-- Name: ix_user_session_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_user_session_user ON public.user_session USING btree (user_id);


--
-- Name: ux_academic_year_current; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_academic_year_current ON public.academic_year USING btree (institution_id) WHERE is_current;


--
-- Name: ux_app_user_email; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_app_user_email ON public.app_user USING btree (lower((email)::text));


--
-- Name: ux_hostel_bed_active; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_hostel_bed_active ON public.hostel_allocation USING btree (room_id, bed_label) WHERE ((status)::text = 'ACTIVE'::text);


--
-- Name: ux_hostel_student_active; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_hostel_student_active ON public.hostel_allocation USING btree (student_id) WHERE ((status)::text = 'ACTIVE'::text);


--
-- Name: ux_ledger_fine_ref; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_ledger_fine_ref ON public.fee_ledger_entry USING btree (student_fee_id, reference) WHERE ((entry_type)::text = 'FINE'::text);


--
-- Name: ux_payroll_period; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_payroll_period ON public.payroll_run USING btree (institution_id, period_year, period_month) WHERE ((status)::text <> 'CANCELLED'::text);


--
-- Name: ux_role_code; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_role_code ON public.role USING btree (COALESCE(institution_id, '00000000-0000-0000-0000-000000000000'::uuid), code);


--
-- Name: ux_transport_student_active; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_transport_student_active ON public.transport_allocation USING btree (student_id) WHERE ((status)::text = 'ACTIVE'::text);


--
-- Name: fee_ledger_entry trg_ledger_no_update; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_ledger_no_update BEFORE DELETE OR UPDATE ON public.fee_ledger_entry FOR EACH ROW EXECUTE FUNCTION public.cf_ledger_immutable();


--
-- Name: academic_year academic_year_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_year
    ADD CONSTRAINT academic_year_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: activity activity_coordinator_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity
    ADD CONSTRAINT activity_coordinator_employee_id_fkey FOREIGN KEY (coordinator_employee_id) REFERENCES public.employee(id);


--
-- Name: activity activity_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity
    ADD CONSTRAINT activity_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: activity_participation activity_participation_activity_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity_participation
    ADD CONSTRAINT activity_participation_activity_id_fkey FOREIGN KEY (activity_id) REFERENCES public.activity(id) ON DELETE CASCADE;


--
-- Name: activity_participation activity_participation_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity_participation
    ADD CONSTRAINT activity_participation_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: activity_participation activity_participation_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.activity_participation
    ADD CONSTRAINT activity_participation_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id) ON DELETE CASCADE;


--
-- Name: admission_enquiry admission_enquiry_assigned_to_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.admission_enquiry
    ADD CONSTRAINT admission_enquiry_assigned_to_fkey FOREIGN KEY (assigned_to) REFERENCES public.app_user(id);


--
-- Name: admission_enquiry admission_enquiry_campus_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.admission_enquiry
    ADD CONSTRAINT admission_enquiry_campus_id_fkey FOREIGN KEY (campus_id) REFERENCES public.campus(id);


--
-- Name: admission_enquiry admission_enquiry_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.admission_enquiry
    ADD CONSTRAINT admission_enquiry_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: admission_enquiry admission_enquiry_program_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.admission_enquiry
    ADD CONSTRAINT admission_enquiry_program_id_fkey FOREIGN KEY (program_id) REFERENCES public.program(id);


--
-- Name: app_user app_user_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.app_user
    ADD CONSTRAINT app_user_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: asset asset_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asset
    ADD CONSTRAINT asset_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: assignment assignment_attachment_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment
    ADD CONSTRAINT assignment_attachment_document_id_fkey FOREIGN KEY (attachment_document_id) REFERENCES public.document_object(id);


--
-- Name: assignment assignment_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment
    ADD CONSTRAINT assignment_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: assignment assignment_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment
    ADD CONSTRAINT assignment_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: assignment assignment_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment
    ADD CONSTRAINT assignment_section_id_fkey FOREIGN KEY (section_id) REFERENCES public.section(id);


--
-- Name: assignment assignment_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment
    ADD CONSTRAINT assignment_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subject(id);


--
-- Name: assignment_submission assignment_submission_assignment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submission
    ADD CONSTRAINT assignment_submission_assignment_id_fkey FOREIGN KEY (assignment_id) REFERENCES public.assignment(id) ON DELETE CASCADE;


--
-- Name: assignment_submission assignment_submission_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submission
    ADD CONSTRAINT assignment_submission_document_id_fkey FOREIGN KEY (document_id) REFERENCES public.document_object(id);


--
-- Name: assignment_submission assignment_submission_evaluated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submission
    ADD CONSTRAINT assignment_submission_evaluated_by_fkey FOREIGN KEY (evaluated_by) REFERENCES public.app_user(id);


--
-- Name: assignment_submission assignment_submission_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submission
    ADD CONSTRAINT assignment_submission_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: assignment_submission assignment_submission_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.assignment_submission
    ADD CONSTRAINT assignment_submission_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: attendance_correction attendance_correction_corrected_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_correction
    ADD CONSTRAINT attendance_correction_corrected_by_fkey FOREIGN KEY (corrected_by) REFERENCES public.app_user(id);


--
-- Name: attendance_correction attendance_correction_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_correction
    ADD CONSTRAINT attendance_correction_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: attendance_correction attendance_correction_record_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_correction
    ADD CONSTRAINT attendance_correction_record_id_fkey FOREIGN KEY (record_id) REFERENCES public.attendance_record(id) ON DELETE CASCADE;


--
-- Name: attendance_correction_request attendance_correction_request_decided_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_correction_request
    ADD CONSTRAINT attendance_correction_request_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.app_user(id);


--
-- Name: attendance_correction_request attendance_correction_request_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_correction_request
    ADD CONSTRAINT attendance_correction_request_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: attendance_correction_request attendance_correction_request_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_correction_request
    ADD CONSTRAINT attendance_correction_request_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: attendance_qr_token attendance_qr_token_campus_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_qr_token
    ADD CONSTRAINT attendance_qr_token_campus_id_fkey FOREIGN KEY (campus_id) REFERENCES public.campus(id);


--
-- Name: attendance_qr_token attendance_qr_token_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_qr_token
    ADD CONSTRAINT attendance_qr_token_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- Name: attendance_qr_token attendance_qr_token_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_qr_token
    ADD CONSTRAINT attendance_qr_token_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: attendance_record attendance_record_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_record
    ADD CONSTRAINT attendance_record_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: attendance_record attendance_record_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_record
    ADD CONSTRAINT attendance_record_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.attendance_session(id) ON DELETE CASCADE;


--
-- Name: attendance_record attendance_record_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_record
    ADD CONSTRAINT attendance_record_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: attendance_session attendance_session_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_session
    ADD CONSTRAINT attendance_session_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: attendance_session attendance_session_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_session
    ADD CONSTRAINT attendance_session_section_id_fkey FOREIGN KEY (section_id) REFERENCES public.section(id);


--
-- Name: attendance_session attendance_session_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_session
    ADD CONSTRAINT attendance_session_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subject(id);


--
-- Name: attendance_session attendance_session_taken_by_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_session
    ADD CONSTRAINT attendance_session_taken_by_employee_id_fkey FOREIGN KEY (taken_by_employee_id) REFERENCES public.employee(id);


--
-- Name: attendance_session attendance_session_timetable_slot_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.attendance_session
    ADD CONSTRAINT attendance_session_timetable_slot_id_fkey FOREIGN KEY (timetable_slot_id) REFERENCES public.timetable_slot(id);


--
-- Name: audit_log audit_log_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log
    ADD CONSTRAINT audit_log_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: automation_execution automation_execution_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_execution
    ADD CONSTRAINT automation_execution_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: automation_execution automation_execution_workflow_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_execution
    ADD CONSTRAINT automation_execution_workflow_id_fkey FOREIGN KEY (workflow_id) REFERENCES public.automation_workflow(id) ON DELETE CASCADE;


--
-- Name: automation_workflow automation_workflow_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow
    ADD CONSTRAINT automation_workflow_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- Name: automation_workflow automation_workflow_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow
    ADD CONSTRAINT automation_workflow_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: automation_workflow automation_workflow_updated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow
    ADD CONSTRAINT automation_workflow_updated_by_fkey FOREIGN KEY (updated_by) REFERENCES public.app_user(id);


--
-- Name: automation_workflow_version automation_workflow_version_changed_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow_version
    ADD CONSTRAINT automation_workflow_version_changed_by_fkey FOREIGN KEY (changed_by) REFERENCES public.app_user(id);


--
-- Name: automation_workflow_version automation_workflow_version_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow_version
    ADD CONSTRAINT automation_workflow_version_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: automation_workflow_version automation_workflow_version_workflow_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.automation_workflow_version
    ADD CONSTRAINT automation_workflow_version_workflow_id_fkey FOREIGN KEY (workflow_id) REFERENCES public.automation_workflow(id) ON DELETE CASCADE;


--
-- Name: biometric_consent biometric_consent_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biometric_consent
    ADD CONSTRAINT biometric_consent_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: biometric_template biometric_template_consent_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biometric_template
    ADD CONSTRAINT biometric_template_consent_id_fkey FOREIGN KEY (consent_id) REFERENCES public.biometric_consent(id) ON DELETE CASCADE;


--
-- Name: biometric_template biometric_template_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.biometric_template
    ADD CONSTRAINT biometric_template_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: budget budget_academic_year_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.budget
    ADD CONSTRAINT budget_academic_year_id_fkey FOREIGN KEY (academic_year_id) REFERENCES public.academic_year(id);


--
-- Name: budget budget_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.budget
    ADD CONSTRAINT budget_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.department(id);


--
-- Name: budget budget_expense_category_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.budget
    ADD CONSTRAINT budget_expense_category_id_fkey FOREIGN KEY (expense_category_id) REFERENCES public.expense_category(id);


--
-- Name: budget budget_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.budget
    ADD CONSTRAINT budget_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: calendar_event calendar_event_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.calendar_event
    ADD CONSTRAINT calendar_event_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: campus campus_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.campus
    ADD CONSTRAINT campus_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: channel_config channel_config_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.channel_config
    ADD CONSTRAINT channel_config_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: class_group class_group_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_group
    ADD CONSTRAINT class_group_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: class_group class_group_program_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.class_group
    ADD CONSTRAINT class_group_program_id_fkey FOREIGN KEY (program_id) REFERENCES public.program(id);


--
-- Name: communication_preference communication_preference_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.communication_preference
    ADD CONSTRAINT communication_preference_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: communication_preference communication_preference_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.communication_preference
    ADD CONSTRAINT communication_preference_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.app_user(id) ON DELETE CASCADE;


--
-- Name: concession concession_approved_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concession
    ADD CONSTRAINT concession_approved_by_fkey FOREIGN KEY (approved_by) REFERENCES public.app_user(id);


--
-- Name: concession concession_fee_category_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concession
    ADD CONSTRAINT concession_fee_category_id_fkey FOREIGN KEY (fee_category_id) REFERENCES public.fee_category(id);


--
-- Name: concession concession_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concession
    ADD CONSTRAINT concession_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: concession concession_requested_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concession
    ADD CONSTRAINT concession_requested_by_fkey FOREIGN KEY (requested_by) REFERENCES public.app_user(id);


--
-- Name: concession concession_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.concession
    ADD CONSTRAINT concession_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: department department_campus_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department
    ADD CONSTRAINT department_campus_id_fkey FOREIGN KEY (campus_id) REFERENCES public.campus(id);


--
-- Name: department department_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department
    ADD CONSTRAINT department_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: designation designation_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.designation
    ADD CONSTRAINT designation_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: document_object document_object_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.document_object
    ADD CONSTRAINT document_object_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: document_object document_object_uploaded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.document_object
    ADD CONSTRAINT document_object_uploaded_by_fkey FOREIGN KEY (uploaded_by) REFERENCES public.app_user(id);


--
-- Name: employee employee_campus_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee
    ADD CONSTRAINT employee_campus_id_fkey FOREIGN KEY (campus_id) REFERENCES public.campus(id);


--
-- Name: employee employee_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee
    ADD CONSTRAINT employee_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.department(id);


--
-- Name: employee employee_designation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee
    ADD CONSTRAINT employee_designation_id_fkey FOREIGN KEY (designation_id) REFERENCES public.designation(id);


--
-- Name: employee employee_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee
    ADD CONSTRAINT employee_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: employee employee_reporting_manager_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee
    ADD CONSTRAINT employee_reporting_manager_id_fkey FOREIGN KEY (reporting_manager_id) REFERENCES public.employee(id);


--
-- Name: employee_shift employee_shift_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_shift
    ADD CONSTRAINT employee_shift_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: employee_shift employee_shift_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_shift
    ADD CONSTRAINT employee_shift_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: employee_shift employee_shift_shift_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee_shift
    ADD CONSTRAINT employee_shift_shift_id_fkey FOREIGN KEY (shift_id) REFERENCES public.shift(id);


--
-- Name: employee employee_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.employee
    ADD CONSTRAINT employee_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.app_user(id);


--
-- Name: enrolment enrolment_academic_year_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrolment
    ADD CONSTRAINT enrolment_academic_year_id_fkey FOREIGN KEY (academic_year_id) REFERENCES public.academic_year(id);


--
-- Name: enrolment enrolment_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrolment
    ADD CONSTRAINT enrolment_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: enrolment enrolment_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrolment
    ADD CONSTRAINT enrolment_section_id_fkey FOREIGN KEY (section_id) REFERENCES public.section(id);


--
-- Name: enrolment enrolment_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.enrolment
    ADD CONSTRAINT enrolment_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: exam exam_academic_year_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam
    ADD CONSTRAINT exam_academic_year_id_fkey FOREIGN KEY (academic_year_id) REFERENCES public.academic_year(id);


--
-- Name: exam exam_class_group_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam
    ADD CONSTRAINT exam_class_group_id_fkey FOREIGN KEY (class_group_id) REFERENCES public.class_group(id);


--
-- Name: exam exam_grading_scheme_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam
    ADD CONSTRAINT exam_grading_scheme_id_fkey FOREIGN KEY (grading_scheme_id) REFERENCES public.grading_scheme(id);


--
-- Name: exam exam_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam
    ADD CONSTRAINT exam_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: exam_mark exam_mark_entered_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_mark
    ADD CONSTRAINT exam_mark_entered_by_fkey FOREIGN KEY (entered_by) REFERENCES public.app_user(id);


--
-- Name: exam_mark exam_mark_exam_paper_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_mark
    ADD CONSTRAINT exam_mark_exam_paper_id_fkey FOREIGN KEY (exam_paper_id) REFERENCES public.exam_paper(id) ON DELETE CASCADE;


--
-- Name: exam_mark exam_mark_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_mark
    ADD CONSTRAINT exam_mark_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: exam_mark exam_mark_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_mark
    ADD CONSTRAINT exam_mark_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: exam_paper exam_paper_exam_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_paper
    ADD CONSTRAINT exam_paper_exam_id_fkey FOREIGN KEY (exam_id) REFERENCES public.exam(id) ON DELETE CASCADE;


--
-- Name: exam_paper exam_paper_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_paper
    ADD CONSTRAINT exam_paper_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: exam_paper exam_paper_invigilator_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_paper
    ADD CONSTRAINT exam_paper_invigilator_employee_id_fkey FOREIGN KEY (invigilator_employee_id) REFERENCES public.employee(id);


--
-- Name: exam_paper exam_paper_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_paper
    ADD CONSTRAINT exam_paper_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subject(id);


--
-- Name: exam exam_published_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam
    ADD CONSTRAINT exam_published_by_fkey FOREIGN KEY (published_by) REFERENCES public.app_user(id);


--
-- Name: exam_result exam_result_exam_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_result
    ADD CONSTRAINT exam_result_exam_id_fkey FOREIGN KEY (exam_id) REFERENCES public.exam(id) ON DELETE CASCADE;


--
-- Name: exam_result exam_result_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_result
    ADD CONSTRAINT exam_result_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: exam_result exam_result_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_result
    ADD CONSTRAINT exam_result_section_id_fkey FOREIGN KEY (section_id) REFERENCES public.section(id);


--
-- Name: exam_result exam_result_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.exam_result
    ADD CONSTRAINT exam_result_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: expense_category expense_category_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_category
    ADD CONSTRAINT expense_category_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: expense_voucher expense_voucher_approved_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_voucher
    ADD CONSTRAINT expense_voucher_approved_by_fkey FOREIGN KEY (approved_by) REFERENCES public.app_user(id);


--
-- Name: expense_voucher expense_voucher_attachment_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_voucher
    ADD CONSTRAINT expense_voucher_attachment_document_id_fkey FOREIGN KEY (attachment_document_id) REFERENCES public.document_object(id);


--
-- Name: expense_voucher expense_voucher_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_voucher
    ADD CONSTRAINT expense_voucher_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.department(id);


--
-- Name: expense_voucher expense_voucher_expense_category_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_voucher
    ADD CONSTRAINT expense_voucher_expense_category_id_fkey FOREIGN KEY (expense_category_id) REFERENCES public.expense_category(id);


--
-- Name: expense_voucher expense_voucher_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_voucher
    ADD CONSTRAINT expense_voucher_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: expense_voucher expense_voucher_submitted_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_voucher
    ADD CONSTRAINT expense_voucher_submitted_by_fkey FOREIGN KEY (submitted_by) REFERENCES public.app_user(id);


--
-- Name: expense_voucher expense_voucher_vendor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.expense_voucher
    ADD CONSTRAINT expense_voucher_vendor_id_fkey FOREIGN KEY (vendor_id) REFERENCES public.vendor(id);


--
-- Name: fee_category fee_category_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_category
    ADD CONSTRAINT fee_category_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: fee_installment fee_installment_fee_structure_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_installment
    ADD CONSTRAINT fee_installment_fee_structure_id_fkey FOREIGN KEY (fee_structure_id) REFERENCES public.fee_structure(id) ON DELETE CASCADE;


--
-- Name: fee_installment fee_installment_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_installment
    ADD CONSTRAINT fee_installment_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: fee_ledger_entry fee_ledger_entry_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_ledger_entry
    ADD CONSTRAINT fee_ledger_entry_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: fee_ledger_entry fee_ledger_entry_reverses_entry_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_ledger_entry
    ADD CONSTRAINT fee_ledger_entry_reverses_entry_id_fkey FOREIGN KEY (reverses_entry_id) REFERENCES public.fee_ledger_entry(id);


--
-- Name: fee_ledger_entry fee_ledger_entry_student_fee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_ledger_entry
    ADD CONSTRAINT fee_ledger_entry_student_fee_id_fkey FOREIGN KEY (student_fee_id) REFERENCES public.student_fee(id);


--
-- Name: fee_ledger_entry fee_ledger_entry_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_ledger_entry
    ADD CONSTRAINT fee_ledger_entry_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: fee_structure fee_structure_academic_year_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structure
    ADD CONSTRAINT fee_structure_academic_year_id_fkey FOREIGN KEY (academic_year_id) REFERENCES public.academic_year(id);


--
-- Name: fee_structure fee_structure_class_group_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structure
    ADD CONSTRAINT fee_structure_class_group_id_fkey FOREIGN KEY (class_group_id) REFERENCES public.class_group(id);


--
-- Name: fee_structure fee_structure_fee_category_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structure
    ADD CONSTRAINT fee_structure_fee_category_id_fkey FOREIGN KEY (fee_category_id) REFERENCES public.fee_category(id);


--
-- Name: fee_structure fee_structure_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structure
    ADD CONSTRAINT fee_structure_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: fee_structure fee_structure_late_fine_policy_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structure
    ADD CONSTRAINT fee_structure_late_fine_policy_id_fkey FOREIGN KEY (late_fine_policy_id) REFERENCES public.late_fine_policy(id);


--
-- Name: fee_structure fee_structure_program_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.fee_structure
    ADD CONSTRAINT fee_structure_program_id_fkey FOREIGN KEY (program_id) REFERENCES public.program(id);


--
-- Name: department fk_department_head; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.department
    ADD CONSTRAINT fk_department_head FOREIGN KEY (head_employee_id) REFERENCES public.employee(id);


--
-- Name: section fk_section_class_teacher; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.section
    ADD CONSTRAINT fk_section_class_teacher FOREIGN KEY (class_teacher_employee_id) REFERENCES public.employee(id);


--
-- Name: geofence geofence_campus_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.geofence
    ADD CONSTRAINT geofence_campus_id_fkey FOREIGN KEY (campus_id) REFERENCES public.campus(id);


--
-- Name: geofence geofence_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.geofence
    ADD CONSTRAINT geofence_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: grade_band grade_band_grading_scheme_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grade_band
    ADD CONSTRAINT grade_band_grading_scheme_id_fkey FOREIGN KEY (grading_scheme_id) REFERENCES public.grading_scheme(id) ON DELETE CASCADE;


--
-- Name: grade_band grade_band_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grade_band
    ADD CONSTRAINT grade_band_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: grading_scheme grading_scheme_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.grading_scheme
    ADD CONSTRAINT grading_scheme_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: guardian guardian_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.guardian
    ADD CONSTRAINT guardian_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: guardian guardian_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.guardian
    ADD CONSTRAINT guardian_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.app_user(id);


--
-- Name: holiday holiday_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.holiday
    ADD CONSTRAINT holiday_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: hostel_allocation hostel_allocation_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel_allocation
    ADD CONSTRAINT hostel_allocation_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: hostel_allocation hostel_allocation_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel_allocation
    ADD CONSTRAINT hostel_allocation_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.hostel_room(id);


--
-- Name: hostel_allocation hostel_allocation_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel_allocation
    ADD CONSTRAINT hostel_allocation_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: hostel hostel_campus_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel
    ADD CONSTRAINT hostel_campus_id_fkey FOREIGN KEY (campus_id) REFERENCES public.campus(id);


--
-- Name: hostel hostel_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel
    ADD CONSTRAINT hostel_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: hostel_room hostel_room_hostel_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel_room
    ADD CONSTRAINT hostel_room_hostel_id_fkey FOREIGN KEY (hostel_id) REFERENCES public.hostel(id) ON DELETE CASCADE;


--
-- Name: hostel_room hostel_room_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel_room
    ADD CONSTRAINT hostel_room_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: hostel hostel_warden_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.hostel
    ADD CONSTRAINT hostel_warden_employee_id_fkey FOREIGN KEY (warden_employee_id) REFERENCES public.employee(id);


--
-- Name: institution_counter institution_counter_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.institution_counter
    ADD CONSTRAINT institution_counter_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: institution institution_plan_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.institution
    ADD CONSTRAINT institution_plan_id_fkey FOREIGN KEY (plan_id) REFERENCES public.subscription_plan(id);


--
-- Name: integration_connection integration_connection_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_connection
    ADD CONSTRAINT integration_connection_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: integration_log integration_log_connection_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_log
    ADD CONSTRAINT integration_log_connection_id_fkey FOREIGN KEY (connection_id) REFERENCES public.integration_connection(id) ON DELETE CASCADE;


--
-- Name: integration_log integration_log_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_log
    ADD CONSTRAINT integration_log_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: integration_mapping integration_mapping_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.integration_mapping
    ADD CONSTRAINT integration_mapping_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: job_applicant job_applicant_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.job_applicant
    ADD CONSTRAINT job_applicant_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: job_applicant job_applicant_job_opening_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.job_applicant
    ADD CONSTRAINT job_applicant_job_opening_id_fkey FOREIGN KEY (job_opening_id) REFERENCES public.job_opening(id);


--
-- Name: job_opening job_opening_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.job_opening
    ADD CONSTRAINT job_opening_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.department(id);


--
-- Name: job_opening job_opening_designation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.job_opening
    ADD CONSTRAINT job_opening_designation_id_fkey FOREIGN KEY (designation_id) REFERENCES public.designation(id);


--
-- Name: job_opening job_opening_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.job_opening
    ADD CONSTRAINT job_opening_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: late_fine_policy late_fine_policy_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_fine_policy
    ADD CONSTRAINT late_fine_policy_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: leave_balance leave_balance_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_balance
    ADD CONSTRAINT leave_balance_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: leave_balance leave_balance_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_balance
    ADD CONSTRAINT leave_balance_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: leave_balance leave_balance_leave_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_balance
    ADD CONSTRAINT leave_balance_leave_type_id_fkey FOREIGN KEY (leave_type_id) REFERENCES public.leave_type(id);


--
-- Name: leave_request leave_request_approver_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_request
    ADD CONSTRAINT leave_request_approver_employee_id_fkey FOREIGN KEY (approver_employee_id) REFERENCES public.employee(id);


--
-- Name: leave_request leave_request_decided_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_request
    ADD CONSTRAINT leave_request_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.app_user(id);


--
-- Name: leave_request leave_request_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_request
    ADD CONSTRAINT leave_request_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: leave_request leave_request_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_request
    ADD CONSTRAINT leave_request_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: leave_request leave_request_leave_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_request
    ADD CONSTRAINT leave_request_leave_type_id_fkey FOREIGN KEY (leave_type_id) REFERENCES public.leave_type(id);


--
-- Name: leave_type leave_type_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.leave_type
    ADD CONSTRAINT leave_type_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: library_book library_book_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_book
    ADD CONSTRAINT library_book_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: library_issue library_issue_book_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_issue
    ADD CONSTRAINT library_issue_book_id_fkey FOREIGN KEY (book_id) REFERENCES public.library_book(id);


--
-- Name: library_issue library_issue_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_issue
    ADD CONSTRAINT library_issue_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: library_issue library_issue_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_issue
    ADD CONSTRAINT library_issue_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: library_issue library_issue_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.library_issue
    ADD CONSTRAINT library_issue_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: lifecycle_event lifecycle_event_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lifecycle_event
    ADD CONSTRAINT lifecycle_event_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: lifecycle_event lifecycle_event_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.lifecycle_event
    ADD CONSTRAINT lifecycle_event_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id) ON DELETE CASCADE;


--
-- Name: login_history login_history_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.login_history
    ADD CONSTRAINT login_history_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: login_history login_history_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.login_history
    ADD CONSTRAINT login_history_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.app_user(id);


--
-- Name: maintenance_request maintenance_request_asset_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request
    ADD CONSTRAINT maintenance_request_asset_id_fkey FOREIGN KEY (asset_id) REFERENCES public.asset(id);


--
-- Name: maintenance_request maintenance_request_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request
    ADD CONSTRAINT maintenance_request_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: maintenance_request maintenance_request_reported_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request
    ADD CONSTRAINT maintenance_request_reported_by_fkey FOREIGN KEY (reported_by) REFERENCES public.app_user(id);


--
-- Name: message_template message_template_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.message_template
    ADD CONSTRAINT message_template_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: notice notice_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notice
    ADD CONSTRAINT notice_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- Name: notice notice_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notice
    ADD CONSTRAINT notice_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: notification notification_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification
    ADD CONSTRAINT notification_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: notification notification_recipient_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification
    ADD CONSTRAINT notification_recipient_user_id_fkey FOREIGN KEY (recipient_user_id) REFERENCES public.app_user(id);


--
-- Name: notification notification_workflow_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification
    ADD CONSTRAINT notification_workflow_id_fkey FOREIGN KEY (workflow_id) REFERENCES public.automation_workflow(id) ON DELETE SET NULL;


--
-- Name: optional_fee_subscription optional_fee_subscription_fee_structure_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optional_fee_subscription
    ADD CONSTRAINT optional_fee_subscription_fee_structure_id_fkey FOREIGN KEY (fee_structure_id) REFERENCES public.fee_structure(id) ON DELETE CASCADE;


--
-- Name: optional_fee_subscription optional_fee_subscription_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optional_fee_subscription
    ADD CONSTRAINT optional_fee_subscription_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: optional_fee_subscription optional_fee_subscription_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.optional_fee_subscription
    ADD CONSTRAINT optional_fee_subscription_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id) ON DELETE CASCADE;


--
-- Name: other_income other_income_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.other_income
    ADD CONSTRAINT other_income_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- Name: other_income other_income_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.other_income
    ADD CONSTRAINT other_income_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: password_reset_token password_reset_token_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_token
    ADD CONSTRAINT password_reset_token_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: password_reset_token password_reset_token_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.password_reset_token
    ADD CONSTRAINT password_reset_token_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.app_user(id) ON DELETE CASCADE;


--
-- Name: payment_order payment_order_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_order
    ADD CONSTRAINT payment_order_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- Name: payment_order payment_order_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_order
    ADD CONSTRAINT payment_order_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: payment_order payment_order_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_order
    ADD CONSTRAINT payment_order_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: payment_transaction payment_transaction_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_transaction
    ADD CONSTRAINT payment_transaction_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: payment_transaction payment_transaction_payment_order_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_transaction
    ADD CONSTRAINT payment_transaction_payment_order_id_fkey FOREIGN KEY (payment_order_id) REFERENCES public.payment_order(id);


--
-- Name: payroll_run payroll_run_approved_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run
    ADD CONSTRAINT payroll_run_approved_by_fkey FOREIGN KEY (approved_by) REFERENCES public.app_user(id);


--
-- Name: payroll_run payroll_run_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run
    ADD CONSTRAINT payroll_run_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.app_user(id);


--
-- Name: payroll_run payroll_run_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run
    ADD CONSTRAINT payroll_run_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: payroll_run payroll_run_submitted_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_run
    ADD CONSTRAINT payroll_run_submitted_by_fkey FOREIGN KEY (submitted_by) REFERENCES public.app_user(id);


--
-- Name: payroll_settings payroll_settings_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payroll_settings
    ADD CONSTRAINT payroll_settings_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: payslip payslip_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslip
    ADD CONSTRAINT payslip_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: payslip payslip_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslip
    ADD CONSTRAINT payslip_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: payslip payslip_payroll_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payslip
    ADD CONSTRAINT payslip_payroll_run_id_fkey FOREIGN KEY (payroll_run_id) REFERENCES public.payroll_run(id) ON DELETE CASCADE;


--
-- Name: permission_change_log permission_change_log_changed_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permission_change_log
    ADD CONSTRAINT permission_change_log_changed_by_fkey FOREIGN KEY (changed_by) REFERENCES public.app_user(id);


--
-- Name: permission_change_log permission_change_log_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permission_change_log
    ADD CONSTRAINT permission_change_log_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: permission_change_log permission_change_log_role_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permission_change_log
    ADD CONSTRAINT permission_change_log_role_id_fkey FOREIGN KEY (role_id) REFERENCES public.role(id);


--
-- Name: program program_department_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.program
    ADD CONSTRAINT program_department_id_fkey FOREIGN KEY (department_id) REFERENCES public.department(id);


--
-- Name: program program_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.program
    ADD CONSTRAINT program_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: receipt receipt_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.receipt
    ADD CONSTRAINT receipt_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: receipt receipt_payment_transaction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.receipt
    ADD CONSTRAINT receipt_payment_transaction_id_fkey FOREIGN KEY (payment_transaction_id) REFERENCES public.payment_transaction(id);


--
-- Name: receipt receipt_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.receipt
    ADD CONSTRAINT receipt_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: reimbursement_claim reimbursement_claim_approved_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reimbursement_claim
    ADD CONSTRAINT reimbursement_claim_approved_by_fkey FOREIGN KEY (approved_by) REFERENCES public.app_user(id);


--
-- Name: reimbursement_claim reimbursement_claim_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reimbursement_claim
    ADD CONSTRAINT reimbursement_claim_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: reimbursement_claim reimbursement_claim_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reimbursement_claim
    ADD CONSTRAINT reimbursement_claim_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: reimbursement_claim reimbursement_claim_payroll_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reimbursement_claim
    ADD CONSTRAINT reimbursement_claim_payroll_run_id_fkey FOREIGN KEY (payroll_run_id) REFERENCES public.payroll_run(id);


--
-- Name: role role_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role
    ADD CONSTRAINT role_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: role_permission role_permission_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permission
    ADD CONSTRAINT role_permission_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: role_permission role_permission_permission_code_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permission
    ADD CONSTRAINT role_permission_permission_code_fkey FOREIGN KEY (permission_code) REFERENCES public.permission(code);


--
-- Name: role_permission role_permission_role_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permission
    ADD CONSTRAINT role_permission_role_id_fkey FOREIGN KEY (role_id) REFERENCES public.role(id) ON DELETE CASCADE;


--
-- Name: route_stop route_stop_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.route_stop
    ADD CONSTRAINT route_stop_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: route_stop route_stop_route_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.route_stop
    ADD CONSTRAINT route_stop_route_id_fkey FOREIGN KEY (route_id) REFERENCES public.transport_route(id) ON DELETE CASCADE;


--
-- Name: salary_component salary_component_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_component
    ADD CONSTRAINT salary_component_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: salary_structure salary_structure_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_structure
    ADD CONSTRAINT salary_structure_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: salary_structure salary_structure_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_structure
    ADD CONSTRAINT salary_structure_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: salary_structure_line salary_structure_line_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_structure_line
    ADD CONSTRAINT salary_structure_line_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: salary_structure_line salary_structure_line_salary_component_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_structure_line
    ADD CONSTRAINT salary_structure_line_salary_component_id_fkey FOREIGN KEY (salary_component_id) REFERENCES public.salary_component(id);


--
-- Name: salary_structure_line salary_structure_line_salary_structure_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.salary_structure_line
    ADD CONSTRAINT salary_structure_line_salary_structure_id_fkey FOREIGN KEY (salary_structure_id) REFERENCES public.salary_structure(id) ON DELETE CASCADE;


--
-- Name: section section_academic_year_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.section
    ADD CONSTRAINT section_academic_year_id_fkey FOREIGN KEY (academic_year_id) REFERENCES public.academic_year(id);


--
-- Name: section section_campus_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.section
    ADD CONSTRAINT section_campus_id_fkey FOREIGN KEY (campus_id) REFERENCES public.campus(id);


--
-- Name: section section_class_group_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.section
    ADD CONSTRAINT section_class_group_id_fkey FOREIGN KEY (class_group_id) REFERENCES public.class_group(id);


--
-- Name: section section_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.section
    ADD CONSTRAINT section_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: shift shift_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.shift
    ADD CONSTRAINT shift_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: staff_attendance staff_attendance_approved_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_attendance
    ADD CONSTRAINT staff_attendance_approved_by_fkey FOREIGN KEY (approved_by) REFERENCES public.app_user(id);


--
-- Name: staff_attendance staff_attendance_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_attendance
    ADD CONSTRAINT staff_attendance_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: staff_attendance staff_attendance_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_attendance
    ADD CONSTRAINT staff_attendance_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: student student_campus_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student
    ADD CONSTRAINT student_campus_id_fkey FOREIGN KEY (campus_id) REFERENCES public.campus(id);


--
-- Name: student_fee student_fee_academic_year_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_fee
    ADD CONSTRAINT student_fee_academic_year_id_fkey FOREIGN KEY (academic_year_id) REFERENCES public.academic_year(id);


--
-- Name: student_fee student_fee_fee_installment_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_fee
    ADD CONSTRAINT student_fee_fee_installment_id_fkey FOREIGN KEY (fee_installment_id) REFERENCES public.fee_installment(id);


--
-- Name: student_fee student_fee_fee_structure_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_fee
    ADD CONSTRAINT student_fee_fee_structure_id_fkey FOREIGN KEY (fee_structure_id) REFERENCES public.fee_structure(id);


--
-- Name: student_fee student_fee_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_fee
    ADD CONSTRAINT student_fee_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: student_fee student_fee_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_fee
    ADD CONSTRAINT student_fee_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: student_guardian student_guardian_guardian_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_guardian
    ADD CONSTRAINT student_guardian_guardian_id_fkey FOREIGN KEY (guardian_id) REFERENCES public.guardian(id) ON DELETE CASCADE;


--
-- Name: student_guardian student_guardian_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_guardian
    ADD CONSTRAINT student_guardian_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: student_guardian student_guardian_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_guardian
    ADD CONSTRAINT student_guardian_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id) ON DELETE CASCADE;


--
-- Name: student student_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student
    ADD CONSTRAINT student_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: student_photo_history student_photo_history_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_photo_history
    ADD CONSTRAINT student_photo_history_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: student_photo_history student_photo_history_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_photo_history
    ADD CONSTRAINT student_photo_history_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id) ON DELETE CASCADE;


--
-- Name: student_photo_history student_photo_history_uploaded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student_photo_history
    ADD CONSTRAINT student_photo_history_uploaded_by_fkey FOREIGN KEY (uploaded_by) REFERENCES public.app_user(id);


--
-- Name: student student_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.student
    ADD CONSTRAINT student_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.app_user(id);


--
-- Name: study_material study_material_document_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_material
    ADD CONSTRAINT study_material_document_id_fkey FOREIGN KEY (document_id) REFERENCES public.document_object(id);


--
-- Name: study_material study_material_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_material
    ADD CONSTRAINT study_material_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: study_material study_material_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_material
    ADD CONSTRAINT study_material_section_id_fkey FOREIGN KEY (section_id) REFERENCES public.section(id);


--
-- Name: study_material study_material_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_material
    ADD CONSTRAINT study_material_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subject(id);


--
-- Name: study_material study_material_uploaded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_material
    ADD CONSTRAINT study_material_uploaded_by_fkey FOREIGN KEY (uploaded_by) REFERENCES public.app_user(id);


--
-- Name: subject subject_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.subject
    ADD CONSTRAINT subject_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: support_case support_case_assigned_to_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_case
    ADD CONSTRAINT support_case_assigned_to_fkey FOREIGN KEY (assigned_to) REFERENCES public.app_user(id);


--
-- Name: support_case support_case_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_case
    ADD CONSTRAINT support_case_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: support_case support_case_raised_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_case
    ADD CONSTRAINT support_case_raised_by_user_id_fkey FOREIGN KEY (raised_by_user_id) REFERENCES public.app_user(id);


--
-- Name: support_case support_case_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.support_case
    ADD CONSTRAINT support_case_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: syllabus_topic syllabus_topic_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.syllabus_topic
    ADD CONSTRAINT syllabus_topic_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: syllabus_topic syllabus_topic_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.syllabus_topic
    ADD CONSTRAINT syllabus_topic_section_id_fkey FOREIGN KEY (section_id) REFERENCES public.section(id);


--
-- Name: syllabus_topic syllabus_topic_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.syllabus_topic
    ADD CONSTRAINT syllabus_topic_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subject(id);


--
-- Name: syllabus_topic syllabus_topic_updated_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.syllabus_topic
    ADD CONSTRAINT syllabus_topic_updated_by_fkey FOREIGN KEY (updated_by) REFERENCES public.app_user(id);


--
-- Name: teaching_assignment teaching_assignment_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teaching_assignment
    ADD CONSTRAINT teaching_assignment_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: teaching_assignment teaching_assignment_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teaching_assignment
    ADD CONSTRAINT teaching_assignment_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: teaching_assignment teaching_assignment_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teaching_assignment
    ADD CONSTRAINT teaching_assignment_section_id_fkey FOREIGN KEY (section_id) REFERENCES public.section(id);


--
-- Name: teaching_assignment teaching_assignment_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.teaching_assignment
    ADD CONSTRAINT teaching_assignment_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subject(id);


--
-- Name: timetable_slot timetable_slot_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_slot
    ADD CONSTRAINT timetable_slot_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES public.employee(id);


--
-- Name: timetable_slot timetable_slot_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_slot
    ADD CONSTRAINT timetable_slot_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: timetable_slot timetable_slot_section_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_slot
    ADD CONSTRAINT timetable_slot_section_id_fkey FOREIGN KEY (section_id) REFERENCES public.section(id);


--
-- Name: timetable_slot timetable_slot_subject_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.timetable_slot
    ADD CONSTRAINT timetable_slot_subject_id_fkey FOREIGN KEY (subject_id) REFERENCES public.subject(id);


--
-- Name: transport_allocation transport_allocation_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_allocation
    ADD CONSTRAINT transport_allocation_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: transport_allocation transport_allocation_route_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_allocation
    ADD CONSTRAINT transport_allocation_route_id_fkey FOREIGN KEY (route_id) REFERENCES public.transport_route(id);


--
-- Name: transport_allocation transport_allocation_stop_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_allocation
    ADD CONSTRAINT transport_allocation_stop_id_fkey FOREIGN KEY (stop_id) REFERENCES public.route_stop(id);


--
-- Name: transport_allocation transport_allocation_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_allocation
    ADD CONSTRAINT transport_allocation_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.student(id);


--
-- Name: transport_route transport_route_conductor_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_route
    ADD CONSTRAINT transport_route_conductor_employee_id_fkey FOREIGN KEY (conductor_employee_id) REFERENCES public.employee(id);


--
-- Name: transport_route transport_route_driver_employee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_route
    ADD CONSTRAINT transport_route_driver_employee_id_fkey FOREIGN KEY (driver_employee_id) REFERENCES public.employee(id);


--
-- Name: transport_route transport_route_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_route
    ADD CONSTRAINT transport_route_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: transport_route transport_route_vehicle_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.transport_route
    ADD CONSTRAINT transport_route_vehicle_id_fkey FOREIGN KEY (vehicle_id) REFERENCES public.vehicle(id);


--
-- Name: user_dashboard_layout user_dashboard_layout_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_dashboard_layout
    ADD CONSTRAINT user_dashboard_layout_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: user_dashboard_layout user_dashboard_layout_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_dashboard_layout
    ADD CONSTRAINT user_dashboard_layout_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.app_user(id) ON DELETE CASCADE;


--
-- Name: user_role user_role_campus_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role
    ADD CONSTRAINT user_role_campus_id_fkey FOREIGN KEY (campus_id) REFERENCES public.campus(id);


--
-- Name: user_role user_role_granted_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role
    ADD CONSTRAINT user_role_granted_by_fkey FOREIGN KEY (granted_by) REFERENCES public.app_user(id);


--
-- Name: user_role user_role_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role
    ADD CONSTRAINT user_role_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: user_role user_role_role_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role
    ADD CONSTRAINT user_role_role_id_fkey FOREIGN KEY (role_id) REFERENCES public.role(id);


--
-- Name: user_role user_role_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_role
    ADD CONSTRAINT user_role_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.app_user(id) ON DELETE CASCADE;


--
-- Name: user_session user_session_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_session
    ADD CONSTRAINT user_session_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: user_session user_session_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.user_session
    ADD CONSTRAINT user_session_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.app_user(id) ON DELETE CASCADE;


--
-- Name: vehicle vehicle_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle
    ADD CONSTRAINT vehicle_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: vehicle_log vehicle_log_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_log
    ADD CONSTRAINT vehicle_log_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: vehicle_log vehicle_log_vehicle_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vehicle_log
    ADD CONSTRAINT vehicle_log_vehicle_id_fkey FOREIGN KEY (vehicle_id) REFERENCES public.vehicle(id);


--
-- Name: vendor vendor_institution_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.vendor
    ADD CONSTRAINT vendor_institution_id_fkey FOREIGN KEY (institution_id) REFERENCES public.institution(id);


--
-- Name: academic_year; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.academic_year ENABLE ROW LEVEL SECURITY;

--
-- Name: activity; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.activity ENABLE ROW LEVEL SECURITY;

--
-- Name: activity_participation; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.activity_participation ENABLE ROW LEVEL SECURITY;

--
-- Name: admission_enquiry; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.admission_enquiry ENABLE ROW LEVEL SECURITY;

--
-- Name: app_user; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.app_user ENABLE ROW LEVEL SECURITY;

--
-- Name: asset; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.asset ENABLE ROW LEVEL SECURITY;

--
-- Name: assignment; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.assignment ENABLE ROW LEVEL SECURITY;

--
-- Name: assignment_submission; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.assignment_submission ENABLE ROW LEVEL SECURITY;

--
-- Name: attendance_correction; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.attendance_correction ENABLE ROW LEVEL SECURITY;

--
-- Name: attendance_correction_request; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.attendance_correction_request ENABLE ROW LEVEL SECURITY;

--
-- Name: attendance_qr_token; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.attendance_qr_token ENABLE ROW LEVEL SECURITY;

--
-- Name: attendance_record; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.attendance_record ENABLE ROW LEVEL SECURITY;

--
-- Name: attendance_session; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.attendance_session ENABLE ROW LEVEL SECURITY;

--
-- Name: audit_log; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.audit_log ENABLE ROW LEVEL SECURITY;

--
-- Name: automation_execution; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.automation_execution ENABLE ROW LEVEL SECURITY;

--
-- Name: automation_workflow; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.automation_workflow ENABLE ROW LEVEL SECURITY;

--
-- Name: automation_workflow_version; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.automation_workflow_version ENABLE ROW LEVEL SECURITY;

--
-- Name: biometric_consent; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.biometric_consent ENABLE ROW LEVEL SECURITY;

--
-- Name: biometric_template; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.biometric_template ENABLE ROW LEVEL SECURITY;

--
-- Name: budget; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.budget ENABLE ROW LEVEL SECURITY;

--
-- Name: calendar_event; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.calendar_event ENABLE ROW LEVEL SECURITY;

--
-- Name: campus; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.campus ENABLE ROW LEVEL SECURITY;

--
-- Name: channel_config; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.channel_config ENABLE ROW LEVEL SECURITY;

--
-- Name: class_group; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.class_group ENABLE ROW LEVEL SECURITY;

--
-- Name: communication_preference; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.communication_preference ENABLE ROW LEVEL SECURITY;

--
-- Name: concession; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.concession ENABLE ROW LEVEL SECURITY;

--
-- Name: department; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.department ENABLE ROW LEVEL SECURITY;

--
-- Name: designation; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.designation ENABLE ROW LEVEL SECURITY;

--
-- Name: document_object; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.document_object ENABLE ROW LEVEL SECURITY;

--
-- Name: employee; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.employee ENABLE ROW LEVEL SECURITY;

--
-- Name: employee_shift; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.employee_shift ENABLE ROW LEVEL SECURITY;

--
-- Name: enrolment; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.enrolment ENABLE ROW LEVEL SECURITY;

--
-- Name: exam; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.exam ENABLE ROW LEVEL SECURITY;

--
-- Name: exam_mark; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.exam_mark ENABLE ROW LEVEL SECURITY;

--
-- Name: exam_paper; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.exam_paper ENABLE ROW LEVEL SECURITY;

--
-- Name: exam_result; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.exam_result ENABLE ROW LEVEL SECURITY;

--
-- Name: expense_category; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.expense_category ENABLE ROW LEVEL SECURITY;

--
-- Name: expense_voucher; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.expense_voucher ENABLE ROW LEVEL SECURITY;

--
-- Name: fee_category; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.fee_category ENABLE ROW LEVEL SECURITY;

--
-- Name: fee_installment; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.fee_installment ENABLE ROW LEVEL SECURITY;

--
-- Name: fee_ledger_entry; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.fee_ledger_entry ENABLE ROW LEVEL SECURITY;

--
-- Name: fee_structure; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.fee_structure ENABLE ROW LEVEL SECURITY;

--
-- Name: geofence; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.geofence ENABLE ROW LEVEL SECURITY;

--
-- Name: grade_band; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.grade_band ENABLE ROW LEVEL SECURITY;

--
-- Name: grading_scheme; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.grading_scheme ENABLE ROW LEVEL SECURITY;

--
-- Name: guardian; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.guardian ENABLE ROW LEVEL SECURITY;

--
-- Name: holiday; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.holiday ENABLE ROW LEVEL SECURITY;

--
-- Name: hostel; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.hostel ENABLE ROW LEVEL SECURITY;

--
-- Name: hostel_allocation; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.hostel_allocation ENABLE ROW LEVEL SECURITY;

--
-- Name: hostel_room; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.hostel_room ENABLE ROW LEVEL SECURITY;

--
-- Name: institution; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.institution ENABLE ROW LEVEL SECURITY;

--
-- Name: institution_counter; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.institution_counter ENABLE ROW LEVEL SECURITY;

--
-- Name: institution institution_visibility; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY institution_visibility ON public.institution USING ((public.cf_tenant_visible(id) OR (current_setting('app.tenant_id'::text, true) = 'PLATFORM'::text))) WITH CHECK ((public.cf_tenant_visible(id) OR (current_setting('app.tenant_id'::text, true) = 'PLATFORM'::text)));


--
-- Name: integration_connection; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.integration_connection ENABLE ROW LEVEL SECURITY;

--
-- Name: integration_log; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.integration_log ENABLE ROW LEVEL SECURITY;

--
-- Name: integration_mapping; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.integration_mapping ENABLE ROW LEVEL SECURITY;

--
-- Name: job_applicant; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.job_applicant ENABLE ROW LEVEL SECURITY;

--
-- Name: job_opening; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.job_opening ENABLE ROW LEVEL SECURITY;

--
-- Name: late_fine_policy; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.late_fine_policy ENABLE ROW LEVEL SECURITY;

--
-- Name: leave_balance; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.leave_balance ENABLE ROW LEVEL SECURITY;

--
-- Name: leave_request; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.leave_request ENABLE ROW LEVEL SECURITY;

--
-- Name: leave_type; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.leave_type ENABLE ROW LEVEL SECURITY;

--
-- Name: library_book; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.library_book ENABLE ROW LEVEL SECURITY;

--
-- Name: library_issue; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.library_issue ENABLE ROW LEVEL SECURITY;

--
-- Name: lifecycle_event; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.lifecycle_event ENABLE ROW LEVEL SECURITY;

--
-- Name: login_history; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.login_history ENABLE ROW LEVEL SECURITY;

--
-- Name: maintenance_request; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.maintenance_request ENABLE ROW LEVEL SECURITY;

--
-- Name: message_template; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.message_template ENABLE ROW LEVEL SECURITY;

--
-- Name: notice; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.notice ENABLE ROW LEVEL SECURITY;

--
-- Name: notification; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.notification ENABLE ROW LEVEL SECURITY;

--
-- Name: optional_fee_subscription; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.optional_fee_subscription ENABLE ROW LEVEL SECURITY;

--
-- Name: other_income; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.other_income ENABLE ROW LEVEL SECURITY;

--
-- Name: password_reset_token; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.password_reset_token ENABLE ROW LEVEL SECURITY;

--
-- Name: payment_order; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.payment_order ENABLE ROW LEVEL SECURITY;

--
-- Name: payment_transaction; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.payment_transaction ENABLE ROW LEVEL SECURITY;

--
-- Name: payroll_run; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.payroll_run ENABLE ROW LEVEL SECURITY;

--
-- Name: payroll_settings; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.payroll_settings ENABLE ROW LEVEL SECURITY;

--
-- Name: payslip; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.payslip ENABLE ROW LEVEL SECURITY;

--
-- Name: permission_change_log; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.permission_change_log ENABLE ROW LEVEL SECURITY;

--
-- Name: program; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.program ENABLE ROW LEVEL SECURITY;

--
-- Name: receipt; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.receipt ENABLE ROW LEVEL SECURITY;

--
-- Name: reimbursement_claim; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.reimbursement_claim ENABLE ROW LEVEL SECURITY;

--
-- Name: role; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.role ENABLE ROW LEVEL SECURITY;

--
-- Name: role_permission; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.role_permission ENABLE ROW LEVEL SECURITY;

--
-- Name: role role_visibility; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY role_visibility ON public.role USING ((public.cf_tenant_visible(institution_id) OR ((institution_id IS NULL) AND (current_setting('app.tenant_id'::text, true) = 'PLATFORM'::text)))) WITH CHECK ((public.cf_tenant_visible(institution_id) OR ((institution_id IS NULL) AND (current_setting('app.tenant_id'::text, true) = 'PLATFORM'::text))));


--
-- Name: route_stop; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.route_stop ENABLE ROW LEVEL SECURITY;

--
-- Name: salary_component; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.salary_component ENABLE ROW LEVEL SECURITY;

--
-- Name: salary_structure; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.salary_structure ENABLE ROW LEVEL SECURITY;

--
-- Name: salary_structure_line; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.salary_structure_line ENABLE ROW LEVEL SECURITY;

--
-- Name: section; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.section ENABLE ROW LEVEL SECURITY;

--
-- Name: shift; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.shift ENABLE ROW LEVEL SECURITY;

--
-- Name: staff_attendance; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.staff_attendance ENABLE ROW LEVEL SECURITY;

--
-- Name: student; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.student ENABLE ROW LEVEL SECURITY;

--
-- Name: student_fee; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.student_fee ENABLE ROW LEVEL SECURITY;

--
-- Name: student_guardian; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.student_guardian ENABLE ROW LEVEL SECURITY;

--
-- Name: student_photo_history; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.student_photo_history ENABLE ROW LEVEL SECURITY;

--
-- Name: study_material; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.study_material ENABLE ROW LEVEL SECURITY;

--
-- Name: subject; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.subject ENABLE ROW LEVEL SECURITY;

--
-- Name: support_case; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.support_case ENABLE ROW LEVEL SECURITY;

--
-- Name: syllabus_topic; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.syllabus_topic ENABLE ROW LEVEL SECURITY;

--
-- Name: teaching_assignment; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.teaching_assignment ENABLE ROW LEVEL SECURITY;

--
-- Name: academic_year tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.academic_year USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: activity tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.activity USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: activity_participation tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.activity_participation USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: admission_enquiry tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.admission_enquiry USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: asset tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.asset USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: assignment tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.assignment USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: assignment_submission tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.assignment_submission USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: attendance_correction tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.attendance_correction USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: attendance_correction_request tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.attendance_correction_request USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: attendance_qr_token tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.attendance_qr_token USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: attendance_record tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.attendance_record USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: attendance_session tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.attendance_session USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: audit_log tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.audit_log USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: automation_execution tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.automation_execution USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: automation_workflow tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.automation_workflow USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: automation_workflow_version tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.automation_workflow_version USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: biometric_consent tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.biometric_consent USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: biometric_template tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.biometric_template USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: budget tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.budget USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: calendar_event tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.calendar_event USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: campus tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.campus USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: channel_config tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.channel_config USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: class_group tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.class_group USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: communication_preference tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.communication_preference USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: concession tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.concession USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: department tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.department USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: designation tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.designation USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: document_object tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.document_object USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: employee tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.employee USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: employee_shift tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.employee_shift USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: enrolment tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.enrolment USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: exam tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.exam USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: exam_mark tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.exam_mark USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: exam_paper tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.exam_paper USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: exam_result tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.exam_result USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: expense_category tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.expense_category USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: expense_voucher tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.expense_voucher USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: fee_category tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.fee_category USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: fee_installment tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.fee_installment USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: fee_ledger_entry tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.fee_ledger_entry USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: fee_structure tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.fee_structure USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: geofence tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.geofence USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: grade_band tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.grade_band USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: grading_scheme tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.grading_scheme USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: guardian tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.guardian USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: holiday tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.holiday USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: hostel tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.hostel USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: hostel_allocation tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.hostel_allocation USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: hostel_room tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.hostel_room USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: institution_counter tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.institution_counter USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: integration_connection tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.integration_connection USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: integration_log tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.integration_log USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: integration_mapping tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.integration_mapping USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: job_applicant tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.job_applicant USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: job_opening tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.job_opening USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: late_fine_policy tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.late_fine_policy USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: leave_balance tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.leave_balance USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: leave_request tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.leave_request USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: leave_type tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.leave_type USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: library_book tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.library_book USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: library_issue tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.library_issue USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: lifecycle_event tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.lifecycle_event USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: login_history tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.login_history USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: maintenance_request tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.maintenance_request USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: message_template tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.message_template USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: notice tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.notice USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: notification tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.notification USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: optional_fee_subscription tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.optional_fee_subscription USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: other_income tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.other_income USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: password_reset_token tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.password_reset_token USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: payment_order tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.payment_order USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: payment_transaction tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.payment_transaction USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: payroll_run tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.payroll_run USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: payroll_settings tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.payroll_settings USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: payslip tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.payslip USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: permission_change_log tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.permission_change_log USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: program tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.program USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: receipt tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.receipt USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: reimbursement_claim tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.reimbursement_claim USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: role_permission tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.role_permission USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: route_stop tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.route_stop USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: salary_component tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.salary_component USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: salary_structure tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.salary_structure USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: salary_structure_line tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.salary_structure_line USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: section tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.section USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: shift tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.shift USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: staff_attendance tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.staff_attendance USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: student tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.student USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: student_fee tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.student_fee USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: student_guardian tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.student_guardian USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: student_photo_history tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.student_photo_history USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: study_material tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.study_material USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: subject tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.subject USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: support_case tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.support_case USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: syllabus_topic tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.syllabus_topic USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: teaching_assignment tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.teaching_assignment USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: timetable_slot tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.timetable_slot USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: transport_allocation tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.transport_allocation USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: transport_route tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.transport_route USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: user_dashboard_layout tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.user_dashboard_layout USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: user_role tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.user_role USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: user_session tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.user_session USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: vehicle tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.vehicle USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: vehicle_log tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.vehicle_log USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: vendor tenant_isolation; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_isolation ON public.vendor USING (public.cf_tenant_visible(institution_id)) WITH CHECK (public.cf_tenant_visible(institution_id));


--
-- Name: timetable_slot; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.timetable_slot ENABLE ROW LEVEL SECURITY;

--
-- Name: transport_allocation; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.transport_allocation ENABLE ROW LEVEL SECURITY;

--
-- Name: transport_route; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.transport_route ENABLE ROW LEVEL SECURITY;

--
-- Name: user_dashboard_layout; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.user_dashboard_layout ENABLE ROW LEVEL SECURITY;

--
-- Name: user_role; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.user_role ENABLE ROW LEVEL SECURITY;

--
-- Name: user_session; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.user_session ENABLE ROW LEVEL SECURITY;

--
-- Name: app_user user_visibility; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY user_visibility ON public.app_user USING ((public.cf_tenant_visible(institution_id) OR ((institution_id IS NULL) AND (current_setting('app.tenant_id'::text, true) = 'PLATFORM'::text)))) WITH CHECK ((public.cf_tenant_visible(institution_id) OR ((institution_id IS NULL) AND (current_setting('app.tenant_id'::text, true) = 'PLATFORM'::text))));


--
-- Name: vehicle; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.vehicle ENABLE ROW LEVEL SECURITY;

--
-- Name: vehicle_log; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.vehicle_log ENABLE ROW LEVEL SECURITY;

--
-- Name: vendor; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.vendor ENABLE ROW LEVEL SECURITY;

--
-- PostgreSQL database dump complete
--

\unrestrict Wd9DNkmnz0tYokv02zCUROObdzYnXW8toKthA0StRfA30d6F3X4ZF66nDbHHRO8

