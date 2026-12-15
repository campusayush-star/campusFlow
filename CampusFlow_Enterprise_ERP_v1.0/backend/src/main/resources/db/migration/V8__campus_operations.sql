-- =====================================================================
-- CampusFlow V8: hostel, transport, library, activities, wellbeing,
-- assets/maintenance and integrations
-- =====================================================================

CREATE TABLE hostel (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    campus_id       uuid NOT NULL REFERENCES campus(id),
    name            varchar(120) NOT NULL,
    gender_policy   varchar(10) NOT NULL DEFAULT 'MIXED' CHECK (gender_policy IN ('BOYS','GIRLS','MIXED')),
    warden_employee_id uuid REFERENCES employee(id),
    UNIQUE (institution_id, name)
);
CREATE TABLE hostel_room (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    hostel_id       uuid NOT NULL REFERENCES hostel(id) ON DELETE CASCADE,
    room_no         varchar(20) NOT NULL,
    floor           integer NOT NULL DEFAULT 0,
    capacity        integer NOT NULL CHECK (capacity > 0),
    room_type       varchar(30) NOT NULL DEFAULT 'TWO_SHARING',
    UNIQUE (hostel_id, room_no)
);
CREATE TABLE hostel_allocation (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    room_id         uuid NOT NULL REFERENCES hostel_room(id),
    student_id      uuid NOT NULL REFERENCES student(id),
    bed_label       varchar(10) NOT NULL,
    meal_plan       varchar(20) NOT NULL DEFAULT 'VEG',
    check_in_date   date NOT NULL,
    check_out_date  date,
    status          varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','CHECKED_OUT'))
);
CREATE UNIQUE INDEX ux_hostel_bed_active ON hostel_allocation(room_id, bed_label) WHERE status = 'ACTIVE';
CREATE UNIQUE INDEX ux_hostel_student_active ON hostel_allocation(student_id) WHERE status = 'ACTIVE';

CREATE TABLE vehicle (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    registration_no varchar(20) NOT NULL,
    vehicle_type    varchar(20) NOT NULL DEFAULT 'BUS',
    capacity        integer NOT NULL,
    insurance_valid_until date,
    fitness_valid_until date,
    permit_valid_until date,
    tracking_device_id varchar(80),             -- optional, disclosed, purpose-limited
    UNIQUE (institution_id, registration_no)
);
CREATE TABLE transport_route (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    code            varchar(20) NOT NULL,
    name            varchar(200) NOT NULL,
    vehicle_id      uuid REFERENCES vehicle(id),
    driver_employee_id uuid REFERENCES employee(id),
    conductor_employee_id uuid REFERENCES employee(id),
    UNIQUE (institution_id, code)
);
CREATE TABLE route_stop (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    route_id        uuid NOT NULL REFERENCES transport_route(id) ON DELETE CASCADE,
    name            varchar(150) NOT NULL,
    sequence        integer NOT NULL,
    pickup_time     time NOT NULL,
    drop_time       time,
    UNIQUE (route_id, sequence)
);
CREATE TABLE transport_allocation (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    student_id      uuid NOT NULL REFERENCES student(id),
    route_id        uuid NOT NULL REFERENCES transport_route(id),
    stop_id         uuid NOT NULL REFERENCES route_stop(id),
    from_date       date NOT NULL,
    status          varchar(20) NOT NULL DEFAULT 'ACTIVE'
);
CREATE UNIQUE INDEX ux_transport_student_active ON transport_allocation(student_id) WHERE status = 'ACTIVE';

CREATE TABLE vehicle_log (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    vehicle_id      uuid NOT NULL REFERENCES vehicle(id),
    log_type        varchar(20) NOT NULL CHECK (log_type IN ('FUEL','MAINTENANCE','INSPECTION')),
    log_date        date NOT NULL,
    amount          numeric(12,2) NOT NULL DEFAULT 0,
    odometer_km     integer,
    notes           varchar(300)
);

CREATE TABLE library_book (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    isbn            varchar(20),
    title           varchar(300) NOT NULL,
    author          varchar(200) NOT NULL,
    category        varchar(80) NOT NULL,
    copies_total    integer NOT NULL CHECK (copies_total >= 0),
    copies_available integer NOT NULL CHECK (copies_available >= 0),
    is_digital      boolean NOT NULL DEFAULT false,
    CHECK (copies_available <= copies_total)
);
CREATE TABLE library_issue (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    book_id         uuid NOT NULL REFERENCES library_book(id),
    student_id      uuid REFERENCES student(id),
    employee_id     uuid REFERENCES employee(id),
    issued_on       date NOT NULL,
    due_on          date NOT NULL,
    returned_on     date,
    renewals        integer NOT NULL DEFAULT 0,
    fine_amount     numeric(10,2) NOT NULL DEFAULT 0,
    CHECK (student_id IS NOT NULL OR employee_id IS NOT NULL)
);

CREATE TABLE activity (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    name            varchar(150) NOT NULL,
    category        varchar(20) NOT NULL CHECK (category IN ('SPORTS','CULTURAL','CLUB','COMPETITION','EVENT')),
    coordinator_employee_id uuid REFERENCES employee(id),
    fee_amount      numeric(10,2) NOT NULL DEFAULT 0
);
CREATE TABLE activity_participation (
    activity_id     uuid NOT NULL REFERENCES activity(id) ON DELETE CASCADE,
    student_id      uuid NOT NULL REFERENCES student(id) ON DELETE CASCADE,
    institution_id  uuid NOT NULL REFERENCES institution(id),
    achievement     varchar(200),
    PRIMARY KEY (activity_id, student_id)
);

CREATE TABLE support_case (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    student_id      uuid REFERENCES student(id),
    raised_by_user_id uuid REFERENCES app_user(id),
    category        varchar(20) NOT NULL CHECK (category IN ('COUNSELLING','ACADEMIC','GRIEVANCE','ANTI_RAGGING','COMPLAINT','SERVICE_REQUEST','LEAVE')),
    subject         varchar(200) NOT NULL,
    details_enc     text NOT NULL,              -- encrypted; restricted cases need wellbeing.manage
    restricted      boolean NOT NULL DEFAULT false,
    status          varchar(20) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')),
    assigned_to     uuid REFERENCES app_user(id),
    created_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE asset (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    tag             varchar(40) NOT NULL,
    name            varchar(200) NOT NULL,
    category        varchar(60) NOT NULL,
    location        varchar(120),
    status          varchar(20) NOT NULL DEFAULT 'IN_USE',
    UNIQUE (institution_id, tag)
);
CREATE TABLE maintenance_request (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    title           varchar(200) NOT NULL,
    location        varchar(120) NOT NULL,
    priority        varchar(10) NOT NULL DEFAULT 'MEDIUM',
    status          varchar(20) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','ASSIGNED','RESOLVED','CLOSED')),
    asset_id        uuid REFERENCES asset(id),
    reported_by     uuid REFERENCES app_user(id),
    created_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE integration_connection (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    provider        varchar(30) NOT NULL,
    category        varchar(20) NOT NULL,
    status          varchar(20) NOT NULL DEFAULT 'NOT_CONFIGURED' CHECK (status IN ('NOT_CONFIGURED','SANDBOX','CONNECTED','ERROR','DISCONNECTED')),
    mode            varchar(20) NOT NULL DEFAULT 'MOCK' CHECK (mode IN ('MOCK','SANDBOX','LIVE')),
    settings        jsonb NOT NULL DEFAULT '{}'::jsonb,    -- non-secret settings only
    secret_ref      varchar(120),
    record_owner    varchar(20) NOT NULL DEFAULT 'CAMPUSFLOW',
    sync_direction  varchar(20) NOT NULL DEFAULT 'OUTBOUND',
    last_sync_at    timestamptz,
    last_error      varchar(500),
    updated_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (institution_id, provider)
);
CREATE TABLE integration_log (
    id              bigserial PRIMARY KEY,
    institution_id  uuid NOT NULL REFERENCES institution(id),
    connection_id   uuid NOT NULL REFERENCES integration_connection(id) ON DELETE CASCADE,
    operation       varchar(60) NOT NULL,
    status          varchar(20) NOT NULL,
    message         varchar(500),
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE integration_mapping (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    provider        varchar(30) NOT NULL,
    entity_type     varchar(40) NOT NULL,
    local_id        uuid NOT NULL,
    external_id     varchar(120) NOT NULL,
    UNIQUE (institution_id, provider, entity_type, local_id),
    UNIQUE (institution_id, provider, entity_type, external_id)
);
