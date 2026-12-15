-- =====================================================================
-- CampusFlow V5: fee engine, ledger, payments, receipts
-- Ledger entries are append-only: corrections are posted as reversals.
-- =====================================================================

CREATE TABLE fee_category (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    code            varchar(40) NOT NULL,
    name            varchar(120) NOT NULL,
    income_head     varchar(40) NOT NULL DEFAULT 'ACADEMIC',
    UNIQUE (institution_id, code)
);

CREATE TABLE late_fine_policy (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    name            varchar(120) NOT NULL,
    fine_type       varchar(20) NOT NULL CHECK (fine_type IN ('NONE','FIXED','DAILY','MONTHLY','PERCENT','PERCENT_MONTHLY')),
    amount          numeric(12,2) NOT NULL DEFAULT 0,
    percent         numeric(6,3) NOT NULL DEFAULT 0,
    grace_days      integer NOT NULL DEFAULT 0 CHECK (grace_days >= 0),
    max_amount      numeric(12,2),
    UNIQUE (institution_id, name)
);

-- applicability decides which students receive the fee
CREATE TABLE fee_structure (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    academic_year_id uuid NOT NULL REFERENCES academic_year(id),
    fee_category_id uuid NOT NULL REFERENCES fee_category(id),
    name            varchar(200) NOT NULL,
    program_id      uuid REFERENCES program(id),
    class_group_id  uuid REFERENCES class_group(id),
    applicability   varchar(20) NOT NULL DEFAULT 'ALL' CHECK (applicability IN ('ALL','HOSTELLER','DAY_SCHOLAR','TRANSPORT','OPTIONAL','NEW_ADMISSION')),
    amount          numeric(12,2) NOT NULL CHECK (amount >= 0),
    late_fine_policy_id uuid REFERENCES late_fine_policy(id),
    active          boolean NOT NULL DEFAULT true,
    created_at      timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE fee_installment (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    fee_structure_id uuid NOT NULL REFERENCES fee_structure(id) ON DELETE CASCADE,
    label           varchar(80) NOT NULL,
    due_date        date NOT NULL,
    percent         numeric(5,2) NOT NULL CHECK (percent > 0 AND percent <= 100),
    UNIQUE (fee_structure_id, label)
);

CREATE TABLE optional_fee_subscription (
    student_id      uuid NOT NULL REFERENCES student(id) ON DELETE CASCADE,
    fee_structure_id uuid NOT NULL REFERENCES fee_structure(id) ON DELETE CASCADE,
    institution_id  uuid NOT NULL REFERENCES institution(id),
    PRIMARY KEY (student_id, fee_structure_id)
);

CREATE TABLE concession (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    student_id      uuid NOT NULL REFERENCES student(id),
    fee_category_id uuid REFERENCES fee_category(id),     -- NULL = all categories
    concession_type varchar(20) NOT NULL CHECK (concession_type IN ('SCHOLARSHIP','CONCESSION','SIBLING','STAFF_WARD','WAIVER')),
    percent         numeric(5,2) NOT NULL DEFAULT 0,
    reason          varchar(300) NOT NULL,
    status          varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    requested_by    uuid REFERENCES app_user(id),
    approved_by     uuid REFERENCES app_user(id),
    created_at      timestamptz NOT NULL DEFAULT now()
);

-- A student's demand line (one per structure instalment)
CREATE TABLE student_fee (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    student_id      uuid NOT NULL REFERENCES student(id),
    fee_structure_id uuid NOT NULL REFERENCES fee_structure(id),
    fee_installment_id uuid NOT NULL REFERENCES fee_installment(id),
    academic_year_id uuid NOT NULL REFERENCES academic_year(id),
    description     varchar(250) NOT NULL,
    due_date        date NOT NULL,
    amount          numeric(12,2) NOT NULL,
    concession_amount numeric(12,2) NOT NULL DEFAULT 0,
    fine_amount     numeric(12,2) NOT NULL DEFAULT 0,
    fine_waived     numeric(12,2) NOT NULL DEFAULT 0,
    paid_amount     numeric(12,2) NOT NULL DEFAULT 0,
    status          varchar(20) NOT NULL DEFAULT 'DUE' CHECK (status IN ('DUE','PARTIAL','PAID','WAIVED','CANCELLED')),
    fine_calculated_on date,
    created_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (student_id, fee_installment_id),
    CHECK (paid_amount >= 0)
);
CREATE INDEX ix_student_fee_student ON student_fee(student_id, status);
CREATE INDEX ix_student_fee_due ON student_fee(institution_id, status, due_date);

CREATE TABLE fee_ledger_entry (
    id              bigserial PRIMARY KEY,
    institution_id  uuid NOT NULL REFERENCES institution(id),
    student_id      uuid NOT NULL REFERENCES student(id),
    student_fee_id  uuid REFERENCES student_fee(id),
    entry_type      varchar(20) NOT NULL CHECK (entry_type IN ('CHARGE','FINE','CONCESSION','PAYMENT','REVERSAL','WAIVER','ADJUSTMENT')),
    debit           numeric(12,2) NOT NULL DEFAULT 0,
    credit          numeric(12,2) NOT NULL DEFAULT 0,
    narration       varchar(300) NOT NULL,
    reference       varchar(120),
    reverses_entry_id bigint REFERENCES fee_ledger_entry(id),
    created_by      uuid,
    created_at      timestamptz NOT NULL DEFAULT now(),
    CHECK (debit >= 0 AND credit >= 0 AND (debit > 0 OR credit > 0))
);
CREATE INDEX ix_ledger_student ON fee_ledger_entry(student_id, created_at);
-- idempotent fine posting: one FINE entry per fee line per day
CREATE UNIQUE INDEX ux_ledger_fine_ref ON fee_ledger_entry(student_fee_id, reference) WHERE entry_type = 'FINE';

CREATE OR REPLACE FUNCTION cf_ledger_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'fee_ledger_entry is append-only; post a REVERSAL entry instead';
END $$;
CREATE TRIGGER trg_ledger_no_update BEFORE UPDATE OR DELETE ON fee_ledger_entry
    FOR EACH ROW EXECUTE FUNCTION cf_ledger_immutable();

CREATE TABLE payment_order (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    student_id      uuid NOT NULL REFERENCES student(id),
    order_ref       varchar(40) NOT NULL UNIQUE,
    provider        varchar(20) NOT NULL CHECK (provider IN ('RAZORPAY','SANDBOX')),
    provider_order_id varchar(80) NOT NULL UNIQUE,
    amount          numeric(12,2) NOT NULL CHECK (amount > 0),
    currency        char(3) NOT NULL DEFAULT 'INR',
    method_hint     varchar(30),
    status          varchar(20) NOT NULL DEFAULT 'CREATED' CHECK (status IN ('CREATED','PENDING','PAID','FAILED','EXPIRED')),
    allocations     jsonb NOT NULL,                        -- [{studentFeeId, amount}]
    upi_payload     text,
    expires_at      timestamptz NOT NULL,
    created_by      uuid REFERENCES app_user(id),
    created_at      timestamptz NOT NULL DEFAULT now(),
    paid_at         timestamptz,
    failure_reason  varchar(300)
);
CREATE INDEX ix_payment_order_student ON payment_order(student_id, created_at DESC);
CREATE INDEX ix_payment_order_status ON payment_order(status, expires_at);

CREATE TABLE payment_transaction (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    payment_order_id uuid NOT NULL REFERENCES payment_order(id),
    provider_payment_id varchar(80) NOT NULL UNIQUE,      -- duplicate-processing guard
    amount          numeric(12,2) NOT NULL,
    method          varchar(30),
    status          varchar(20) NOT NULL CHECK (status IN ('CAPTURED','FAILED','REFUNDED')),
    verified_via    varchar(20) NOT NULL CHECK (verified_via IN ('WEBHOOK','CHECKOUT_SIGNATURE','RECONCILIATION','COUNTER')),
    raw_payload     jsonb,
    created_at      timestamptz NOT NULL DEFAULT now()
);

-- Not tenant-scoped: tenant is unknown until the payload is verified and parsed
CREATE TABLE payment_webhook_event (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider        varchar(20) NOT NULL,
    event_id        varchar(120) NOT NULL,
    event_type      varchar(60),
    signature_valid boolean NOT NULL,
    payload         jsonb NOT NULL,
    processing_result varchar(300),
    received_at     timestamptz NOT NULL DEFAULT now(),
    processed_at    timestamptz,
    UNIQUE (provider, event_id)
);

CREATE TABLE receipt (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    receipt_no      varchar(40) NOT NULL,
    payment_transaction_id uuid UNIQUE REFERENCES payment_transaction(id),
    student_id      uuid NOT NULL REFERENCES student(id),
    amount          numeric(12,2) NOT NULL,
    payment_method  varchar(30) NOT NULL,
    items           jsonb NOT NULL,
    issued_at       timestamptz NOT NULL DEFAULT now(),
    issued_by       uuid,
    UNIQUE (institution_id, receipt_no)
);
CREATE INDEX ix_receipt_student ON receipt(student_id);
