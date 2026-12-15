# Data dictionary

Generated from the migrated schema by `scripts/generate-db-docs.py`: 111 tables.

Conventions: every tenant table carries `institution_id` and is protected by PostgreSQL row-level security (RLS column: enabled/forced). Money is `numeric(12,2)` in INR. Timestamps are `timestamptz` in UTC.

## Platform identity access

### `academic_year`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `name` | character varying(40) | no |  |  |
| `start_date` | date | no |  |  |
| `end_date` | date | no |  |  |
| `is_current` | boolean | no | false |  |

### `app_user`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | yes |  | institution |
| `email` | character varying(200) | no |  |  |
| `password_hash` | character varying(200) | no |  |  |
| `full_name` | character varying(200) | no |  |  |
| `phone` | character varying(30) | yes |  |  |
| `status` | character varying(20) | no | 'ACTIVE'::character varying |  |
| `failed_attempts` | integer | no | 0 |  |
| `locked_until` | timestamp with time zone | yes |  |  |
| `mfa_enabled` | boolean | no | false |  |
| `mfa_secret_enc` | text | yes |  |  |
| `must_change_password` | boolean | no | false |  |
| `last_login_at` | timestamp with time zone | yes |  |  |
| `password_changed_at` | timestamp with time zone | no | now() |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `audit_log`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | bigint | no | nextval('audit_log_id_seq'::regclass) |  |
| `institution_id` | uuid | yes |  | institution |
| `actor_user_id` | uuid | yes |  |  |
| `actor_email` | character varying(200) | yes |  |  |
| `action` | character varying(80) | no |  |  |
| `entity_type` | character varying(60) | no |  |  |
| `entity_id` | character varying(80) | yes |  |  |
| `before_state` | jsonb | yes |  |  |
| `after_state` | jsonb | yes |  |  |
| `ip_address` | character varying(64) | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `campus`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `code` | character varying(40) | no |  |  |
| `name` | character varying(200) | no |  |  |
| `address` | text | yes |  |  |
| `latitude` | numeric | yes |  |  |
| `longitude` | numeric | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `department`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `campus_id` | uuid | yes |  | campus |
| `code` | character varying(40) | no |  |  |
| `name` | character varying(150) | no |  |  |
| `head_employee_id` | uuid | yes |  | employee |

### `designation`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `name` | character varying(120) | no |  |  |
| `staff_category` | character varying(30) | no |  |  |

### `institution`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `code` | character varying(40) | no |  |  |
| `name` | character varying(200) | no |  |  |
| `legal_name` | character varying(250) | yes |  |  |
| `institution_type` | character varying(30) | no |  |  |
| `plan_id` | uuid | no |  | subscription_plan |
| `status` | character varying(20) | no | 'ACTIVE'::character varying |  |
| `address` | text | yes |  |  |
| `city` | character varying(100) | yes |  |  |
| `state` | character varying(100) | yes |  |  |
| `phone` | character varying(30) | yes |  |  |
| `email` | character varying(200) | yes |  |  |
| `website` | character varying(200) | yes |  |  |
| `logo_url` | character varying(400) | yes |  |  |
| `brand_color` | character varying(9) | no | '#762D45'::character varying |  |
| `timezone` | character varying(60) | no | 'Asia/Kolkata'::character varying |  |
| `currency` | character(3) | no | 'INR'::bpchar |  |
| `settings` | jsonb | no | '{}'::jsonb |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `institution_counter`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `institution_id` (PK) | uuid | no |  | institution |
| `counter_key` (PK) | character varying(40) | no |  |  |
| `current_value` | bigint | no | 0 |  |

### `login_history`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | bigint | no | nextval('login_history_id_seq'::regclass |  |
| `institution_id` | uuid | yes |  | institution |
| `user_id` | uuid | yes |  | app_user |
| `email` | character varying(200) | no |  |  |
| `success` | boolean | no |  |  |
| `reason` | character varying(60) | yes |  |  |
| `ip_address` | character varying(64) | yes |  |  |
| `user_agent` | character varying(300) | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `password_reset_token`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | yes |  | institution |
| `user_id` | uuid | no |  | app_user |
| `token_hash` | character varying(128) | no |  |  |
| `expires_at` | timestamp with time zone | no |  |  |
| `used_at` | timestamp with time zone | yes |  |  |

### `permission`

RLS: false/false

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `code` (PK) | character varying(60) | no |  |  |
| `module` | character varying(40) | no |  |  |
| `action` | character varying(40) | no |  |  |
| `description` | character varying(250) | no |  |  |
| `sensitive` | boolean | no | false |  |
| `financial` | boolean | no | false |  |

### `permission_change_log`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | bigint | no | nextval('permission_change_log_id_seq':: |  |
| `institution_id` | uuid | yes |  | institution |
| `role_id` | uuid | no |  | role |
| `permission_code` | character varying(60) | no |  |  |
| `old_scope` | character varying(20) | yes |  |  |
| `new_scope` | character varying(20) | yes |  |  |
| `changed_by` | uuid | yes |  | app_user |
| `changed_at` | timestamp with time zone | no | now() |  |

### `role`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | yes |  | institution |
| `code` | character varying(60) | no |  |  |
| `name` | character varying(120) | no |  |  |
| `description` | character varying(300) | yes |  |  |
| `portal` | character varying(30) | no | 'ADMIN'::character varying |  |
| `is_system` | boolean | no | false |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `role_permission`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `role_id` (PK) | uuid | no |  | role |
| `permission_code` (PK) | character varying(60) | no |  | permission |
| `institution_id` | uuid | yes |  | institution |
| `scope` | character varying(20) | no | 'ALL'::character varying |  |

### `subscription_plan`

RLS: false/false

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `code` | character varying(40) | no |  |  |
| `name` | character varying(120) | no |  |  |
| `max_students` | integer | no |  |  |
| `max_employees` | integer | no |  |  |
| `max_campuses` | integer | no | 1 |  |
| `monthly_price` | numeric | no | 0 |  |
| `features` | jsonb | no | '[]'::jsonb |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `user_dashboard_layout`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `user_id` (PK) | uuid | no |  | app_user |
| `institution_id` | uuid | yes |  | institution |
| `widgets` | jsonb | no |  |  |
| `updated_at` | timestamp with time zone | no | now() |  |

### `user_role`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `user_id` | uuid | no |  | app_user |
| `role_id` | uuid | no |  | role |
| `institution_id` | uuid | yes |  | institution |
| `campus_id` | uuid | yes |  | campus |
| `valid_from` | timestamp with time zone | no | now() |  |
| `valid_until` | timestamp with time zone | yes |  |  |
| `granted_by` | uuid | yes |  | app_user |
| `created_at` | timestamp with time zone | no | now() |  |

### `user_session`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | yes |  | institution |
| `user_id` | uuid | no |  | app_user |
| `refresh_token_hash` | character varying(128) | no |  |  |
| `ip_address` | character varying(64) | yes |  |  |
| `user_agent` | character varying(300) | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |
| `last_used_at` | timestamp with time zone | no | now() |  |
| `expires_at` | timestamp with time zone | no |  |  |
| `revoked_at` | timestamp with time zone | yes |  |  |

## Academic students admissions

### `admission_enquiry`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `campus_id` | uuid | yes |  | campus |
| `program_id` | uuid | yes |  | program |
| `student_name` | character varying(200) | no |  |  |
| `guardian_name` | character varying(200) | yes |  |  |
| `phone` | character varying(30) | no |  |  |
| `email` | character varying(200) | yes |  |  |
| `source` | character varying(40) | no | 'WALK_IN'::character varying |  |
| `stage` | character varying(20) | no | 'NEW'::character varying |  |
| `assigned_to` | uuid | yes |  | app_user |
| `notes` | text | yes |  |  |
| `external_ref` | character varying(120) | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |
| `updated_at` | timestamp with time zone | no | now() |  |

### `class_group`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `program_id` | uuid | no |  | program |
| `name` | character varying(120) | no |  |  |
| `sequence` | integer | no | 0 |  |

### `document_object`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `owner_type` | character varying(40) | no |  |  |
| `owner_id` | uuid | no |  |  |
| `doc_type` | character varying(60) | no |  |  |
| `object_key` | character varying(300) | no |  |  |
| `file_name` | character varying(250) | no |  |  |
| `content_type` | character varying(120) | no |  |  |
| `size_bytes` | bigint | no |  |  |
| `sha256` | character(64) | no |  |  |
| `uploaded_by` | uuid | yes |  | app_user |
| `created_at` | timestamp with time zone | no | now() |  |

### `enrolment`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `student_id` | uuid | no |  | student |
| `section_id` | uuid | no |  | section |
| `academic_year_id` | uuid | no |  | academic_year |
| `roll_no` | integer | yes |  |  |
| `status` | character varying(20) | no | 'ACTIVE'::character varying |  |
| `start_date` | date | no | CURRENT_DATE |  |
| `end_date` | date | yes |  |  |

### `guardian`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `full_name` | character varying(200) | no |  |  |
| `relation` | character varying(30) | no |  |  |
| `email` | character varying(200) | yes |  |  |
| `phone` | character varying(30) | no |  |  |
| `occupation` | character varying(120) | yes |  |  |
| `user_id` | uuid | yes |  | app_user |
| `consent_email` | boolean | no | true |  |
| `consent_sms` | boolean | no | false |  |
| `consent_whatsapp` | boolean | no | false |  |
| `data_consent_at` | timestamp with time zone | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `lifecycle_event`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | bigint | no | nextval('lifecycle_event_id_seq'::regcla |  |
| `institution_id` | uuid | no |  | institution |
| `student_id` | uuid | no |  | student |
| `from_status` | character varying(20) | yes |  |  |
| `to_status` | character varying(20) | no |  |  |
| `reason` | character varying(300) | yes |  |  |
| `certificate_no` | character varying(60) | yes |  |  |
| `actor_user_id` | uuid | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `program`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `department_id` | uuid | yes |  | department |
| `code` | character varying(40) | no |  |  |
| `name` | character varying(200) | no |  |  |
| `level` | character varying(20) | no |  |  |
| `duration_terms` | integer | no | 1 |  |

### `section`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `campus_id` | uuid | no |  | campus |
| `class_group_id` | uuid | no |  | class_group |
| `academic_year_id` | uuid | no |  | academic_year |
| `name` | character varying(40) | no |  |  |
| `capacity` | integer | no | 40 |  |
| `room` | character varying(40) | yes |  |  |
| `class_teacher_employee_id` | uuid | yes |  | employee |

### `student`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `campus_id` | uuid | no |  | campus |
| `admission_no` | character varying(40) | no |  |  |
| `student_code` | character varying(40) | no |  |  |
| `first_name` | character varying(100) | no |  |  |
| `last_name` | character varying(100) | no |  |  |
| `date_of_birth` | date | no |  |  |
| `gender` | character varying(12) | no |  |  |
| `email` | character varying(200) | yes |  |  |
| `phone` | character varying(30) | yes |  |  |
| `address` | text | yes |  |  |
| `city` | character varying(100) | yes |  |  |
| `blood_group` | character varying(5) | yes |  |  |
| `house` | character varying(40) | yes |  |  |
| `photo_key` | character varying(300) | yes |  |  |
| `medical_info_enc` | text | yes |  |  |
| `previous_school` | character varying(200) | yes |  |  |
| `lifecycle_status` | character varying(20) | no | 'ENROLLED'::character varying |  |
| `admission_date` | date | no | CURRENT_DATE |  |
| `is_hosteller` | boolean | no | false |  |
| `uses_transport` | boolean | no | false |  |
| `user_id` | uuid | yes |  | app_user |
| `is_sample` | boolean | no | false |  |
| `created_at` | timestamp with time zone | no | now() |  |
| `updated_at` | timestamp with time zone | no | now() |  |

### `student_guardian`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `student_id` (PK) | uuid | no |  | student |
| `guardian_id` (PK) | uuid | no |  | guardian |
| `institution_id` | uuid | no |  | institution |
| `is_primary` | boolean | no | false |  |
| `is_emergency_contact` | boolean | no | true |  |
| `can_pickup` | boolean | no | true |  |

### `student_photo_history`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `student_id` | uuid | no |  | student |
| `object_key` | character varying(300) | no |  |  |
| `uploaded_by` | uuid | yes |  | app_user |
| `replaced_at` | timestamp with time zone | no | now() |  |

### `subject`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `code` | character varying(40) | no |  |  |
| `name` | character varying(150) | no |  |  |
| `subject_type` | character varying(20) | no | 'THEORY'::character varying |  |

## Hrms core

### `attendance_correction_request`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `employee_id` | uuid | no |  | employee |
| `work_date` | date | no |  |  |
| `requested_status` | character varying(20) | no |  |  |
| `reason` | character varying(300) | no |  |  |
| `status` | character varying(20) | no | 'PENDING'::character varying |  |
| `decided_by` | uuid | yes |  | app_user |
| `created_at` | timestamp with time zone | no | now() |  |

### `attendance_qr_token`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `campus_id` | uuid | no |  | campus |
| `token_hash` | character varying(128) | no |  |  |
| `valid_from` | timestamp with time zone | no |  |  |
| `valid_until` | timestamp with time zone | no |  |  |
| `created_by` | uuid | yes |  | app_user |

### `biometric_consent`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `subject_type` | character varying(20) | no |  |  |
| `subject_id` | uuid | no |  |  |
| `consent_by` | character varying(20) | no |  |  |
| `policy_version` | character varying(20) | no |  |  |
| `consented_at` | timestamp with time zone | no | now() |  |
| `withdrawn_at` | timestamp with time zone | yes |  |  |
| `retention_until` | date | no |  |  |

### `biometric_template`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `consent_id` | uuid | no |  | biometric_consent |
| `provider` | character varying(40) | no |  |  |
| `template_enc` | text | no |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `employee`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `campus_id` | uuid | no |  | campus |
| `employee_code` | character varying(40) | no |  |  |
| `first_name` | character varying(100) | no |  |  |
| `last_name` | character varying(100) | no |  |  |
| `email` | character varying(200) | yes |  |  |
| `phone` | character varying(30) | yes |  |  |
| `date_of_birth` | date | yes |  |  |
| `gender` | character varying(12) | yes |  |  |
| `staff_category` | character varying(30) | no |  |  |
| `department_id` | uuid | yes |  | department |
| `designation_id` | uuid | yes |  | designation |
| `reporting_manager_id` | uuid | yes |  | employee |
| `employment_type` | character varying(20) | no | 'PERMANENT'::character varying |  |
| `joining_date` | date | no |  |  |
| `exit_date` | date | yes |  |  |
| `status` | character varying(20) | no | 'ACTIVE'::character varying |  |
| `work_location` | character varying(120) | yes |  |  |
| `photo_key` | character varying(300) | yes |  |  |
| `bank_account_enc` | text | yes |  |  |
| `bank_ifsc` | character varying(15) | yes |  |  |
| `pan_masked` | character varying(12) | yes |  |  |
| `emergency_contact_name` | character varying(200) | yes |  |  |
| `emergency_contact_phone` | character varying(30) | yes |  |  |
| `user_id` | uuid | yes |  | app_user |
| `is_sample` | boolean | no | false |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `employee_shift`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `employee_id` | uuid | no |  | employee |
| `shift_id` | uuid | no |  | shift |
| `effective_from` | date | no |  |  |
| `effective_to` | date | yes |  |  |

### `geofence`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `campus_id` | uuid | no |  | campus |
| `name` | character varying(120) | no |  |  |
| `latitude` | numeric | no |  |  |
| `longitude` | numeric | no |  |  |
| `radius_m` | integer | no |  |  |
| `active` | boolean | no | true |  |

### `holiday`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `holiday_date` | date | no |  |  |
| `name` | character varying(150) | no |  |  |

### `job_applicant`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `job_opening_id` | uuid | no |  | job_opening |
| `full_name` | character varying(200) | no |  |  |
| `email` | character varying(200) | yes |  |  |
| `phone` | character varying(30) | yes |  |  |
| `stage` | character varying(20) | no | 'APPLIED'::character varying |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `job_opening`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `department_id` | uuid | yes |  | department |
| `designation_id` | uuid | yes |  | designation |
| `title` | character varying(200) | no |  |  |
| `positions` | integer | no | 1 |  |
| `status` | character varying(20) | no | 'OPEN'::character varying |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `leave_balance`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `employee_id` | uuid | no |  | employee |
| `leave_type_id` | uuid | no |  | leave_type |
| `year` | integer | no |  |  |
| `allocated` | numeric | no |  |  |
| `used` | numeric | no | 0 |  |

### `leave_request`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `employee_id` | uuid | no |  | employee |
| `leave_type_id` | uuid | no |  | leave_type |
| `from_date` | date | no |  |  |
| `to_date` | date | no |  |  |
| `days` | numeric | no |  |  |
| `half_day` | boolean | no | false |  |
| `reason` | character varying(500) | no |  |  |
| `status` | character varying(20) | no | 'PENDING'::character varying |  |
| `approver_employee_id` | uuid | yes |  | employee |
| `decided_by` | uuid | yes |  | app_user |
| `decided_at` | timestamp with time zone | yes |  |  |
| `decision_note` | character varying(300) | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `leave_type`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `code` | character varying(20) | no |  |  |
| `name` | character varying(80) | no |  |  |
| `annual_quota` | numeric | no |  |  |
| `paid` | boolean | no | true |  |
| `carry_forward` | boolean | no | false |  |

### `shift`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `name` | character varying(80) | no |  |  |
| `start_time` | time without time zone | no |  |  |
| `end_time` | time without time zone | no |  |  |
| `grace_minutes` | integer | no | 10 |  |
| `break_minutes` | integer | no | 30 |  |
| `half_day_minutes` | integer | no | 240 |  |
| `weekly_offs` | character varying(30) | no | 'SUN'::character varying |  |

### `staff_attendance`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `employee_id` | uuid | no |  | employee |
| `work_date` | date | no |  |  |
| `check_in_at` | timestamp with time zone | yes |  |  |
| `check_out_at` | timestamp with time zone | yes |  |  |
| `method` | character varying(20) | no |  |  |
| `check_in_lat` | numeric | yes |  |  |
| `check_in_lng` | numeric | yes |  |  |
| `distance_m` | integer | yes |  |  |
| `status` | character varying(20) | no |  |  |
| `late_minutes` | integer | no | 0 |  |
| `early_exit_minutes` | integer | no | 0 |  |
| `overtime_minutes` | integer | no | 0 |  |
| `break_minutes` | integer | no | 0 |  |
| `approval_status` | character varying(20) | no | 'AUTO'::character varying |  |
| `approved_by` | uuid | yes |  | app_user |
| `remarks` | character varying(300) | yes |  |  |

### `teaching_assignment`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `employee_id` | uuid | no |  | employee |
| `section_id` | uuid | no |  | section |
| `subject_id` | uuid | no |  | subject |

### `timetable_slot`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `section_id` | uuid | no |  | section |
| `subject_id` | uuid | no |  | subject |
| `employee_id` | uuid | no |  | employee |
| `day_of_week` | smallint | no |  |  |
| `period_no` | smallint | no |  |  |
| `start_time` | time without time zone | no |  |  |
| `end_time` | time without time zone | no |  |  |
| `room` | character varying(40) | yes |  |  |

## Attendance learning exams

### `assignment`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `section_id` | uuid | no |  | section |
| `subject_id` | uuid | no |  | subject |
| `employee_id` | uuid | no |  | employee |
| `title` | character varying(250) | no |  |  |
| `instructions` | text | no |  |  |
| `max_marks` | numeric | no |  |  |
| `due_at` | timestamp with time zone | no |  |  |
| `allow_late` | boolean | no | true |  |
| `rubric` | jsonb | no | '[]'::jsonb |  |
| `attachment_document_id` | uuid | yes |  | document_object |
| `status` | character varying(20) | no | 'PUBLISHED'::character varying |  |
| `results_published` | boolean | no | false |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `assignment_submission`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `assignment_id` | uuid | no |  | assignment |
| `student_id` | uuid | no |  | student |
| `submitted_at` | timestamp with time zone | no | now() |  |
| `text_answer` | text | yes |  |  |
| `document_id` | uuid | yes |  | document_object |
| `is_late` | boolean | no | false |  |
| `status` | character varying(30) | no | 'SUBMITTED'::character varying |  |
| `marks` | numeric | yes |  |  |
| `feedback` | text | yes |  |  |
| `evaluated_by` | uuid | yes |  | app_user |
| `evaluated_at` | timestamp with time zone | yes |  |  |

### `attendance_correction`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | bigint | no | nextval('attendance_correction_id_seq':: |  |
| `institution_id` | uuid | no |  | institution |
| `record_id` | uuid | no |  | attendance_record |
| `old_status` | character varying(10) | no |  |  |
| `new_status` | character varying(10) | no |  |  |
| `reason` | character varying(300) | no |  |  |
| `corrected_by` | uuid | no |  | app_user |
| `corrected_at` | timestamp with time zone | no | now() |  |

### `attendance_record`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `session_id` | uuid | no |  | attendance_session |
| `student_id` | uuid | no |  | student |
| `status` | character varying(10) | no |  |  |
| `remark` | character varying(200) | yes |  |  |

### `attendance_session`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `section_id` | uuid | no |  | section |
| `subject_id` | uuid | yes |  | subject |
| `timetable_slot_id` | uuid | yes |  | timetable_slot |
| `session_date` | date | no |  |  |
| `period_no` | smallint | no | 0 |  |
| `taken_by_employee_id` | uuid | yes |  | employee |
| `status` | character varying(20) | no | 'SUBMITTED'::character varying |  |
| `submitted_at` | timestamp with time zone | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `exam`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `academic_year_id` | uuid | no |  | academic_year |
| `class_group_id` | uuid | no |  | class_group |
| `grading_scheme_id` | uuid | no |  | grading_scheme |
| `name` | character varying(150) | no |  |  |
| `exam_type` | character varying(20) | no | 'TERM'::character varying |  |
| `start_date` | date | no |  |  |
| `end_date` | date | no |  |  |
| `status` | character varying(20) | no | 'SCHEDULED'::character varying |  |
| `published_at` | timestamp with time zone | yes |  |  |
| `published_by` | uuid | yes |  | app_user |

### `exam_mark`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `exam_paper_id` | uuid | no |  | exam_paper |
| `student_id` | uuid | no |  | student |
| `marks_obtained` | numeric | yes |  |  |
| `is_absent` | boolean | no | false |  |
| `remarks` | character varying(200) | yes |  |  |
| `status` | character varying(20) | no | 'DRAFT'::character varying |  |
| `entered_by` | uuid | yes |  | app_user |
| `updated_at` | timestamp with time zone | no | now() |  |

### `exam_paper`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `exam_id` | uuid | no |  | exam |
| `subject_id` | uuid | no |  | subject |
| `exam_date` | date | no |  |  |
| `start_time` | time without time zone | no |  |  |
| `duration_minutes` | integer | no |  |  |
| `max_marks` | numeric | no |  |  |
| `pass_marks` | numeric | no |  |  |
| `component` | character varying(20) | no | 'THEORY'::character varying |  |
| `room` | character varying(40) | yes |  |  |
| `invigilator_employee_id` | uuid | yes |  | employee |

### `exam_result`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `exam_id` | uuid | no |  | exam |
| `student_id` | uuid | no |  | student |
| `section_id` | uuid | no |  | section |
| `total_obtained` | numeric | no |  |  |
| `total_max` | numeric | no |  |  |
| `percentage` | numeric | no |  |  |
| `grade` | character varying(5) | no |  |  |
| `grade_point` | numeric | yes |  |  |
| `result_status` | character varying(10) | no |  |  |
| `section_rank` | integer | yes |  |  |
| `published_at` | timestamp with time zone | no | now() |  |

### `grade_band`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `grading_scheme_id` | uuid | no |  | grading_scheme |
| `min_percent` | numeric | no |  |  |
| `max_percent` | numeric | no |  |  |
| `grade` | character varying(5) | no |  |  |
| `grade_point` | numeric | yes |  |  |

### `grading_scheme`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `name` | character varying(120) | no |  |  |
| `scheme_type` | character varying(20) | no |  |  |
| `max_grade_point` | numeric | yes |  |  |

### `study_material`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `section_id` | uuid | no |  | section |
| `subject_id` | uuid | no |  | subject |
| `title` | character varying(250) | no |  |  |
| `description` | text | yes |  |  |
| `material_type` | character varying(20) | no |  |  |
| `document_id` | uuid | yes |  | document_object |
| `external_url` | character varying(500) | yes |  |  |
| `target_student_ids` | ARRAY | yes |  |  |
| `uploaded_by` | uuid | yes |  | app_user |
| `published_at` | timestamp with time zone | no | now() |  |

### `syllabus_topic`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `section_id` | uuid | no |  | section |
| `subject_id` | uuid | no |  | subject |
| `unit_no` | integer | no |  |  |
| `chapter` | character varying(200) | no |  |  |
| `topic` | character varying(250) | no |  |  |
| `session_type` | character varying(20) | no | 'LECTURE'::character varying |  |
| `planned_date` | date | yes |  |  |
| `completed_date` | date | yes |  |  |
| `status` | character varying(20) | no | 'PENDING'::character varying |  |
| `objectives` | text | yes |  |  |
| `updated_by` | uuid | yes |  | app_user |

## Fees payments

### `concession`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `student_id` | uuid | no |  | student |
| `fee_category_id` | uuid | yes |  | fee_category |
| `concession_type` | character varying(20) | no |  |  |
| `percent` | numeric | no | 0 |  |
| `reason` | character varying(300) | no |  |  |
| `status` | character varying(20) | no | 'PENDING'::character varying |  |
| `requested_by` | uuid | yes |  | app_user |
| `approved_by` | uuid | yes |  | app_user |
| `created_at` | timestamp with time zone | no | now() |  |

### `fee_category`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `code` | character varying(40) | no |  |  |
| `name` | character varying(120) | no |  |  |
| `income_head` | character varying(40) | no | 'ACADEMIC'::character varying |  |

### `fee_installment`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `fee_structure_id` | uuid | no |  | fee_structure |
| `label` | character varying(80) | no |  |  |
| `due_date` | date | no |  |  |
| `percent` | numeric | no |  |  |

### `fee_ledger_entry`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | bigint | no | nextval('fee_ledger_entry_id_seq'::regcl |  |
| `institution_id` | uuid | no |  | institution |
| `student_id` | uuid | no |  | student |
| `student_fee_id` | uuid | yes |  | student_fee |
| `entry_type` | character varying(20) | no |  |  |
| `debit` | numeric | no | 0 |  |
| `credit` | numeric | no | 0 |  |
| `narration` | character varying(300) | no |  |  |
| `reference` | character varying(120) | yes |  |  |
| `reverses_entry_id` | bigint | yes |  | fee_ledger_entry |
| `created_by` | uuid | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `fee_structure`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `academic_year_id` | uuid | no |  | academic_year |
| `fee_category_id` | uuid | no |  | fee_category |
| `name` | character varying(200) | no |  |  |
| `program_id` | uuid | yes |  | program |
| `class_group_id` | uuid | yes |  | class_group |
| `applicability` | character varying(20) | no | 'ALL'::character varying |  |
| `amount` | numeric | no |  |  |
| `late_fine_policy_id` | uuid | yes |  | late_fine_policy |
| `active` | boolean | no | true |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `late_fine_policy`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `name` | character varying(120) | no |  |  |
| `fine_type` | character varying(20) | no |  |  |
| `amount` | numeric | no | 0 |  |
| `percent` | numeric | no | 0 |  |
| `grace_days` | integer | no | 0 |  |
| `max_amount` | numeric | yes |  |  |

### `optional_fee_subscription`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `student_id` (PK) | uuid | no |  | student |
| `fee_structure_id` (PK) | uuid | no |  | fee_structure |
| `institution_id` | uuid | no |  | institution |

### `payment_order`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `student_id` | uuid | no |  | student |
| `order_ref` | character varying(40) | no |  |  |
| `provider` | character varying(20) | no |  |  |
| `provider_order_id` | character varying(80) | no |  |  |
| `amount` | numeric | no |  |  |
| `currency` | character(3) | no | 'INR'::bpchar |  |
| `method_hint` | character varying(30) | yes |  |  |
| `status` | character varying(20) | no | 'CREATED'::character varying |  |
| `allocations` | jsonb | no |  |  |
| `upi_payload` | text | yes |  |  |
| `expires_at` | timestamp with time zone | no |  |  |
| `created_by` | uuid | yes |  | app_user |
| `created_at` | timestamp with time zone | no | now() |  |
| `paid_at` | timestamp with time zone | yes |  |  |
| `failure_reason` | character varying(300) | yes |  |  |

### `payment_transaction`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `payment_order_id` | uuid | no |  | payment_order |
| `provider_payment_id` | character varying(80) | no |  |  |
| `amount` | numeric | no |  |  |
| `method` | character varying(30) | yes |  |  |
| `status` | character varying(20) | no |  |  |
| `verified_via` | character varying(20) | no |  |  |
| `raw_payload` | jsonb | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `payment_webhook_event`

RLS: false/false

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `provider` | character varying(20) | no |  |  |
| `event_id` | character varying(120) | no |  |  |
| `event_type` | character varying(60) | yes |  |  |
| `signature_valid` | boolean | no |  |  |
| `payload` | jsonb | no |  |  |
| `processing_result` | character varying(300) | yes |  |  |
| `received_at` | timestamp with time zone | no | now() |  |
| `processed_at` | timestamp with time zone | yes |  |  |

### `receipt`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `receipt_no` | character varying(40) | no |  |  |
| `payment_transaction_id` | uuid | yes |  | payment_transaction |
| `student_id` | uuid | no |  | student |
| `amount` | numeric | no |  |  |
| `payment_method` | character varying(30) | no |  |  |
| `items` | jsonb | no |  |  |
| `issued_at` | timestamp with time zone | no | now() |  |
| `issued_by` | uuid | yes |  |  |

### `student_fee`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `student_id` | uuid | no |  | student |
| `fee_structure_id` | uuid | no |  | fee_structure |
| `fee_installment_id` | uuid | no |  | fee_installment |
| `academic_year_id` | uuid | no |  | academic_year |
| `description` | character varying(250) | no |  |  |
| `due_date` | date | no |  |  |
| `amount` | numeric | no |  |  |
| `concession_amount` | numeric | no | 0 |  |
| `fine_amount` | numeric | no | 0 |  |
| `fine_waived` | numeric | no | 0 |  |
| `paid_amount` | numeric | no | 0 |  |
| `status` | character varying(20) | no | 'DUE'::character varying |  |
| `fine_calculated_on` | date | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

## Finance payroll

### `budget`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `academic_year_id` | uuid | no |  | academic_year |
| `expense_category_id` | uuid | no |  | expense_category |
| `department_id` | uuid | yes |  | department |
| `amount` | numeric | no |  |  |

### `expense_category`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `code` | character varying(40) | no |  |  |
| `name` | character varying(120) | no |  |  |

### `expense_voucher`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `voucher_no` | character varying(40) | no |  |  |
| `expense_category_id` | uuid | no |  | expense_category |
| `department_id` | uuid | yes |  | department |
| `vendor_id` | uuid | yes |  | vendor |
| `description` | character varying(400) | no |  |  |
| `bill_no` | character varying(60) | yes |  |  |
| `amount` | numeric | no |  |  |
| `expense_date` | date | no |  |  |
| `payment_mode` | character varying(20) | no | 'BANK_TRANSFER'::character varying |  |
| `status` | character varying(20) | no | 'SUBMITTED'::character varying |  |
| `attachment_document_id` | uuid | yes |  | document_object |
| `submitted_by` | uuid | no |  | app_user |
| `approved_by` | uuid | yes |  | app_user |
| `approved_at` | timestamp with time zone | yes |  |  |
| `decision_note` | character varying(300) | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `other_income`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `income_head` | character varying(40) | no |  |  |
| `description` | character varying(300) | no |  |  |
| `amount` | numeric | no |  |  |
| `income_date` | date | no |  |  |
| `created_by` | uuid | yes |  | app_user |

### `payroll_run`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `period_year` | integer | no |  |  |
| `period_month` | integer | no |  |  |
| `status` | character varying(20) | no | 'DRAFT'::character varying |  |
| `working_days` | integer | no | 0 |  |
| `employee_count` | integer | no | 0 |  |
| `total_gross` | numeric | no | 0 |  |
| `total_deductions` | numeric | no | 0 |  |
| `total_net` | numeric | no | 0 |  |
| `created_by` | uuid | yes |  | app_user |
| `calculated_at` | timestamp with time zone | yes |  |  |
| `submitted_by` | uuid | yes |  | app_user |
| `submitted_at` | timestamp with time zone | yes |  |  |
| `approved_by` | uuid | yes |  | app_user |
| `approved_at` | timestamp with time zone | yes |  |  |
| `locked_at` | timestamp with time zone | yes |  |  |
| `notes` | character varying(300) | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `payroll_settings`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `institution_id` (PK) | uuid | no |  | institution |
| `pf_rate_percent` | numeric | no | 12 |  |
| `pf_wage_ceiling` | numeric | no | 15000 |  |
| `esi_rate_percent` | numeric | no | 0.75 |  |
| `esi_gross_ceiling` | numeric | no | 21000 |  |
| `professional_tax_slabs` | jsonb | no | '[{"upTo": 10000, "amount": 0}, {"upTo": |  |
| `approval_levels` | integer | no | 1 |  |

### `payslip`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `payroll_run_id` | uuid | no |  | payroll_run |
| `employee_id` | uuid | no |  | employee |
| `working_days` | integer | no |  |  |
| `payable_days` | numeric | no |  |  |
| `lop_days` | numeric | no |  |  |
| `overtime_hours` | numeric | no | 0 |  |
| `gross` | numeric | no |  |  |
| `total_deductions` | numeric | no |  |  |
| `net_pay` | numeric | no |  |  |
| `lines` | jsonb | no |  |  |
| `bank_account_masked` | character varying(30) | yes |  |  |

### `reimbursement_claim`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `employee_id` | uuid | no |  | employee |
| `category` | character varying(60) | no |  |  |
| `description` | character varying(300) | no |  |  |
| `amount` | numeric | no |  |  |
| `claim_date` | date | no |  |  |
| `status` | character varying(20) | no | 'PENDING'::character varying |  |
| `approved_by` | uuid | yes |  | app_user |
| `payroll_run_id` | uuid | yes |  | payroll_run |
| `created_at` | timestamp with time zone | no | now() |  |

### `salary_component`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `code` | character varying(30) | no |  |  |
| `name` | character varying(120) | no |  |  |
| `kind` | character varying(12) | no |  |  |
| `calc_type` | character varying(30) | no |  |  |
| `default_value` | numeric | no | 0 |  |
| `prorated` | boolean | no | true |  |
| `statutory` | boolean | no | false |  |
| `sequence` | integer | no | 100 |  |

### `salary_structure`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `employee_id` | uuid | no |  | employee |
| `effective_from` | date | no |  |  |
| `monthly_basic` | numeric | no |  |  |
| `overtime_hourly_rate` | numeric | no | 0 |  |

### `salary_structure_line`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `salary_structure_id` (PK) | uuid | no |  | salary_structure |
| `salary_component_id` (PK) | uuid | no |  | salary_component |
| `institution_id` | uuid | no |  | institution |
| `value` | numeric | no |  |  |

### `vendor`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `name` | character varying(200) | no |  |  |
| `gstin` | character varying(20) | yes |  |  |
| `phone` | character varying(30) | yes |  |  |
| `email` | character varying(200) | yes |  |  |
| `service_type` | character varying(80) | yes |  |  |

## Communication automation

### `automation_execution`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | bigint | no | nextval('automation_execution_id_seq'::r |  |
| `institution_id` | uuid | no |  | institution |
| `workflow_id` | uuid | no |  | automation_workflow |
| `workflow_version` | integer | no |  |  |
| `event_key` | character varying(200) | no |  |  |
| `status` | character varying(20) | no |  |  |
| `detail` | character varying(500) | yes |  |  |
| `notifications_created` | integer | no | 0 |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `automation_workflow`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `code` | character varying(60) | no |  |  |
| `name` | character varying(200) | no |  |  |
| `description` | character varying(500) | yes |  |  |
| `trigger_type` | character varying(50) | no |  |  |
| `trigger_config` | jsonb | no | '{}'::jsonb |  |
| `conditions` | jsonb | no | '[]'::jsonb |  |
| `actions` | jsonb | no | '[]'::jsonb |  |
| `enabled` | boolean | no | false |  |
| `paused_until` | timestamp with time zone | yes |  |  |
| `version` | integer | no | 1 |  |
| `created_by` | uuid | yes |  | app_user |
| `updated_by` | uuid | yes |  | app_user |
| `updated_at` | timestamp with time zone | no | now() |  |

### `automation_workflow_version`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | bigint | no | nextval('automation_workflow_version_id_ |  |
| `institution_id` | uuid | no |  | institution |
| `workflow_id` | uuid | no |  | automation_workflow |
| `version` | integer | no |  |  |
| `snapshot` | jsonb | no |  |  |
| `changed_by` | uuid | yes |  | app_user |
| `changed_at` | timestamp with time zone | no | now() |  |

### `calendar_event`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `title` | character varying(250) | no |  |  |
| `location` | character varying(200) | yes |  |  |
| `starts_at` | timestamp with time zone | no |  |  |
| `audience` | character varying(20) | no | 'ALL'::character varying |  |

### `channel_config`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `channel` | character varying(20) | no |  |  |
| `provider` | character varying(40) | no |  |  |
| `enabled` | boolean | no | false |  |
| `sandbox` | boolean | no | true |  |
| `sender_id` | character varying(120) | yes |  |  |
| `secret_ref` | character varying(120) | yes |  |  |
| `quiet_hours_start` | time without time zone | yes |  |  |
| `quiet_hours_end` | time without time zone | yes |  |  |

### `communication_preference`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `user_id` | uuid | no |  | app_user |
| `channel` | character varying(20) | no |  |  |
| `opted_in` | boolean | no |  |  |
| `updated_at` | timestamp with time zone | no | now() |  |

### `message_template`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `code` | character varying(60) | no |  |  |
| `name` | character varying(150) | no |  |  |
| `channel` | character varying(20) | no |  |  |
| `subject` | character varying(250) | yes |  |  |
| `body` | text | no |  |  |
| `version` | integer | no | 1 |  |
| `updated_at` | timestamp with time zone | no | now() |  |

### `notice`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `title` | character varying(250) | no |  |  |
| `body` | text | no |  |  |
| `audience` | character varying(20) | no | 'ALL'::character varying |  |
| `published_at` | timestamp with time zone | no | now() |  |
| `created_by` | uuid | yes |  | app_user |

### `notification`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `channel` | character varying(20) | no |  |  |
| `recipient_user_id` | uuid | yes |  | app_user |
| `recipient_name` | character varying(200) | yes |  |  |
| `recipient_address` | character varying(200) | yes |  |  |
| `subject` | character varying(250) | yes |  |  |
| `body` | text | no |  |  |
| `category` | character varying(40) | no | 'GENERAL'::character varying |  |
| `status` | character varying(20) | no | 'QUEUED'::character varying |  |
| `attempts` | integer | no | 0 |  |
| `next_attempt_at` | timestamp with time zone | no | now() |  |
| `last_error` | character varying(500) | yes |  |  |
| `provider_message_id` | character varying(120) | yes |  |  |
| `dedupe_key` | character varying(250) | no |  |  |
| `workflow_id` | uuid | yes |  | automation_workflow |
| `created_at` | timestamp with time zone | no | now() |  |
| `sent_at` | timestamp with time zone | yes |  |  |
| `read_at` | timestamp with time zone | yes |  |  |

## Campus operations

### `activity`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `name` | character varying(150) | no |  |  |
| `category` | character varying(20) | no |  |  |
| `coordinator_employee_id` | uuid | yes |  | employee |
| `fee_amount` | numeric | no | 0 |  |

### `activity_participation`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `activity_id` (PK) | uuid | no |  | activity |
| `student_id` (PK) | uuid | no |  | student |
| `institution_id` | uuid | no |  | institution |
| `achievement` | character varying(200) | yes |  |  |

### `asset`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `tag` | character varying(40) | no |  |  |
| `name` | character varying(200) | no |  |  |
| `category` | character varying(60) | no |  |  |
| `location` | character varying(120) | yes |  |  |
| `status` | character varying(20) | no | 'IN_USE'::character varying |  |

### `hostel`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `campus_id` | uuid | no |  | campus |
| `name` | character varying(120) | no |  |  |
| `gender_policy` | character varying(10) | no | 'MIXED'::character varying |  |
| `warden_employee_id` | uuid | yes |  | employee |

### `hostel_allocation`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `room_id` | uuid | no |  | hostel_room |
| `student_id` | uuid | no |  | student |
| `bed_label` | character varying(10) | no |  |  |
| `meal_plan` | character varying(20) | no | 'VEG'::character varying |  |
| `check_in_date` | date | no |  |  |
| `check_out_date` | date | yes |  |  |
| `status` | character varying(20) | no | 'ACTIVE'::character varying |  |

### `hostel_room`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `hostel_id` | uuid | no |  | hostel |
| `room_no` | character varying(20) | no |  |  |
| `floor` | integer | no | 0 |  |
| `capacity` | integer | no |  |  |
| `room_type` | character varying(30) | no | 'TWO_SHARING'::character varying |  |

### `integration_connection`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `provider` | character varying(30) | no |  |  |
| `category` | character varying(20) | no |  |  |
| `status` | character varying(20) | no | 'NOT_CONFIGURED'::character varying |  |
| `mode` | character varying(20) | no | 'MOCK'::character varying |  |
| `settings` | jsonb | no | '{}'::jsonb |  |
| `secret_ref` | character varying(120) | yes |  |  |
| `record_owner` | character varying(20) | no | 'CAMPUSFLOW'::character varying |  |
| `sync_direction` | character varying(20) | no | 'OUTBOUND'::character varying |  |
| `last_sync_at` | timestamp with time zone | yes |  |  |
| `last_error` | character varying(500) | yes |  |  |
| `updated_at` | timestamp with time zone | no | now() |  |

### `integration_log`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | bigint | no | nextval('integration_log_id_seq'::regcla |  |
| `institution_id` | uuid | no |  | institution |
| `connection_id` | uuid | no |  | integration_connection |
| `operation` | character varying(60) | no |  |  |
| `status` | character varying(20) | no |  |  |
| `message` | character varying(500) | yes |  |  |
| `created_at` | timestamp with time zone | no | now() |  |

### `integration_mapping`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `provider` | character varying(30) | no |  |  |
| `entity_type` | character varying(40) | no |  |  |
| `local_id` | uuid | no |  |  |
| `external_id` | character varying(120) | no |  |  |

### `library_book`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `isbn` | character varying(20) | yes |  |  |
| `title` | character varying(300) | no |  |  |
| `author` | character varying(200) | no |  |  |
| `category` | character varying(80) | no |  |  |
| `copies_total` | integer | no |  |  |
| `copies_available` | integer | no |  |  |
| `is_digital` | boolean | no | false |  |

### `library_issue`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `book_id` | uuid | no |  | library_book |
| `student_id` | uuid | yes |  | student |
| `employee_id` | uuid | yes |  | employee |
| `issued_on` | date | no |  |  |
| `due_on` | date | no |  |  |
| `returned_on` | date | yes |  |  |
| `renewals` | integer | no | 0 |  |
| `fine_amount` | numeric | no | 0 |  |

### `maintenance_request`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `title` | character varying(200) | no |  |  |
| `location` | character varying(120) | no |  |  |
| `priority` | character varying(10) | no | 'MEDIUM'::character varying |  |
| `status` | character varying(20) | no | 'OPEN'::character varying |  |
| `asset_id` | uuid | yes |  | asset |
| `reported_by` | uuid | yes |  | app_user |
| `created_at` | timestamp with time zone | no | now() |  |

### `route_stop`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `route_id` | uuid | no |  | transport_route |
| `name` | character varying(150) | no |  |  |
| `sequence` | integer | no |  |  |
| `pickup_time` | time without time zone | no |  |  |
| `drop_time` | time without time zone | yes |  |  |

### `support_case`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `student_id` | uuid | yes |  | student |
| `raised_by_user_id` | uuid | yes |  | app_user |
| `category` | character varying(20) | no |  |  |
| `subject` | character varying(200) | no |  |  |
| `details_enc` | text | no |  |  |
| `restricted` | boolean | no | false |  |
| `status` | character varying(20) | no | 'OPEN'::character varying |  |
| `assigned_to` | uuid | yes |  | app_user |
| `created_at` | timestamp with time zone | no | now() |  |

### `transport_allocation`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `student_id` | uuid | no |  | student |
| `route_id` | uuid | no |  | transport_route |
| `stop_id` | uuid | no |  | route_stop |
| `from_date` | date | no |  |  |
| `status` | character varying(20) | no | 'ACTIVE'::character varying |  |

### `transport_route`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `code` | character varying(20) | no |  |  |
| `name` | character varying(200) | no |  |  |
| `vehicle_id` | uuid | yes |  | vehicle |
| `driver_employee_id` | uuid | yes |  | employee |
| `conductor_employee_id` | uuid | yes |  | employee |

### `vehicle`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `registration_no` | character varying(20) | no |  |  |
| `vehicle_type` | character varying(20) | no | 'BUS'::character varying |  |
| `capacity` | integer | no |  |  |
| `insurance_valid_until` | date | yes |  |  |
| `fitness_valid_until` | date | yes |  |  |
| `permit_valid_until` | date | yes |  |  |
| `tracking_device_id` | character varying(80) | yes |  |  |

### `vehicle_log`

RLS: true/true

| Column | Type | Null | Default | References |
|---|---|---|---|---|
| `id` (PK) | uuid | no | gen_random_uuid() |  |
| `institution_id` | uuid | no |  | institution |
| `vehicle_id` | uuid | no |  | vehicle |
| `log_type` | character varying(20) | no |  |  |
| `log_date` | date | no |  |  |
| `amount` | numeric | no | 0 |  |
| `odometer_km` | integer | yes |  |  |
| `notes` | character varying(300) | yes |  |  |

