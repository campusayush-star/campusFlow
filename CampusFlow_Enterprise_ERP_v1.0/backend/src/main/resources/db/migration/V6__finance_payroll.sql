-- =====================================================================
-- CampusFlow V6: expenses, budgets, payroll
-- =====================================================================

CREATE TABLE expense_category (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    code            varchar(40) NOT NULL,
    name            varchar(120) NOT NULL,
    UNIQUE (institution_id, code)
);

CREATE TABLE vendor (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    name            varchar(200) NOT NULL,
    gstin           varchar(20),
    phone           varchar(30),
    email           varchar(200),
    service_type    varchar(80),
    UNIQUE (institution_id, name)
);

CREATE TABLE budget (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    academic_year_id uuid NOT NULL REFERENCES academic_year(id),
    expense_category_id uuid NOT NULL REFERENCES expense_category(id),
    department_id   uuid REFERENCES department(id),
    amount          numeric(14,2) NOT NULL CHECK (amount >= 0),
    UNIQUE (academic_year_id, expense_category_id, department_id)
);

CREATE TABLE expense_voucher (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    voucher_no      varchar(40) NOT NULL,
    expense_category_id uuid NOT NULL REFERENCES expense_category(id),
    department_id   uuid REFERENCES department(id),
    vendor_id       uuid REFERENCES vendor(id),
    description     varchar(400) NOT NULL,
    bill_no         varchar(60),
    amount          numeric(14,2) NOT NULL CHECK (amount > 0),
    expense_date    date NOT NULL,
    payment_mode    varchar(20) NOT NULL DEFAULT 'BANK_TRANSFER',
    status          varchar(20) NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('DRAFT','SUBMITTED','APPROVED','REJECTED','PAID')),
    attachment_document_id uuid REFERENCES document_object(id),
    submitted_by    uuid NOT NULL REFERENCES app_user(id),
    approved_by     uuid REFERENCES app_user(id),
    approved_at     timestamptz,
    decision_note   varchar(300),
    created_at      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (institution_id, voucher_no),
    CHECK (approved_by IS NULL OR approved_by <> submitted_by)   -- separation of duties
);
CREATE INDEX ix_expense_date ON expense_voucher(institution_id, expense_date);

CREATE TABLE other_income (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    income_head     varchar(40) NOT NULL,
    description     varchar(300) NOT NULL,
    amount          numeric(14,2) NOT NULL CHECK (amount > 0),
    income_date     date NOT NULL,
    created_by      uuid REFERENCES app_user(id)
);

-- ---------------------------------------------------------------------
-- Payroll
-- ---------------------------------------------------------------------
CREATE TABLE salary_component (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    code            varchar(30) NOT NULL,
    name            varchar(120) NOT NULL,
    kind            varchar(12) NOT NULL CHECK (kind IN ('EARNING','DEDUCTION')),
    calc_type       varchar(30) NOT NULL CHECK (calc_type IN ('FIXED','PERCENT_OF_BASIC','PERCENT_OF_GROSS','PF','ESI','PROFESSIONAL_TAX')),
    default_value   numeric(12,4) NOT NULL DEFAULT 0,
    prorated        boolean NOT NULL DEFAULT true,
    statutory       boolean NOT NULL DEFAULT false,
    sequence        integer NOT NULL DEFAULT 100,
    UNIQUE (institution_id, code)
);

CREATE TABLE salary_structure (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    effective_from  date NOT NULL,
    monthly_basic   numeric(12,2) NOT NULL CHECK (monthly_basic >= 0),
    overtime_hourly_rate numeric(10,2) NOT NULL DEFAULT 0,
    UNIQUE (employee_id, effective_from)
);

CREATE TABLE salary_structure_line (
    salary_structure_id uuid NOT NULL REFERENCES salary_structure(id) ON DELETE CASCADE,
    salary_component_id uuid NOT NULL REFERENCES salary_component(id),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    value           numeric(12,4) NOT NULL,
    PRIMARY KEY (salary_structure_id, salary_component_id)
);

CREATE TABLE payroll_settings (
    institution_id  uuid PRIMARY KEY REFERENCES institution(id),
    pf_rate_percent numeric(5,2) NOT NULL DEFAULT 12,
    pf_wage_ceiling numeric(12,2) NOT NULL DEFAULT 15000,
    esi_rate_percent numeric(5,2) NOT NULL DEFAULT 0.75,
    esi_gross_ceiling numeric(12,2) NOT NULL DEFAULT 21000,
    professional_tax_slabs jsonb NOT NULL DEFAULT '[{"upTo":10000,"amount":0},{"upTo":15000,"amount":150},{"upTo":null,"amount":200}]'::jsonb,
    approval_levels integer NOT NULL DEFAULT 1
);

CREATE TABLE payroll_run (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    period_year     integer NOT NULL,
    period_month    integer NOT NULL CHECK (period_month BETWEEN 1 AND 12),
    status          varchar(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','CALCULATED','SUBMITTED','APPROVED','LOCKED','CANCELLED')),
    working_days    integer NOT NULL DEFAULT 0,
    employee_count  integer NOT NULL DEFAULT 0,
    total_gross     numeric(14,2) NOT NULL DEFAULT 0,
    total_deductions numeric(14,2) NOT NULL DEFAULT 0,
    total_net       numeric(14,2) NOT NULL DEFAULT 0,
    created_by      uuid REFERENCES app_user(id),
    calculated_at   timestamptz,
    submitted_by    uuid REFERENCES app_user(id),
    submitted_at    timestamptz,
    approved_by     uuid REFERENCES app_user(id),
    approved_at     timestamptz,
    locked_at       timestamptz,
    notes           varchar(300),
    created_at      timestamptz NOT NULL DEFAULT now(),
    CHECK (approved_by IS NULL OR submitted_by IS NULL OR approved_by <> submitted_by)
);
CREATE UNIQUE INDEX ux_payroll_period ON payroll_run(institution_id, period_year, period_month) WHERE status <> 'CANCELLED';

CREATE TABLE payslip (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    payroll_run_id  uuid NOT NULL REFERENCES payroll_run(id) ON DELETE CASCADE,
    employee_id     uuid NOT NULL REFERENCES employee(id),
    working_days    integer NOT NULL,
    payable_days    numeric(5,1) NOT NULL,
    lop_days        numeric(5,1) NOT NULL,
    overtime_hours  numeric(6,2) NOT NULL DEFAULT 0,
    gross           numeric(12,2) NOT NULL,
    total_deductions numeric(12,2) NOT NULL,
    net_pay         numeric(12,2) NOT NULL,
    lines           jsonb NOT NULL,
    bank_account_masked varchar(30),
    UNIQUE (payroll_run_id, employee_id)
);
CREATE INDEX ix_payslip_emp ON payslip(employee_id);

CREATE TABLE reimbursement_claim (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    institution_id  uuid NOT NULL REFERENCES institution(id),
    employee_id     uuid NOT NULL REFERENCES employee(id),
    category        varchar(60) NOT NULL,
    description     varchar(300) NOT NULL,
    amount          numeric(12,2) NOT NULL CHECK (amount > 0),
    claim_date      date NOT NULL,
    status          varchar(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED','PAID')),
    approved_by     uuid REFERENCES app_user(id),
    payroll_run_id  uuid REFERENCES payroll_run(id),
    created_at      timestamptz NOT NULL DEFAULT now()
);
