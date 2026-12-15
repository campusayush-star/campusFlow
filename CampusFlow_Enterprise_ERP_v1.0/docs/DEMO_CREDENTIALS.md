# Demo credentials

**Password for every demo account: `CampusFlow@Demo1`**

These accounts exist only when `CF_DEMO_MODE=true` (the default for local and demo installs). The production
profile refuses to start with demo mode on, and demo data is never seeded into a production database.
All people, phone numbers and addresses are fictional and every student/employee record is flagged `is_sample`.
Photos are generated illustrations labelled **SAMPLE**, not photographs of real people.

The sign-in page lists these accounts in a picker (institution → account) when demo mode is on.

| Institution | Email | Name | Role(s) | Portal |
|---|---|---|---|---|
| CampusFlow platform | platform@campusflow.test | Platform Operator (demo) | Platform Operator | PLATFORM |
| Kaveri Institute of Engineering & Management | accounts@kaveri.test | Shalini Menon | Accountant / Finance Officer | FINANCE |
| Kaveri Institute of Engineering & Management | admin@kaveri.test | Ashok Reddy | Institution Administrator | ADMIN |
| Kaveri Institute of Engineering & Management | director@kaveri.test | Meenakshi Iyer | Principal / Director | ADMIN |
| Kaveri Institute of Engineering & Management | hr@kaveri.test | Nitin Kulkarni | HR Manager | HR |
| Kaveri Institute of Engineering & Management | parent@kaveri.test | Kiran Reddy | Parent / Guardian | PARENT |
| Kaveri Institute of Engineering & Management | student@kaveri.test | Mahi Reddy | Student | STUDENT |
| Kaveri Institute of Engineering & Management | teacher@kaveri.test | Suresh Singh | Faculty / Teacher | TEACHER |
| Kaveri Institute of Engineering & Management | warden@kaveri.test | Rekha Nair | Hostel Warden | ADMIN |
| Pinnacle Coaching Academy | admin@pinnacle.test | Nidhi Jain | Accountant / Finance Officer, HR Manager, Institution Administrator | ADMIN |
| Pinnacle Coaching Academy | director@pinnacle.test | Gaurav Mehta | Principal / Director | ADMIN |
| Pinnacle Coaching Academy | parent@pinnacle.test | Harish Srivastava | Parent / Guardian | PARENT |
| Pinnacle Coaching Academy | student@pinnacle.test | Shaurya Srivastava | Student | STUDENT |
| Pinnacle Coaching Academy | teacher@pinnacle.test | Vandana Tripathi | Faculty / Teacher | TEACHER |
| Sunrise Valley Public School | accounts@sunrise.test | Ritu Agarwal | Accountant / Finance Officer | FINANCE |
| Sunrise Valley Public School | admin@sunrise.test | Alok Srivastava | Institution Administrator | ADMIN |
| Sunrise Valley Public School | admissions@sunrise.test | Swati Rastogi | Admission Counsellor | ADMIN |
| Sunrise Valley Public School | driver@sunrise.test | Ramesh Yadav | Driver / Conductor | STAFF |
| Sunrise Valley Public School | exams@sunrise.test | Pradeep Chaturvedi | Examination Controller | ADMIN |
| Sunrise Valley Public School | hod@sunrise.test | Kiran Nair | Faculty / Teacher, Head of Department | ADMIN |
| Sunrise Valley Public School | hr@sunrise.test | Naveen Mishra | HR Manager | HR |
| Sunrise Valley Public School | library@sunrise.test | Geeta Pandey | Librarian | ADMIN |
| Sunrise Valley Public School | parent@sunrise.test | Vandana Reddy | Parent / Guardian | PARENT |
| Sunrise Valley Public School | principal@sunrise.test | Vandana Saxena | Principal / Director | ADMIN |
| Sunrise Valley Public School | staff@sunrise.test | Lata Devi | Non-teaching Staff | STAFF |
| Sunrise Valley Public School | student@sunrise.test | Arnav Reddy | Student | STUDENT |
| Sunrise Valley Public School | teacher@sunrise.test | Swati Chauhan | Faculty / Teacher | TEACHER |
| Sunrise Valley Public School | transport@sunrise.test | Harish Yadav | Transport Manager | ADMIN |
| Sunrise Valley Public School | warden@sunrise.test | Seema Tiwari | Hostel Warden | ADMIN |

Additional teacher logins without a picker entry (same password): `teacher1, 2, 5, 6, 7, 8, 9, 10 @sunrise.test`,
`teacher1, 3, 4, 5, 6, 7 @kaveri.test` and `teacher2, 3, 4 @pinnacle.test` (numbers follow the seeded staff list).

## The three demo institutions

| Code | Institution | Type | Campuses | Students | Staff | Notes |
|---|---|---|---|---|---|---|
| SVPS | Sunrise Valley Public School | K-12 school | 2 | 84 | 27 | Full showcase: automation workflows switched on (SMS/WhatsApp go to the mock senders), live attendance, fee payments, payroll Oct/Nov locked |
| KIEM | Kaveri Institute of Engineering & Management | College | 1 | 30 | 13 | Departments, hostel; automation left OFF (default for a new institution) |
| PCA | Pinnacle Coaching Academy | Coaching centre | 1 | 30 | 7 | Small team with one person holding several roles; automation OFF |

## Suggested walkthroughs

| Try | Sign in as | Where |
|---|---|---|
| Admin command centre, configurable widgets | admin@sunrise.test | Overview → Customise |
| Edit the permission matrix, suspend a user, reset a password | admin@sunrise.test | Access |
| Live class attendance with photos | teacher@sunrise.test (or teacher2@) | Attendance → Mark attendance |
| Pay a fee through the sandbox gateway, get a receipt | parent@sunrise.test | Fees |
| Two children under one parent | parent@kaveri.test / parent@sunrise.test | Child switcher on the family pages |
| Payroll maker-checker (HR prepares, principal approves and locks) | hr@sunrise.test then principal@sunrise.test | Payroll |
| Expense voucher maker-checker | accounts@sunrise.test then principal@sunrise.test | Finance |
| Automation Studio (workflows, delivery log, templates) | admin@sunrise.test | Automation, Communication |
| Tenant isolation | admin@kaveri.test | Students: only Kaveri records are visible |
| Platform operator: tenants, plans, demo reset | platform@campusflow.test | Platform |

## Reset the demo

`./scripts/reset-demo.sh` (or Platform → Reset demo data as platform@campusflow.test) wipes and re-seeds all three
demo institutions. It is refused when demo mode is off.
