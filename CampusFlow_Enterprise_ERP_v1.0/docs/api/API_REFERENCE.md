# API reference

The machine-readable contract is [`openapi.json`](openapi.json) (OpenAPI 3, exported from the running backend by `scripts/generate-api-docs.py`). Interactive docs: `http://localhost:8080/swagger-ui.html` (disable or protect in production).

## Conventions

- Base path `/api/v1`. JSON in and out. Dates are ISO-8601 (`2026-12-15`), instants are UTC (`2026-12-15T10:30:00Z`), money is a decimal number in INR.
- Authentication: `POST /api/v1/auth/login` returns a 15-minute bearer access token and sets an httpOnly refresh cookie; `POST /auth/refresh` rotates it. Send `Authorization: Bearer <token>`.
- Authorisation: each endpoint checks a permission code (e.g. `payroll.approve`) and narrows data to the caller's scope (ALL, CAMPUS, DEPARTMENT, ASSIGNED, OWN, CHILDREN). A missing permission returns `403`; a record outside the caller's tenant or scope returns `404`, so its existence is not revealed.
- Errors are RFC 9457 problem details: `{"status":403,"title":"Forbidden","code":"FORBIDDEN","detail":"Missing permission payroll.approve"}`. Validation errors add `errors: {field: message}`.
- Sign-in is rate-limited (per IP and per account) and accounts lock for 15 minutes after 5 wrong passwords (`423`).
- Payment webhooks (`/payments/webhooks/{provider}`) are unauthenticated but verified by HMAC signature and de-duplicated by event id.

## Endpoints (225 operations)

### academic

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/academic/my-teaching` | myTeaching |  |
| GET | `/api/v1/academic/sections` | sections | mine |
| POST | `/api/v1/academic/sections` | addSection |  |
| GET | `/api/v1/academic/structure` | structure_1 |  |
| POST | `/api/v1/academic/teaching-assignments` | assign |  |
| GET | `/api/v1/academic/timetable` | timetable | sectionId, employeeId |
| POST | `/api/v1/academic/timetable` | addSlot |  |

### access

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/access/matrix` | matrix |  |
| POST | `/api/v1/access/roles` | createRole |  |
| PUT | `/api/v1/access/roles/{roleId}/permissions/{permission}` | set |  |
| GET | `/api/v1/access/users` | users | q |
| POST | `/api/v1/access/users` | createUser |  |
| POST | `/api/v1/access/users/{id}/reset-password` | reset_1 |  |
| POST | `/api/v1/access/users/{id}/roles` | grant |  |
| DELETE | `/api/v1/access/users/{id}/roles/{userRoleId}` | revoke_1 |  |
| POST | `/api/v1/access/users/{id}/status` | status_1 |  |

### admissions

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/admissions/enquiries` | list_3 | stage |
| POST | `/api/v1/admissions/enquiries` | create_6 |  |
| POST | `/api/v1/admissions/enquiries/{id}/stage` | stage_1 |  |
| GET | `/api/v1/admissions/funnel` | funnel |  |

### ai

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/ai/early-warnings` | earlyWarnings |  |
| GET | `/api/v1/ai/status` | status_2 |  |

### attendance

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/attendance/my-pending` | pending | date |
| POST | `/api/v1/attendance/records/{id}/correct` | correct |  |
| GET | `/api/v1/attendance/reports/low` | low | threshold |
| GET | `/api/v1/attendance/reports/sections` | sections_1 | from, to |
| GET | `/api/v1/attendance/roster` | roster | sectionId, date, periodNo |
| POST | `/api/v1/attendance/sessions` | submit_2 |  |
| GET | `/api/v1/attendance/students/{id}` | student | month |

### audit

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/audit` | list_5 | entityType, limit |
| GET | `/api/v1/audit/logins` | logins | limit |
| GET | `/api/v1/audit/permission-changes` | permissionChanges |  |

### auth

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| POST | `/api/v1/auth/login` | login |  |
| POST | `/api/v1/auth/logout` | logout |  |
| GET | `/api/v1/auth/me` | me_2 |  |
| POST | `/api/v1/auth/mfa/confirm` | confirm |  |
| POST | `/api/v1/auth/mfa/enrol` | enrol |  |
| POST | `/api/v1/auth/mfa/verify` | mfa |  |
| POST | `/api/v1/auth/password` | change |  |
| POST | `/api/v1/auth/password-reset/confirm` | resetConfirm |  |
| POST | `/api/v1/auth/password-reset/request` | resetRequest |  |
| POST | `/api/v1/auth/refresh` | refresh |  |
| GET | `/api/v1/auth/sessions` | sessions |  |
| DELETE | `/api/v1/auth/sessions/{id}` | revoke |  |

### automation

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/automation/executions` | executions | workflowId, limit |
| POST | `/api/v1/automation/run-scheduled` | runNow |  |
| GET | `/api/v1/automation/templates` | templates |  |
| PUT | `/api/v1/automation/templates/{id}` | updateTemplate |  |
| GET | `/api/v1/automation/triggers` | triggers |  |
| GET | `/api/v1/automation/workflows` | list_2 |  |
| POST | `/api/v1/automation/workflows` | create_5 |  |
| PUT | `/api/v1/automation/workflows/{id}` | update_2 |  |
| POST | `/api/v1/automation/workflows/{id}/disable` | disable |  |
| POST | `/api/v1/automation/workflows/{id}/enable` | enable |  |
| POST | `/api/v1/automation/workflows/{id}/pause` | pause | hours |
| GET | `/api/v1/automation/workflows/{id}/versions` | versions |  |

### communication

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/communication/audience-preview` | preview | audience, studentId |
| GET | `/api/v1/communication/channels` | channels |  |
| PUT | `/api/v1/communication/channels/{id}` | updateChannel |  |
| GET | `/api/v1/communication/deliveries` | deliveries | status, channel |
| GET | `/api/v1/communication/deliveries/summary` | summary_1 |  |
| POST | `/api/v1/communication/deliveries/{id}/retry` | retry |  |
| POST | `/api/v1/communication/dispatch-now` | dispatchNow |  |
| GET | `/api/v1/communication/events` | calendar_1 |  |
| GET | `/api/v1/communication/inbox` | inbox |  |
| POST | `/api/v1/communication/inbox/{id}/read` | read |  |
| GET | `/api/v1/communication/notices` | notices |  |
| POST | `/api/v1/communication/notices` | publish_2 |  |
| PUT | `/api/v1/communication/preferences/{channel}` | preference |  |

### dashboard

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/dashboard/command-centre` | data | campusId, from, to |
| PUT | `/api/v1/dashboard/layout` | layout |  |
| GET | `/api/v1/dashboard/me` | me_1 |  |
| GET | `/api/v1/dashboard/widgets` | widgets |  |

### demo

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| POST | `/api/v1/demo/reset` | reset |  |

### exams

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/exams` | list_1 |  |
| POST | `/api/v1/exams` | create_4 |  |
| GET | `/api/v1/exams/grading-schemes` | schemes |  |
| GET | `/api/v1/exams/my-marking` | myMarking |  |
| GET | `/api/v1/exams/papers/{paperId}/marks` | sheet | sectionId |
| PUT | `/api/v1/exams/papers/{paperId}/marks` | save |  |
| GET | `/api/v1/exams/students/{studentId}/results` | results |  |
| GET | `/api/v1/exams/{id}` | detail_1 |  |
| GET | `/api/v1/exams/{id}/analysis` | analysis |  |
| POST | `/api/v1/exams/{id}/approve` | approve_1 |  |
| POST | `/api/v1/exams/{id}/publish` | publish_1 |  |

### fees

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| POST | `/api/v1/fees/allocate` | allocate_1 |  |
| GET | `/api/v1/fees/concessions` | concessions |  |
| POST | `/api/v1/fees/concessions` | requestConcession |  |
| POST | `/api/v1/fees/concessions/{id}/decision` | decide_3 |  |
| GET | `/api/v1/fees/configuration` | configuration |  |
| GET | `/api/v1/fees/defaulters` | defaulters | minDaysOverdue |
| POST | `/api/v1/fees/fine-policies` | finePolicy |  |
| POST | `/api/v1/fees/late-fines/run` | runFines |  |
| POST | `/api/v1/fees/lines/{id}/waive-fine` | waive |  |
| POST | `/api/v1/fees/structures` | structure |  |
| GET | `/api/v1/fees/students/{studentId}` | account |  |
| GET | `/api/v1/fees/summary` | summary |  |

### files

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/files/signed/**` | signed | exp, sig |

### finance

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/finance/budgets` | budgets |  |
| POST | `/api/v1/finance/budgets` | budget |  |
| GET | `/api/v1/finance/cashbook` | cashbook | from, to, mode |
| POST | `/api/v1/finance/categories` | category |  |
| GET | `/api/v1/finance/expenses` | expenses | status, from, to, categoryId |
| POST | `/api/v1/finance/expenses` | create_3 |  |
| POST | `/api/v1/finance/expenses/{id}/decision` | decide_2 |  |
| POST | `/api/v1/finance/expenses/{id}/paid` | paid |  |
| GET | `/api/v1/finance/income` | incomes | from, to |
| POST | `/api/v1/finance/income` | income |  |
| GET | `/api/v1/finance/income-expenditure` | ie | from, to |
| GET | `/api/v1/finance/masters` | masters |  |
| POST | `/api/v1/finance/vendors` | vendor |  |

### hr

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| POST | `/api/v1/hr/attendance/check-in` | checkIn |  |
| POST | `/api/v1/hr/attendance/check-out` | checkOut |  |
| GET | `/api/v1/hr/attendance/exceptions` | exceptions |  |
| GET | `/api/v1/hr/attendance/me` | myAttendance | month |
| POST | `/api/v1/hr/attendance/qr` | qr |  |
| GET | `/api/v1/hr/attendance/register` | register | date |
| POST | `/api/v1/hr/attendance/{recordId}/decision` | manualDecision |  |
| GET | `/api/v1/hr/employees` | directory | q, departmentId, category |
| POST | `/api/v1/hr/employees` | create_2 |  |
| GET | `/api/v1/hr/employees/{id}` | employee |  |
| POST | `/api/v1/hr/employees/{id}/salary` | salary |  |
| POST | `/api/v1/hr/employees/{id}/shift` | shift |  |
| GET | `/api/v1/hr/geofences` | geofences |  |
| POST | `/api/v1/hr/geofences` | geofence |  |
| POST | `/api/v1/hr/leave` | apply |  |
| GET | `/api/v1/hr/leave/all` | all | status |
| GET | `/api/v1/hr/leave/approvals` | approvals |  |
| GET | `/api/v1/hr/leave/calendar` | calendar | from, to |
| GET | `/api/v1/hr/leave/me` | myLeave |  |
| GET | `/api/v1/hr/leave/types` | types |  |
| POST | `/api/v1/hr/leave/{id}/cancel` | cancel_1 |  |
| POST | `/api/v1/hr/leave/{id}/decision` | decide_1 |  |
| GET | `/api/v1/hr/me` | me |  |
| GET | `/api/v1/hr/recruitment` | recruitment |  |
| POST | `/api/v1/hr/recruitment/applicants/{id}/stage` | stage |  |
| GET | `/api/v1/hr/reference` | reference |  |

### institution

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/institution` | profile |  |
| PUT | `/api/v1/institution` | update_1 |  |
| POST | `/api/v1/institution/campuses` | addCampus |  |
| POST | `/api/v1/institution/departments` | addDepartment |  |

### integrations

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/integrations` | list_4 |  |
| GET | `/api/v1/integrations/mappings/{provider}` | mappings |  |
| PUT | `/api/v1/integrations/{id}` | configure |  |
| POST | `/api/v1/integrations/{id}/disconnect` | disconnect |  |
| GET | `/api/v1/integrations/{id}/logs` | logs |  |
| POST | `/api/v1/integrations/{id}/sync` | sync |  |
| POST | `/api/v1/integrations/{id}/test` | test |  |

### learning

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/learning/assignments` | assignments | sectionId |
| POST | `/api/v1/learning/assignments` | create_1 |  |
| GET | `/api/v1/learning/assignments/{id}` | detail |  |
| POST | `/api/v1/learning/assignments/{id}/publish` | publish |  |
| POST | `/api/v1/learning/assignments/{id}/submit` | submit_1 | text |
| GET | `/api/v1/learning/materials` | materials | sectionId, subjectId |
| POST | `/api/v1/learning/materials` | upload | sectionId, subjectId, title, description, type, url, studentIds |
| GET | `/api/v1/learning/students/{studentId}/assignments` | studentAssignments |  |
| POST | `/api/v1/learning/submissions/{id}/evaluate` | evaluate |  |
| GET | `/api/v1/learning/syllabus` | syllabus | sectionId, subjectId |
| POST | `/api/v1/learning/syllabus` | addTopic |  |
| GET | `/api/v1/learning/syllabus/progress` | progress |  |
| POST | `/api/v1/learning/syllabus/{id}/status` | topic |  |

### operations

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/operations/activities` | activities |  |
| POST | `/api/v1/operations/activities/{id}/participants` | participant |  |
| GET | `/api/v1/operations/cases` | cases |  |
| POST | `/api/v1/operations/cases` | raise |  |
| POST | `/api/v1/operations/cases/{id}` | updateCase |  |
| GET | `/api/v1/operations/facilities` | facilities |  |
| GET | `/api/v1/operations/hostel-allocations` | hostelAllocations | hostelId |
| POST | `/api/v1/operations/hostel-allocations` | allocate |  |
| POST | `/api/v1/operations/hostel-allocations/{id}/vacate` | vacate |  |
| GET | `/api/v1/operations/hostels` | hostels |  |
| GET | `/api/v1/operations/library/books` | books | q |
| POST | `/api/v1/operations/library/books` | addBook |  |
| GET | `/api/v1/operations/library/issues` | issues | openOnly |
| POST | `/api/v1/operations/library/issues` | issue |  |
| POST | `/api/v1/operations/library/issues/{id}/renew` | renew |  |
| POST | `/api/v1/operations/library/issues/{id}/return` | returnBook |  |
| POST | `/api/v1/operations/maintenance` | maintenance |  |
| POST | `/api/v1/operations/maintenance/{id}/status` | maintenanceStatus |  |
| POST | `/api/v1/operations/routes/{id}/stops` | stop |  |
| GET | `/api/v1/operations/transport` | transport |  |
| GET | `/api/v1/operations/transport-allocations` | transportAllocations | routeId |
| POST | `/api/v1/operations/transport-allocations` | allocateTransport |  |
| POST | `/api/v1/operations/vehicles/{id}/logs` | vehicleLog |  |

### payments

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| POST | `/api/v1/payments/counter` | counter |  |
| POST | `/api/v1/payments/orders` | createOrder |  |
| GET | `/api/v1/payments/orders/{id}` | order |  |
| POST | `/api/v1/payments/orders/{id}/sandbox-simulate` | simulate |  |
| POST | `/api/v1/payments/orders/{id}/verify` | verify |  |
| GET | `/api/v1/payments/receipts/{id}` | receipt |  |
| POST | `/api/v1/payments/webhooks/{provider}` | webhook |  |

### payroll

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/payroll/payslips/me` | mine |  |
| GET | `/api/v1/payroll/payslips/{id}` | payslip |  |
| GET | `/api/v1/payroll/reimbursements` | claims | mine |
| POST | `/api/v1/payroll/reimbursements` | claim |  |
| POST | `/api/v1/payroll/reimbursements/{id}/decision` | decide |  |
| GET | `/api/v1/payroll/runs` | runs |  |
| POST | `/api/v1/payroll/runs` | create |  |
| GET | `/api/v1/payroll/runs/{id}` | run_1 |  |
| POST | `/api/v1/payroll/runs/{id}/approve` | approve |  |
| GET | `/api/v1/payroll/runs/{id}/bank-export` | bank |  |
| POST | `/api/v1/payroll/runs/{id}/calculate` | calculate |  |
| POST | `/api/v1/payroll/runs/{id}/cancel` | cancel |  |
| POST | `/api/v1/payroll/runs/{id}/lock` | lock |  |
| POST | `/api/v1/payroll/runs/{id}/return` | returnRun |  |
| POST | `/api/v1/payroll/runs/{id}/submit` | submit |  |

### platform

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/platform/institutions` | institutions |  |
| POST | `/api/v1/platform/institutions` | onboard |  |
| POST | `/api/v1/platform/institutions/{id}/plan` | plan |  |
| POST | `/api/v1/platform/institutions/{id}/status` | status |  |
| GET | `/api/v1/platform/plans` | plans |  |

### public

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/public/demo` | demo |  |
| GET | `/api/v1/public/institutions/{code}/branding` | branding |  |

### reports

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/reports` | catalogue |  |
| GET | `/api/v1/reports/{id}` | run | from, to, campusId |
| GET | `/api/v1/reports/{id}/export` | export | format, from, to, campusId |

### students

| Method | Path | Operation | Query parameters |
|---|---|---|---|
| GET | `/api/v1/students` | list | q, sectionId, classGroupId, status, hosteller, transport, page, size |
| POST | `/api/v1/students` | admit |  |
| GET | `/api/v1/students/my-children` | children |  |
| GET | `/api/v1/students/{id}` | get |  |
| PUT | `/api/v1/students/{id}` | update |  |
| POST | `/api/v1/students/{id}/documents` | document | docType |
| POST | `/api/v1/students/{id}/lifecycle` | lifecycle |  |
| POST | `/api/v1/students/{id}/photo` | photo | x, y, w, h, consent |
| GET | `/api/v1/students/{id}/photo-history` | photoHistory |  |

