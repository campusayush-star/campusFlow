package com.campusflow.demo;

import com.campusflow.access.AccessControlService;
import com.campusflow.attendance.AttendanceService;
import com.campusflow.auth.PrincipalLoader;
import com.campusflow.automation.AutomationScheduler;
import com.campusflow.automation.AutomationService;
import com.campusflow.common.CampusFlowProperties;
import com.campusflow.common.crypto.FieldEncryptor;
import com.campusflow.common.security.CampusFlowAuthentication;
import com.campusflow.common.security.CurrentUser;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.demo.DemoSpecs.*;
import com.campusflow.examination.ExamService;
import com.campusflow.fees.FeeService;
import com.campusflow.fees.PaymentService;
import com.campusflow.hrms.EmployeeService;
import com.campusflow.hrms.LeaveService;
import com.campusflow.institution.InstitutionDefaults;
import com.campusflow.learning.LearningService;
import com.campusflow.payroll.PayrollService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;

/**
 * Generates the demonstration environment: three fictional institutions,
 * every role, and several months of realistic activity. All people are
 * fictional, photos are locally generated illustrations flagged is_sample,
 * contact details use reserved example domains, and all payments go through
 * the sandbox / counter paths (no real transaction is simulated as real).
 *
 * Bulk history is inserted directly; business flows that matter (fee
 * allocation, counter collections, sandbox payment, payroll with maker-checker,
 * marks entry/approval/publication, leave, attendance with absence alerts,
 * automation) run through the real services under the identity of the demo
 * user who would perform them.
 */
@Component
@Order(10)
public class DemoDataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final LocalTime[][] PERIODS = {
            {LocalTime.of(8, 0), LocalTime.of(8, 45)}, {LocalTime.of(8, 50), LocalTime.of(9, 35)}, {LocalTime.of(9, 40), LocalTime.of(10, 25)},
            {LocalTime.of(10, 45), LocalTime.of(11, 30)}, {LocalTime.of(11, 35), LocalTime.of(12, 20)}, {LocalTime.of(12, 25), LocalTime.of(13, 10)}};

    private final JdbcClient jdbc;
    private final CampusFlowProperties props;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;
    private final AccessControlService access;
    private final InstitutionDefaults defaults;
    private final PrincipalLoader principals;
    private final FieldEncryptor encryptor;
    private final FeeService fees;
    private final PaymentService payments;
    private final PayrollService payroll;
    private final ExamService exams;
    private final LeaveService leave;
    private final LearningService learning;
    private final AttendanceService attendance;
    private final AutomationService automation;
    private final AutomationScheduler scheduler;
    private final EmployeeService employees;

    private String passwordHash;

    public DemoDataSeeder(JdbcClient jdbc, CampusFlowProperties props, PasswordEncoder encoder, PlatformTransactionManager tm,
                          AccessControlService access, InstitutionDefaults defaults, PrincipalLoader principals, FieldEncryptor encryptor,
                          FeeService fees, PaymentService payments, PayrollService payroll, ExamService exams, LeaveService leave,
                          LearningService learning, AttendanceService attendance, AutomationService automation, AutomationScheduler scheduler,
                          EmployeeService employees) {
        this.jdbc = jdbc;
        this.props = props;
        this.encoder = encoder;
        this.tx = new TransactionTemplate(tm);
        this.access = access;
        this.defaults = defaults;
        this.principals = principals;
        this.encryptor = encryptor;
        this.fees = fees;
        this.payments = payments;
        this.payroll = payroll;
        this.exams = exams;
        this.leave = leave;
        this.learning = learning;
        this.attendance = attendance;
        this.automation = automation;
        this.scheduler = scheduler;
        this.employees = employees;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.demo().enabled() || !props.demo().seedOnStartup()) return;
        Long count = TenantContext.asSystem(() -> jdbc.sql("SELECT count(*) FROM institution").query(Long.class).single());
        if (count > 0) {
            log.info("Demo seed skipped: institutions already exist");
            return;
        }
        seedAll();
    }

    /** Seeds every demo institution. Caller must make sure the database is empty. */
    public synchronized List<Map<String, Object>> seedAll() {
        long t0 = System.currentTimeMillis();
        passwordHash = encoder.encode(DemoSpecs.PASSWORD);
        TenantContext.asSystem(() -> tx.executeWithoutResult(s -> seedPlatform()));
        List<Map<String, Object>> summary = new ArrayList<>();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        for (Inst spec : DemoSpecs.all(today)) {
            summary.add(new InstitutionSeed(spec, today, new Random(spec.code().hashCode())).seed());
        }
        log.info("Demo data seeded in {} ms: {}", System.currentTimeMillis() - t0, summary);
        return summary;
    }

    private void seedPlatform() {
        UUID role = jdbc.sql("INSERT INTO role (institution_id, code, name, description, portal, is_system) VALUES (NULL,'PLATFORM_OPERATOR','Platform Operator','Manages tenants, plans and platform health. Cannot open institutional records.','PLATFORM',true) RETURNING id")
                .query(UUID.class).single();
        jdbc.sql("INSERT INTO role_permission (role_id, permission_code, institution_id, scope) VALUES (?, 'platform.manage', NULL, 'ALL')").param(role).update();
        UUID user = jdbc.sql("INSERT INTO app_user (institution_id, email, password_hash, full_name) VALUES (NULL, 'platform@campusflow.test', ?, 'Platform Operator (demo)') RETURNING id")
                .param(passwordHash).query(UUID.class).single();
        jdbc.sql("INSERT INTO user_role (user_id, role_id, institution_id) VALUES (?,?,NULL)").params(user, role).update();
    }

    /** Runs work as a seeded user: tenant scope + security context, exactly like an API request from that user. */
    <T> T as(UUID userId, Supplier<T> work) {
        UUID inst = TenantContext.asSystem(() -> jdbc.sql("SELECT institution_id FROM app_user WHERE id = ?").param(userId).query(UUID.class).single());
        CurrentUser cu = TenantContext.asSystem(() -> principals.load(userId));
        var previous = SecurityContextHolder.getContext();
        var ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(new CampusFlowAuthentication(cu, null, List.of()));
        SecurityContextHolder.setContext(ctx);
        try {
            return TenantContext.asTenant(inst, work);
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    void asRun(UUID userId, Runnable work) { as(userId, () -> { work.run(); return null; }); }

    // =====================================================================
    private final class InstitutionSeed {
        final Inst spec;
        final LocalDate today;
        final Random r;
        UUID inst, year;
        final Map<String, UUID> campus = new HashMap<>(), dept = new HashMap<>(), roles = new HashMap<>(), users = new HashMap<>();
        final Map<String, UUID> subjects = new HashMap<>();             // code -> id
        final Map<String, UUID> teacherFor = new HashMap<>();           // campus|subject -> employee
        final Map<UUID, UUID> userOfEmployee = new HashMap<>();
        final Map<String, UUID> staffByEmail = new HashMap<>();         // email local -> employee
        final List<UUID> allEmployees = new ArrayList<>();
        final List<SectionInfo> sections = new ArrayList<>();
        final Map<UUID, Double> ability = new HashMap<>();
        final Map<UUID, String> payer = new HashMap<>();
        UUID shiftId, demoStudent, demoSibling, demoGuardian, gradingScheme;
        int studentSeq = 0;

        record SectionInfo(UUID id, String label, String className, UUID classGroupId, String campus, List<String[]> subjects, List<UUID> students) {}

        InstitutionSeed(Inst spec, LocalDate today, Random r) {
            this.spec = spec;
            this.today = today;
            this.r = r;
        }

        Map<String, Object> seed() {
            TenantContext.asSystem(() -> tx.executeWithoutResult(s -> createInstitution()));
            TenantContext.asTenant(inst, () -> tx.executeWithoutResult(s -> {
                createStructure();
                createStaff();
                createTimetable();
                createStudents();
                createFeeStructures();
            }));
            UUID adminUser = users.get("admin");
            // Fee allocation and counter collections through the real services
            asRun(adminUser, () -> tx.executeWithoutResult(s -> {
                for (var sec : sections) for (UUID st : sec.students()) fees.allocateForStudent(st, year);
            }));
            UUID collector = users.getOrDefault("accounts", adminUser);
            asRun(collector, () -> tx.executeWithoutResult(s -> collectHistoricFees()));
            TenantContext.asTenant(inst, () -> tx.executeWithoutResult(s -> {
                studentAttendanceHistory();
                staffAttendanceHistory();
                leaveHistory();
                learningData();
                operations();
                financeData();
                communicationData();
            }));
            salaries();
            payrollHistory();
            examinations();
            if (spec.showcase()) liveShowcase();
            else asRun(adminUser, () -> fees.applyLateFines(today));
            int students = sections.stream().mapToInt(x -> x.students().size()).sum();
            return Map.of("institution", spec.code(), "students", students, "employees", allEmployees.size(), "sections", sections.size());
        }

        // ------------------------------------------------------------ tenancy
        void createInstitution() {
            UUID plan = jdbc.sql("SELECT id FROM subscription_plan WHERE code = ?").param(spec.plan()).query(UUID.class).single();
            inst = jdbc.sql("""
                    INSERT INTO institution (code, name, legal_name, institution_type, plan_id, status, city, state, phone, email, website, brand_color)
                    VALUES (?,?,?,?,?,'ACTIVE',?,?,?,?,?,'#762D45') RETURNING id""")
                    .params(spec.code(), spec.name(), spec.name() + " (demo)", spec.type(), plan, spec.city(), spec.state(), "+91 00000 00000",
                            "office@" + spec.domain(), "https://" + spec.domain()).query(UUID.class).single();
            for (Campus c : spec.campuses()) {
                campus.put(c.code(), jdbc.sql("INSERT INTO campus (institution_id, code, name, address, latitude, longitude) VALUES (?,?,?,?,?,?) RETURNING id")
                        .params(inst, c.code(), c.name(), c.name() + ", " + spec.city(), BigDecimal.valueOf(c.lat()), BigDecimal.valueOf(c.lng())).query(UUID.class).single());
            }
            LocalDate ys = spec.yearStart();
            year = jdbc.sql("INSERT INTO academic_year (institution_id, name, start_date, end_date, is_current) VALUES (?,?,?,?,true) RETURNING id")
                    .params(inst, ys.getYear() + "-" + String.valueOf(ys.getYear() + 1).substring(2), ys, ys.plusYears(1).minusDays(1)).query(UUID.class).single();
            jdbc.sql("INSERT INTO academic_year (institution_id, name, start_date, end_date, is_current) VALUES (?,?,?,?,false)")
                    .params(inst, (ys.getYear() - 1) + "-" + String.valueOf(ys.getYear()).substring(2), ys.minusYears(1), ys.minusDays(1)).update();
            TenantContext.asTenant(inst, () -> {
                roles.putAll(access.installDefaultRoles(inst));
                defaults.install(inst);
            });
        }

        UUID user(String local, String fullName, String phone, List<String> roleCodes, UUID campusRestriction) {
            String email = local.contains("@") ? local : local + "@" + spec.domain();
            UUID id = jdbc.sql("INSERT INTO app_user (institution_id, email, password_hash, full_name, phone) VALUES (?,?,?,?,?) RETURNING id")
                    .params(inst, email, passwordHash, fullName, phone).query(UUID.class).single();
            for (String rc : roleCodes) {
                jdbc.sql("INSERT INTO user_role (user_id, role_id, institution_id, campus_id) VALUES (?,?,?,?)").params(id, roles.get(rc), inst, campusRestriction).update();
            }
            if (!local.contains("@")) users.put(local, id);
            return id;
        }

        // ---------------------------------------------------------- structure
        void createStructure() {
            for (String[] d : spec.departments()) {
                dept.put(d[0], jdbc.sql("INSERT INTO department (institution_id, code, name) VALUES (?,?,?) RETURNING id").params(inst, d[0], d[1]).query(UUID.class).single());
            }
            for (Program p : spec.programs()) {
                UUID pid = jdbc.sql("INSERT INTO program (institution_id, department_id, code, name, level, duration_terms) VALUES (?,?,?,?,?,?) RETURNING id")
                        .params(inst, dept.get(p.deptCode()), p.code(), p.name(), p.level(), "UG".equals(p.level()) ? 8 : "PG".equals(p.level()) ? 4 : 2).query(UUID.class).single();
                for (String[] s : p.subjects()) {
                    subjects.computeIfAbsent(s[0], k -> jdbc.sql("INSERT INTO subject (institution_id, code, name, subject_type) VALUES (?,?,?,'THEORY') RETURNING id")
                            .params(inst, s[0], s[1]).query(UUID.class).single());
                }
                for (ClassGroup cg : p.classes()) {
                    UUID cgid = jdbc.sql("INSERT INTO class_group (institution_id, program_id, name, sequence) VALUES (?,?,?,?) RETURNING id")
                            .params(inst, pid, cg.name(), cg.seq()).query(UUID.class).single();
                    for (String[] s : cg.sections()) {
                        UUID sid = jdbc.sql("INSERT INTO section (institution_id, campus_id, class_group_id, academic_year_id, name, capacity, room) VALUES (?,?,?,?,?,?,?) RETURNING id")
                                .params(inst, campus.get(s[1]), cgid, year, s[0], 40, "R-" + cg.seq() + s[0].charAt(0)).query(UUID.class).single();
                        sections.add(new SectionInfo(sid, cg.name() + " " + s[0], cg.name(), cgid, s[1], p.subjects(), new ArrayList<>()));
                    }
                }
            }
            shiftId = jdbc.sql("INSERT INTO shift (institution_id, name, start_time, end_time, grace_minutes, break_minutes, half_day_minutes, weekly_offs) VALUES (?,?,?,?,10,30,240,'SUN') RETURNING id")
                    .params(inst, "General shift", LocalTime.of(8, 0), LocalTime.of(15, 0)).query(UUID.class).single();
            for (Campus c : spec.campuses()) {
                jdbc.sql("INSERT INTO geofence (institution_id, campus_id, name, latitude, longitude, radius_m) VALUES (?,?,?,?,?,200)")
                        .params(inst, campus.get(c.code()), c.name() + " boundary", BigDecimal.valueOf(c.lat()), BigDecimal.valueOf(c.lng())).update();
            }
            int y = spec.yearStart().getYear();
            for (Object[] h : new Object[][]{{LocalDate.of(y, 8, 15), "Independence Day"}, {LocalDate.of(y, 10, 2), "Gandhi Jayanti"},
                    {LocalDate.of(y, 10, 20), "Dussehra (demo calendar)"}, {LocalDate.of(y, 11, 9), "Diwali (demo calendar)"},
                    {LocalDate.of(y, 12, 25), "Christmas"}, {LocalDate.of(y + 1, 1, 26), "Republic Day"}}) {
                jdbc.sql("INSERT INTO holiday (institution_id, holiday_date, name) VALUES (?,?,?) ON CONFLICT DO NOTHING").params(inst, h[0], h[1]).update();
            }
        }

        boolean workday(LocalDate d) {
            return d.getDayOfWeek() != DayOfWeek.SUNDAY
                    && jdbc.sql("SELECT count(*) FROM holiday WHERE holiday_date = ?").param(d).query(Long.class).single() == 0;
        }

        // -------------------------------------------------------------- staff
        UUID employee(String first, String last, String gender, String category, String designation, String deptCode, String campusCode,
                      UUID manager, LocalDate joining) {
            UUID des = jdbc.sql("INSERT INTO designation (institution_id, name, staff_category) VALUES (?,?,?) ON CONFLICT (institution_id, name) DO UPDATE SET name = EXCLUDED.name RETURNING id")
                    .params(inst, designation, category).query(UUID.class).single();
            int n = allEmployees.size() + 1;
            String avatar = "sample:staff/" + ("FEMALE".equals(gender) ? "f" : "m") + String.format("%02d", 1 + (n % 8)) + ".svg";
            UUID id = jdbc.sql("""
                    INSERT INTO employee (institution_id, campus_id, employee_code, first_name, last_name, email, phone, date_of_birth, gender, staff_category,
                      department_id, designation_id, reporting_manager_id, employment_type, joining_date, work_location, photo_key, bank_account_enc, bank_ifsc, pan_masked,
                      emergency_contact_name, emergency_contact_phone, is_sample)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,true) RETURNING id""")
                    .params(inst, campus.get(campusCode), String.format("EMP%04d", n), first, last,
                            (first + "." + last).toLowerCase().replace(' ', '.') + n + "@example.org", String.format("+91 00000 1%04d", n),
                            LocalDate.of(1970 + r.nextInt(28), 1 + r.nextInt(12), 1 + r.nextInt(27)), gender, category, dept.get(deptCode), des, manager,
                            n % 9 == 0 ? "CONTRACT" : "PERMANENT", joining, campusCode, avatar,
                            encryptor.encrypt("DEMO" + String.format("%010d", r.nextInt(1_000_000_000))), "DEMO0001234", "XXXXX" + (1000 + r.nextInt(8999)) + "X",
                            DemoNames.pick(r, DemoNames.WOMEN) + " " + last, String.format("+91 00000 2%04d", n))
                    .query(UUID.class).single();
            jdbc.sql("INSERT INTO employee_shift (institution_id, employee_id, shift_id, effective_from) VALUES (?,?,?,?)").params(inst, id, shiftId, joining).update();
            for (var lt : jdbc.sql("SELECT id, code, annual_quota FROM leave_type").query().listOfRows()) {
                jdbc.sql("INSERT INTO leave_balance (institution_id, employee_id, leave_type_id, year, allocated, used) VALUES (?,?,?,?,?,0)")
                        .params(inst, id, lt.get("id"), today.getYear(), lt.get("annual_quota")).update();
            }
            allEmployees.add(id);
            return id;
        }

        void createStaff() {
            UUID head = null;
            for (Staff s : spec.staff()) {
                UUID e = employee(s.first(), s.last(), s.gender(), s.category(), s.designation(), s.deptCode(), s.campus(), head,
                        spec.yearStart().minusYears(1 + r.nextInt(8)));
                if (head == null) head = e;
                if (s.email() != null) {
                    UUID u = user(s.email(), s.first() + " " + s.last(), null, s.roles(), null);
                    jdbc.sql("UPDATE employee SET user_id = ? WHERE id = ?").params(u, e).update();
                    userOfEmployee.put(e, u);
                    staffByEmail.put(s.email(), e);
                }
            }
            if (head != null) jdbc.sql("UPDATE employee SET reporting_manager_id = NULL WHERE id = ?").param(head).update();
            // One teacher per campus and subject. The demo teacher teaches the demo subject on the first campus.
            String firstCampus = spec.campuses().get(0).code();
            int t = 0;
            for (Campus c : spec.campuses()) {
                Set<String> codes = new LinkedHashSet<>();
                for (var sec : sections) if (sec.campus().equals(c.code())) for (String[] sub : sec.subjects()) codes.add(sub[0]);
                for (String code : codes) {
                    boolean female = r.nextBoolean();
                    String first = DemoNames.pick(r, female ? DemoNames.WOMEN : DemoNames.MEN);
                    String last = DemoNames.pick(r, DemoNames.SURNAMES);
                    String deptCode = spec.programs().stream().filter(p -> p.subjects().stream().anyMatch(x -> x[0].equals(code))).findFirst().orElseThrow().deptCode();
                    if (!dept.containsKey(deptCode)) deptCode = spec.departments().get(0)[0];
                    UUID e = employee(first, last, female ? "FEMALE" : "MALE", "TEACHING", spec.type().equals("SCHOOL") ? "TGT Teacher" : spec.type().equals("COLLEGE") ? "Assistant Professor" : "Faculty",
                            deptCode, c.code(), head, spec.yearStart().minusYears(1 + r.nextInt(10)));
                    teacherFor.put(c.code() + "|" + code, e);
                    t++;
                    boolean demo = c.code().equals(firstCampus) && code.equals(spec.demoSubject());
                    boolean hod = spec.showcase() && c.code().equals(firstCampus) && code.equals("SCI");
                    String local = demo ? "teacher" : hod ? "hod" : "teacher" + t;
                    List<String> rc = hod ? List.of("TEACHER", "HOD") : List.of("TEACHER");
                    UUID u = user(local, first + " " + last, null, rc, hod ? campus.get(c.code()) : null);
                    jdbc.sql("UPDATE employee SET user_id = ? WHERE id = ?").params(u, e).update();
                    userOfEmployee.put(e, u);
                    staffByEmail.put(local, e);
                }
            }
        }

        // ---------------------------------------------------------- timetable
        void createTimetable() {
            Set<String> busy = new HashSet<>();
            Map<String, Integer> campusIndex = new HashMap<>();
            for (var sec : sections) {
                int idx = campusIndex.merge(sec.campus(), 1, Integer::sum) - 1;
                List<String[]> subs = sec.subjects();
                for (String[] sub : subs) {
                    jdbc.sql("INSERT INTO teaching_assignment (institution_id, employee_id, section_id, subject_id) VALUES (?,?,?,?)")
                            .params(inst, teacherFor.get(sec.campus() + "|" + sub[0]), sec.id(), subjects.get(sub[0])).update();
                }
                for (int day = 1; day <= 6; day++) {
                    for (int p = 0; p < PERIODS.length; p++) {
                        String[] sub = subs.get((p + day + idx) % subs.size());
                        UUID teacher = teacherFor.get(sec.campus() + "|" + sub[0]);
                        if (!busy.add(teacher + "|" + day + "|" + p)) continue;      // keep the timetable conflict-free
                        jdbc.sql("INSERT INTO timetable_slot (institution_id, section_id, subject_id, employee_id, day_of_week, period_no, start_time, end_time, room) VALUES (?,?,?,?,?,?,?,?,?)")
                                .params(inst, sec.id(), subjects.get(sub[0]), teacher, day, p + 1, PERIODS[p][0], PERIODS[p][1], null).update();
                    }
                }
            }
            // Class teachers: the demo teacher owns the demo section
            String[] demo = spec.demoSection().split("\\|");
            List<UUID> teachers = new ArrayList<>(teacherFor.values());
            int i = 0;
            for (var sec : sections) {
                UUID ct = sec.className().equals(demo[0]) && sec.label().endsWith(" " + demo[1]) ? staffByEmail.get("teacher")
                        : teacherFor.get(sec.campus() + "|" + sec.subjects().get(i++ % sec.subjects().size())[0]);
                if (ct == null) ct = teachers.get(0);
                jdbc.sql("UPDATE section SET class_teacher_employee_id = ? WHERE id = ?").params(ct, sec.id()).update();
            }
        }

        SectionInfo demoSection() {
            String[] demo = spec.demoSection().split("\\|");
            return sections.stream().filter(s -> s.className().equals(demo[0]) && s.label().endsWith(" " + demo[1])).findFirst().orElse(sections.get(0));
        }

        // ----------------------------------------------------------- students
        void createStudents() {
            SectionInfo demo = demoSection();
            int clsIndex = 0;
            for (var sec : sections) {
                ClassGroup cg = spec.programs().stream().flatMap(p -> p.classes().stream()).filter(c -> c.name().equals(sec.className())).findFirst().orElseThrow();
                int roll = 0;
                for (int k = 0; k < spec.studentsPerSection(); k++) {
                    roll++;
                    boolean female = r.nextBoolean();
                    String first = DemoNames.pick(r, female ? DemoNames.GIRLS : DemoNames.BOYS);
                    String last = DemoNames.pick(r, DemoNames.SURNAMES);
                    boolean isDemo = sec == demo && k == 0;
                    boolean isSibling = sec != demo && demoGuardian != null && demoSibling == null && sec.className().equals(sections.get(0).className());
                    if (isSibling) last = jdbc.sql("SELECT last_name FROM student WHERE id = ?").param(demoStudent).query(String.class).single();
                    UUID sid = student(sec, cg, first, last, female, roll, k < 2 && !isDemo, k < 2 && !isDemo ? spec.yearStart().plusDays(5) : null);
                    sec.students().add(sid);
                    ability.put(sid, Math.max(25, Math.min(97, 68 + r.nextGaussian() * 14)));
                    double pr = r.nextDouble();
                    payer.put(sid, pr < 0.68 ? "GOOD" : pr < 0.88 ? "LATE" : pr < 0.95 ? "PARTIAL" : "DEFAULTER");
                    UUID guardian;
                    if (isSibling) {
                        guardian = demoGuardian;
                        demoSibling = sid;
                        payer.put(sid, "LATE");
                    } else {
                        guardian = guardian(last, r.nextBoolean());
                    }
                    jdbc.sql("INSERT INTO student_guardian (student_id, guardian_id, institution_id, is_primary) VALUES (?,?,?,true)").params(sid, guardian, inst).update();
                    if (isDemo) {
                        demoStudent = sid;
                        demoGuardian = guardian;
                        payer.put(sid, "GOOD");
                        UUID su = user("student", first + " " + last, null, List.of("STUDENT"), null);
                        jdbc.sql("UPDATE student SET user_id = ?, email = ? WHERE id = ?").params(su, "student@" + spec.domain(), sid).update();
                        var g = jdbc.sql("SELECT full_name FROM guardian WHERE id = ?").param(guardian).query(String.class).single();
                        UUID pu = user("parent", g, null, List.of("PARENT"), null);
                        jdbc.sql("UPDATE guardian SET user_id = ?, email = ? WHERE id = ?").params(pu, "parent@" + spec.domain(), guardian).update();
                    }
                }
                clsIndex++;
            }
            // Concessions (approved before fee allocation so they flow into the fee lines)
            UUID approver = users.get("admin");
            List<UUID> all = sections.stream().flatMap(s -> s.students().stream()).toList();
            String[][] conc = {{"SIBLING", "10", "Second child studying in the institution"}, {"SCHOLARSHIP", "25", "Merit scholarship (top 5% in previous year)"},
                    {"STAFF_WARD", "50", "Ward of a staff member"}};
            for (int i = 0; i < conc.length; i++) {
                UUID st = i == 0 && demoSibling != null ? demoSibling : all.get(3 + i * 7);
                jdbc.sql("INSERT INTO concession (institution_id, student_id, concession_type, percent, reason, status, requested_by, approved_by) VALUES (?,?,?,?,?,'APPROVED',?,?)")
                        .params(inst, st, conc[i][0], new BigDecimal(conc[i][1]), conc[i][2], users.getOrDefault("accounts", approver), approver).update();
            }
            jdbc.sql("INSERT INTO concession (institution_id, student_id, concession_type, percent, reason, status, requested_by) VALUES (?,?,'CONCESSION',15,'Family hardship – documents attached at office','PENDING',?)")
                    .params(inst, all.get(all.size() - 2), users.getOrDefault("accounts", approver)).update();
        }

        UUID student(SectionInfo sec, ClassGroup cg, String first, String last, boolean female, int roll, boolean newAdmission, LocalDate admittedOn) {
            studentSeq++;
            int admYear = newAdmission ? spec.yearStart().getYear() : spec.yearStart().getYear() - 1 - r.nextInt(Math.max(1, Math.min(6, cg.seq())));
            LocalDate admission = admittedOn != null ? admittedOn : LocalDate.of(admYear, 4, 1 + r.nextInt(20));
            boolean hosteller = r.nextDouble() < spec.hostelShare() && sec.campus().equals(spec.campuses().get(0).code());
            boolean transport = !hosteller && r.nextDouble() < spec.transportShare();
            String photo = "sample:students/" + (female ? "g" : "b") + String.format("%02d", 1 + r.nextInt(12)) + ".svg";
            String medical = r.nextDouble() < 0.08 ? encryptor.encrypt(r.nextBoolean() ? "Mild asthma; inhaler carried in school bag" : "Peanut allergy; avoid nut-based snacks") : null;
            UUID id = jdbc.sql("""
                    INSERT INTO student (institution_id, campus_id, admission_no, student_code, first_name, last_name, date_of_birth, gender, address, city,
                      blood_group, house, photo_key, medical_info_enc, lifecycle_status, admission_date, is_hosteller, uses_transport, is_sample)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,'ENROLLED',?,?,?,true) RETURNING id""")
                    .params(inst, campus.get(sec.campus()), String.format("ADM/%d/%05d", admYear, studentSeq), String.format("%s%05d", spec.code(), studentSeq),
                            first, last, LocalDate.of(spec.yearStart().getYear() - cg.baseAge(), 1 + r.nextInt(12), 1 + r.nextInt(27)),
                            female ? "FEMALE" : "MALE", (10 + r.nextInt(180)) + ", Demo Colony", spec.city(),
                            new String[]{"A+", "B+", "O+", "AB+", "O-", "B-"}[r.nextInt(6)],
                            spec.type().equals("SCHOOL") ? new String[]{"Ganga", "Yamuna", "Saraswati", "Narmada"}[r.nextInt(4)] : null,
                            photo, medical, admission, hosteller, transport).query(UUID.class).single();
            jdbc.sql("INSERT INTO enrolment (institution_id, student_id, section_id, academic_year_id, roll_no, start_date) VALUES (?,?,?,?,?,?)")
                    .params(inst, id, sec.id(), year, roll, spec.yearStart()).update();
            jdbc.sql("INSERT INTO student_photo_history (institution_id, student_id, object_key) VALUES (?,?,?)")
                    .params(inst, id, photo).update();
            return id;
        }

        UUID guardian(String last, boolean father) {
            String first = DemoNames.pick(r, father ? DemoNames.MEN : DemoNames.WOMEN);
            int n = r.nextInt(900) + 100;
            // a few numbers end in 0000: the mock SMS/WhatsApp adapters fail these on purpose so retry handling can be seen
            String phone = r.nextDouble() < 0.04 ? "+91 00000 30000" : String.format("+91 00000 %05d", r.nextInt(99999));
            return jdbc.sql("""
                    INSERT INTO guardian (institution_id, full_name, relation, email, phone, occupation, consent_email, consent_sms, consent_whatsapp, data_consent_at)
                    VALUES (?,?,?,?,?,?,true,?,?,now() - interval '200 days') RETURNING id""")
                    .params(inst, first + " " + last, father ? "FATHER" : "MOTHER", (first + "." + last + n).toLowerCase() + "@example.com", phone,
                            new String[]{"Teacher", "Engineer", "Business", "Government service", "Doctor", "Homemaker", "Shopkeeper"}[r.nextInt(7)],
                            r.nextDouble() < 0.7, r.nextDouble() < 0.6).query(UUID.class).single();
        }

        // --------------------------------------------------------------- fees
        void createFeeStructures() {
            Map<String, UUID> policies = new HashMap<>();
            policies.put("Tuition late fine", jdbc.sql("INSERT INTO late_fine_policy (institution_id, name, fine_type, amount, grace_days, max_amount) VALUES (?,?,'DAILY',10,7,500) RETURNING id")
                    .params(inst, "Tuition late fine").query(UUID.class).single());
            policies.put("Transport late fine", jdbc.sql("INSERT INTO late_fine_policy (institution_id, name, fine_type, amount, grace_days) VALUES (?,?,'FIXED',200,10) RETURNING id")
                    .params(inst, "Transport late fine").query(UUID.class).single());
            policies.put("Semester late fine", jdbc.sql("INSERT INTO late_fine_policy (institution_id, name, fine_type, percent, grace_days, max_amount) VALUES (?,?,'PERCENT_MONTHLY',1.5,15,5000) RETURNING id")
                    .params(inst, "Semester late fine").query(UUID.class).single());
            policies.put("Coaching late fine", jdbc.sql("INSERT INTO late_fine_policy (institution_id, name, fine_type, amount, grace_days, max_amount) VALUES (?,?,'DAILY',50,5,1500) RETURNING id")
                    .params(inst, "Coaching late fine").query(UUID.class).single());
            Map<String, UUID> categories = new HashMap<>();
            for (FeeLine f : spec.fees()) {
                UUID cat = categories.computeIfAbsent(f.categoryCode(), k -> jdbc.sql("INSERT INTO fee_category (institution_id, code, name) VALUES (?,?,?) RETURNING id")
                        .params(inst, f.categoryCode(), f.categoryName()).query(UUID.class).single());
                List<Object[]> targets = new ArrayList<>();
                if (f.tuitionByClass()) {
                    for (Program p : spec.programs()) for (ClassGroup cg : p.classes()) {
                        UUID cgid = sections.stream().filter(s -> s.className().equals(cg.name())).findFirst().orElseThrow().classGroupId();
                        targets.add(new Object[]{f.categoryName() + " · " + cg.name(), cgid, cg.tuition()});
                    }
                } else targets.add(new Object[]{f.categoryName(), null, f.fixedAmount()});
                for (Object[] t : targets) {
                    UUID fs = jdbc.sql("""
                            INSERT INTO fee_structure (institution_id, academic_year_id, fee_category_id, name, class_group_id, applicability, amount, late_fine_policy_id)
                            VALUES (?,?,?,?,?,?,?,?) RETURNING id""")
                            .params(inst, year, cat, t[0], t[1], f.applicability(), BigDecimal.valueOf((Integer) t[2]), f.finePolicy() == null ? null : policies.get(f.finePolicy()))
                            .query(UUID.class).single();
                    for (Object[] in : f.installments()) {
                        LocalDate due = spec.yearStart().plusMonths((Integer) in[1]).withDayOfMonth((Integer) in[2]);
                        jdbc.sql("INSERT INTO fee_installment (institution_id, fee_structure_id, label, due_date, percent) VALUES (?,?,?,?,?)")
                                .params(inst, fs, in[0], due, BigDecimal.valueOf((Integer) in[3])).update();
                    }
                }
            }
        }

        /** Families pay through the counter (cash, cheque, bank transfer, card) close to each due date; history is back-dated. */
        void collectHistoricFees() {
            String[] modes = {"CASH", "CHEQUE", "BANK_TRANSFER", "CARD_POS", "CASH", "BANK_TRANSFER"};
            for (var sec : sections) for (UUID st : sec.students()) {
                String profile = payer.get(st);
                var dues = jdbc.sql("""
                        SELECT due_date, sum(amount - concession_amount) AS amount FROM student_fee WHERE student_id = ? AND due_date <= ?
                        GROUP BY due_date ORDER BY due_date""").params(st, today.minusDays(3)).query().listOfRows();
                for (int i = 0; i < dues.size(); i++) {
                    LocalDate due = ((java.sql.Date) dues.get(i).get("due_date")).toLocalDate();
                    BigDecimal amount = (BigDecimal) dues.get(i).get("amount");
                    boolean last = i == dues.size() - 1;
                    boolean pay = switch (profile) {
                        case "GOOD" -> true;
                        case "LATE", "PARTIAL" -> !last;
                        default -> i == 0;
                    };
                    if (st.equals(demoStudent) && last) pay = false;     // leaves one instalment for the live sandbox payment
                    if (!pay) {
                        if ("PARTIAL".equals(profile) && last) amount = amount.divide(BigDecimal.valueOf(2), 0, RoundingMode.DOWN);
                        else continue;
                    }
                    if (amount.signum() <= 0) continue;
                    String mode = modes[r.nextInt(modes.length)];
                    var res = payments.recordCounterPayment(st, amount, mode, mode.equals("CHEQUE") ? "CHQ" + (100000 + r.nextInt(899999)) : null);
                    OffsetDateTime when = due.minusDays(r.nextInt(9)).atTime(9 + r.nextInt(7), r.nextInt(60)).atZone(ZoneId.of("Asia/Kolkata")).toOffsetDateTime();
                    if ("LATE".equals(profile) && r.nextBoolean()) when = when.plusDays(4);
                    if (when.toLocalDate().isAfter(today)) when = today.atTime(10, 0).atZone(ZoneId.of("Asia/Kolkata")).toOffsetDateTime();
                    String ref = (String) res.get("orderRef");
                    jdbc.sql("UPDATE payment_order SET created_at = ?, paid_at = ? WHERE order_ref = ?").params(when, when, ref).update();
                    jdbc.sql("UPDATE payment_transaction SET created_at = ? WHERE payment_order_id = (SELECT id FROM payment_order WHERE order_ref = ?)").params(when, ref).update();
                    jdbc.sql("UPDATE receipt SET issued_at = ? WHERE payment_transaction_id IN (SELECT t.id FROM payment_transaction t JOIN payment_order o ON o.id = t.payment_order_id WHERE o.order_ref = ?)")
                            .params(when, ref).update();
                }
            }
        }

        // --------------------------------------------------------- attendance
        void studentAttendanceHistory() {
            String[] demo = spec.demoSection().split("\\|");
            LocalDate from = today.minusDays(56).isBefore(spec.yearStart()) ? spec.yearStart() : today.minusDays(56);
            Map<UUID, Double> attendRate = new HashMap<>();
            for (var sec : sections) for (UUID st : sec.students()) {
                double x = r.nextDouble();
                attendRate.put(st, x < 0.08 ? 0.66 : x < 0.25 ? 0.86 : 0.95);
            }
            for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
                if (!workday(d)) continue;
                boolean isToday = d.equals(today);
                for (int si = 0; si < sections.size(); si++) {
                    var sec = sections.get(si);
                    if (isToday && (si == 0 || (sec.className().equals(demo[0]) && sec.label().endsWith(" " + demo[1])))) continue; // left for live marking
                    if (isToday && LocalTime.now(ZoneId.of("Asia/Kolkata")).isBefore(LocalTime.of(9, 0))) continue;
                    UUID ct = jdbc.sql("SELECT class_teacher_employee_id FROM section WHERE id = ?").param(sec.id()).query(UUID.class).single();
                    UUID session = jdbc.sql("""
                            INSERT INTO attendance_session (institution_id, section_id, session_date, period_no, taken_by_employee_id, status, submitted_at)
                            VALUES (?,?,?,0,?,'SUBMITTED',?) RETURNING id""")
                            .params(inst, sec.id(), d, ct, d.atTime(8, 20 + r.nextInt(15)).atZone(ZoneId.of("Asia/Kolkata")).toOffsetDateTime()).query(UUID.class).single();
                    for (UUID st : sec.students()) {
                        double p = r.nextDouble();
                        double rate = attendRate.get(st);
                        String status = p < rate ? (r.nextDouble() < 0.04 ? "LATE" : "PRESENT") : (r.nextDouble() < 0.15 ? "EXCUSED" : "ABSENT");
                        jdbc.sql("INSERT INTO attendance_record (institution_id, session_id, student_id, status) VALUES (?,?,?,?)").params(inst, session, st, status).update();
                    }
                }
            }
        }

        void staffAttendanceHistory() {
            LocalDate from = today.withDayOfMonth(1).minusMonths(2);
            ZoneId z = ZoneId.of("Asia/Kolkata");
            UUID demoTeacher = staffByEmail.get("teacher");
            UUID driver = staffByEmail.get("driver");
            boolean pastStart = LocalTime.now(z).isAfter(LocalTime.of(8, 40));
            for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
                if (!workday(d)) continue;
                boolean isToday = d.equals(today);
                for (UUID e : allEmployees) {
                    if (isToday && (!pastStart || e.equals(demoTeacher) || e.equals(driver) || r.nextDouble() < 0.15)) continue;
                    double p = r.nextDouble();
                    if (p < 0.012) continue;   // unmarked day (shows as exception in payroll)
                    String status = p < 0.08 ? "LATE" : p < 0.095 ? "HALF_DAY" : "PRESENT";
                    int late = "LATE".equals(status) ? 12 + r.nextInt(35) : 0;
                    String method = new String[]{"GEOFENCE", "GEOFENCE", "QR", "GEOFENCE", "MANUAL"}[r.nextInt(5)];
                    OffsetDateTime in = d.atTime(7, 48 + r.nextInt(10)).plusMinutes(late).atZone(z).toOffsetDateTime();
                    OffsetDateTime out = isToday ? null : d.atTime("HALF_DAY".equals(status) ? 12 : 15, r.nextInt(40)).atZone(z).toOffsetDateTime();
                    int ot = !isToday && r.nextDouble() < 0.06 ? 60 + r.nextInt(90) : 0;
                    if (ot > 0) out = out.plusMinutes(ot);
                    jdbc.sql("""
                            INSERT INTO staff_attendance (institution_id, employee_id, work_date, check_in_at, check_out_at, method, distance_m, status, late_minutes,
                              overtime_minutes, approval_status, approved_by, remarks) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)""")
                            .params(inst, e, d, in, out, method, "GEOFENCE".equals(method) ? 15 + r.nextInt(150) : null, status, late, ot,
                                    "MANUAL".equals(method) ? (isToday ? "PENDING" : "APPROVED") : "AUTO", "MANUAL".equals(method) && !isToday ? users.get("hr") : null,
                                    "MANUAL".equals(method) ? "Phone location unavailable at gate" : null).update();
                }
            }
        }

        void leaveHistory() {
            var types = jdbc.sql("SELECT id, code FROM leave_type").query().listOfRows();
            Map<String, UUID> type = new HashMap<>();
            for (var t : types) type.put((String) t.get("code"), (UUID) t.get("id"));
            UUID decidedBy = users.getOrDefault("principal", users.getOrDefault("director", users.get("admin")));
            LocalDate monthStart = today.withDayOfMonth(1).minusMonths(2);
            for (UUID e : allEmployees) {
                if (r.nextDouble() > 0.45) continue;
                LocalDate from = monthStart.plusDays(3 + r.nextInt(45));
                if (!from.isBefore(today.minusDays(2))) continue;
                while (!workday(from)) from = from.plusDays(1);
                LocalDate to = r.nextDouble() < 0.6 ? from : from.plusDays(1);
                while (!workday(to)) to = to.plusDays(1);
                String code = r.nextBoolean() ? "CL" : "SL";
                BigDecimal days = BigDecimal.valueOf(to.toEpochDay() - from.toEpochDay() + 1);
                boolean rejected = r.nextDouble() < 0.1;
                jdbc.sql("""
                        INSERT INTO leave_request (institution_id, employee_id, leave_type_id, from_date, to_date, days, reason, status, approver_employee_id, decided_by, decided_at, decision_note)
                        VALUES (?,?,?,?,?,?,?,?,(SELECT reporting_manager_id FROM employee WHERE id = ?),?,?,?)""")
                        .params(inst, e, type.get(code), from, to, days, code.equals("SL") ? "Fever, doctor advised rest" : "Family function",
                                rejected ? "REJECTED" : "APPROVED", e, decidedBy, from.minusDays(2).atStartOfDay().atOffset(ZoneOffset.ofHoursMinutes(5, 30)),
                                rejected ? "Half-yearly invigilation duty on these dates" : null).update();
                if (rejected) continue;
                jdbc.sql("UPDATE leave_balance SET used = used + ? WHERE employee_id = ? AND leave_type_id = ? AND year = ?").params(days, e, type.get(code), from.getYear()).update();
                for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                    jdbc.sql("""
                            INSERT INTO staff_attendance (institution_id, employee_id, work_date, method, status, approval_status, remarks) VALUES (?,?,?,'SYSTEM','ON_LEAVE','AUTO','Approved leave')
                            ON CONFLICT (employee_id, work_date) DO UPDATE SET status = 'ON_LEAVE', check_in_at = NULL, check_out_at = NULL, method = 'SYSTEM', late_minutes = 0, overtime_minutes = 0""")
                            .params(inst, e, d).update();
                }
            }
        }

        // ----------------------------------------------------------- learning
        void learningData() {
            String[][] chapters = {{"Number systems", "Rational numbers", "Exponents and powers"}, {"Algebraic expressions", "Linear equations", "Factorisation"},
                    {"Geometry", "Quadrilaterals", "Mensuration"}, {"Data handling", "Probability", "Graphs"}};
            OffsetDateTime now = OffsetDateTime.now(ZoneId.of("Asia/Kolkata"));
            SectionInfo demo = demoSection();
            for (var sec : sections) {
                for (int s = 0; s < Math.min(2, sec.subjects().size()); s++) {
                    String code = sec == demo && s == 0 ? spec.demoSubject() : sec.subjects().get(s)[0];
                    String subjectName = sec.subjects().stream().filter(x -> x[0].equals(code)).findFirst().map(x -> x[1]).orElse(code);
                    UUID subj = subjects.get(code);
                    UUID teacher = teacherFor.get(sec.campus() + "|" + code);
                    UUID teacherUser = userOfEmployee.get(teacher);
                    // syllabus plan
                    int topicNo = 0;
                    for (int u = 0; u < chapters.length; u++) for (String topic : chapters[u]) {
                        topicNo++;
                        LocalDate planned = spec.yearStart().plusDays(14L * topicNo);
                        String status = planned.isBefore(today.minusDays(10)) ? "COMPLETED" : planned.isBefore(today.plusDays(5)) ? "IN_PROGRESS" : "PENDING";
                        if ("COMPLETED".equals(status) && r.nextDouble() < 0.12) status = "IN_PROGRESS";   // slight lag
                        jdbc.sql("""
                                INSERT INTO syllabus_topic (institution_id, section_id, subject_id, unit_no, chapter, topic, session_type, planned_date, completed_date, status, objectives, updated_by)
                                VALUES (?,?,?,?,?,?,?,?,?,?,?,?)""")
                                .params(inst, sec.id(), subj, u + 1, subjectName + " · Unit " + (u + 1), topic, topicNo % 4 == 0 ? "REVISION" : "LECTURE", planned,
                                        "COMPLETED".equals(status) ? planned.plusDays(r.nextInt(4)) : null, status, "Understand and apply " + topic.toLowerCase(), teacherUser).update();
                    }
                    jdbc.sql("INSERT INTO study_material (institution_id, section_id, subject_id, title, description, material_type, external_url, uploaded_by, published_at) VALUES (?,?,?,?,?,'LINK',?,?,?)")
                            .params(inst, sec.id(), subj, subjectName + " – NCERT textbook chapters", "Official textbook PDFs (external link)",
                                    "https://ncert.nic.in/textbook.php", teacherUser, now.minusDays(40)).update();
                    jdbc.sql("INSERT INTO study_material (institution_id, section_id, subject_id, title, description, material_type, external_url, uploaded_by, published_at) VALUES (?,?,?,?,?,'WORKSHEET',?,?,?)")
                            .params(inst, sec.id(), subj, subjectName + " – revision worksheet", "Practice questions for the coming unit test",
                                    "https://example.org/worksheets/" + code.toLowerCase() + "-revision", teacherUser, now.minusDays(6)).update();
                    // assignments: one evaluated & published, one under evaluation, one upcoming
                    Object[][] plan = {{"Worksheet 1", now.minusDays(24), true}, {"Project: real-life application", now.minusDays(3), false},
                            {"Practice set 4", sec == demo && s == 0 ? now.plusHours(20) : now.plusDays(4), false}};
                    for (Object[] a : plan) {
                        OffsetDateTime due = (OffsetDateTime) a[1];
                        UUID aid = jdbc.sql("""
                                INSERT INTO assignment (institution_id, section_id, subject_id, employee_id, title, instructions, max_marks, due_at, allow_late, rubric, status, results_published, created_at)
                                VALUES (?,?,?,?,?,?,20,?,true,'[{"criterion":"Accuracy","weight":60},{"criterion":"Presentation","weight":40}]'::jsonb,'PUBLISHED',?,?) RETURNING id""")
                                .params(inst, sec.id(), subj, teacher, subjectName + " – " + a[0], "Answer all questions. Show your working. Upload a clear PDF or photo.", due, a[2], due.minusDays(7))
                                .query(UUID.class).single();
                        boolean past = due.isBefore(now);
                        for (UUID st : sec.students()) {
                            double p = r.nextDouble();
                            if (st.equals(demoStudent) && !past) continue;        // the demo student still has this to do
                            if (!past && p > 0.35) continue;
                            if (past && p > 0.9) continue;                         // missing submission
                            boolean late = past && p > 0.78;
                            OffsetDateTime at = late ? due.plusHours(5 + r.nextInt(30)) : due.minusHours(2 + r.nextInt(70));
                            String status;
                            BigDecimal marks = null;
                            String feedback = null;
                            if (Boolean.TRUE.equals(a[2])) {
                                status = "EVALUATED";
                                marks = BigDecimal.valueOf(Math.round(Math.min(20, Math.max(4, ability.get(st) / 5 + r.nextGaussian() * 2))));
                                feedback = marks.intValue() >= 15 ? "Well done." : "Revise the steps; see comments in class.";
                            } else if (past) {
                                status = p < 0.3 ? "EVALUATED" : p < 0.36 ? "RESUBMISSION_REQUIRED" : late ? "LATE" : "SUBMITTED";
                                if ("EVALUATED".equals(status)) marks = BigDecimal.valueOf(Math.round(Math.min(20, Math.max(5, ability.get(st) / 5))));
                                if ("RESUBMISSION_REQUIRED".equals(status)) feedback = "Upload is unreadable – please resubmit a clearer scan.";
                            } else status = "SUBMITTED";
                            jdbc.sql("""
                                    INSERT INTO assignment_submission (institution_id, assignment_id, student_id, submitted_at, text_answer, is_late, status, marks, feedback, evaluated_by, evaluated_at)
                                    VALUES (?,?,?,?,?,?,?,?,?,?,?)""")
                                    .params(inst, aid, st, at, "Submitted answer (demo)", late, status, marks, feedback,
                                            marks != null || feedback != null ? teacherUser : null, marks != null || feedback != null ? at.plusDays(1) : null).update();
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------- operations
        void operations() {
            List<UUID> all = sections.stream().flatMap(s -> s.students().stream()).toList();
            UUID mainCampus = campus.get(spec.campuses().get(0).code());
            UUID warden = staffByEmail.get("warden");
            // Hostels
            var hostellers = jdbc.sql("SELECT id, gender FROM student WHERE is_hosteller ORDER BY admission_no").query().listOfRows();
            if (!hostellers.isEmpty() || spec.hostelShare() > 0) {
                UUID boys = jdbc.sql("INSERT INTO hostel (institution_id, campus_id, name, gender_policy, warden_employee_id) VALUES (?,?,?,?,?) RETURNING id")
                        .params(inst, mainCampus, spec.type().equals("SCHOOL") ? "Ganga Boys Hostel" : "Cauvery Men's Hostel", "BOYS", warden).query(UUID.class).single();
                UUID girls = jdbc.sql("INSERT INTO hostel (institution_id, campus_id, name, gender_policy, warden_employee_id) VALUES (?,?,?,?,?) RETURNING id")
                        .params(inst, mainCampus, spec.type().equals("SCHOOL") ? "Yamuna Girls Hostel" : "Kabini Women's Hostel", "GIRLS", warden).query(UUID.class).single();
                Map<UUID, List<UUID>> rooms = new HashMap<>();
                for (UUID h : List.of(boys, girls)) {
                    List<UUID> list = new ArrayList<>();
                    for (int i = 1; i <= 8; i++) list.add(jdbc.sql("INSERT INTO hostel_room (institution_id, hostel_id, room_no, floor, capacity, room_type) VALUES (?,?,?,?,?,?) RETURNING id")
                            .params(inst, h, (i <= 4 ? "1" : "2") + String.format("%02d", i), i <= 4 ? 1 : 2, i % 3 == 0 ? 3 : 2, i % 3 == 0 ? "THREE_SHARING" : "TWO_SHARING").query(UUID.class).single());
                    rooms.put(h, list);
                }
                int bi = 0, gi = 0;
                for (var h : hostellers) {
                    boolean female = "FEMALE".equals(h.get("gender"));
                    int idx = female ? gi++ : bi++;
                    List<UUID> list = rooms.get(female ? girls : boys);
                    UUID room = list.get((idx / 2) % list.size());
                    jdbc.sql("INSERT INTO hostel_allocation (institution_id, room_id, student_id, bed_label, meal_plan, check_in_date) VALUES (?,?,?,?,?,?) ON CONFLICT DO NOTHING")
                            .params(inst, room, h.get("id"), idx % 2 == 0 ? "A" : "B", r.nextDouble() < 0.7 ? "VEG" : "NON_VEG", spec.yearStart().plusDays(1)).update();
                }
            }
            // Transport
            var riders = jdbc.sql("SELECT id FROM student WHERE uses_transport ORDER BY admission_no").query(UUID.class).list();
            if (!riders.isEmpty()) {
                String[][] routes = spec.type().equals("SCHOOL")
                        ? new String[][]{{"R1", "Civil Lines – Katra – George Town"}, {"R2", "Jhusi – Naini Bridge – Civil Lines"}, {"R3", "Phaphamau – Teliyarganj – Civil Lines"}}
                        : new String[][]{{"K1", "Silk Board – Electronic City – Campus"}};
                List<UUID[]> stops = new ArrayList<>();
                int vi = 0;
                for (String[] rt : routes) {
                    vi++;
                    UUID v = jdbc.sql("INSERT INTO vehicle (institution_id, registration_no, vehicle_type, capacity, insurance_valid_until, fitness_valid_until, permit_valid_until) VALUES (?,?,'BUS',?,?,?,?) RETURNING id")
                            .params(inst, "DEMO-" + spec.code() + "-" + (1000 + vi), 32 + vi * 4, vi == 1 ? today.plusDays(18) : today.plusMonths(7), today.plusMonths(4 + vi), today.plusMonths(10)).query(UUID.class).single();
                    UUID driverE = vi == 1 ? staffByEmail.get("driver") : null;
                    UUID route = jdbc.sql("INSERT INTO transport_route (institution_id, code, name, vehicle_id, driver_employee_id) VALUES (?,?,?,?,?) RETURNING id")
                            .params(inst, rt[0], rt[1], v, driverE).query(UUID.class).single();
                    String[] names = rt[1].split(" – ");
                    for (int i = 0; i < names.length; i++) {
                        UUID st = jdbc.sql("INSERT INTO route_stop (institution_id, route_id, name, sequence, pickup_time, drop_time) VALUES (?,?,?,?,?,?) RETURNING id")
                                .params(inst, route, names[i] + " stop", i + 1, LocalTime.of(6, 50).plusMinutes(12L * i), LocalTime.of(14, 40).minusMinutes(12L * i)).query(UUID.class).single();
                        if (i < names.length - 1) stops.add(new UUID[]{route, st});
                    }
                    for (int k = 0; k < 6; k++) jdbc.sql("INSERT INTO vehicle_log (institution_id, vehicle_id, log_type, log_date, amount, odometer_km, notes) VALUES (?,?,?,?,?,?,?)")
                            .params(inst, v, k % 3 == 2 ? "MAINTENANCE" : "FUEL", today.minusDays(9L * k + 2), BigDecimal.valueOf(k % 3 == 2 ? 4200 : 3500 + r.nextInt(900)),
                                    42000 + 600 * (6 - k), k % 3 == 2 ? "Brake pads replaced" : "Diesel refill").update();
                }
                int i = 0;
                for (UUID st : riders) {
                    UUID[] s = stops.get(i++ % stops.size());
                    jdbc.sql("INSERT INTO transport_allocation (institution_id, student_id, route_id, stop_id, from_date) VALUES (?,?,?,?,?)").params(inst, st, s[0], s[1], spec.yearStart()).update();
                }
            }
            // Library
            String[][] books = {{"Wings of Fire", "A. P. J. Abdul Kalam", "Biography"}, {"The Discovery of India", "Jawaharlal Nehru", "History"},
                    {"Godan", "Munshi Premchand", "Hindi Literature"}, {"Malgudi Days", "R. K. Narayan", "Fiction"}, {"Concepts of Physics Vol 1", "H. C. Verma", "Physics"},
                    {"Mathematics for Class X", "NCERT", "Textbook"}, {"Science for Class VIII", "NCERT", "Textbook"}, {"A Brief History of Time", "Stephen Hawking", "Science"},
                    {"The Story of My Experiments with Truth", "M. K. Gandhi", "Biography"}, {"Introduction to Algorithms", "Cormen et al.", "Computer Science"},
                    {"Database System Concepts", "Silberschatz et al.", "Computer Science"}, {"Principles of Marketing", "Kotler & Armstrong", "Management"},
                    {"Objective Chemistry", "Demo Author", "Chemistry"}, {"Problems in Physics", "Demo Author", "Physics"}, {"Rashmirathi", "Ramdhari Singh Dinkar", "Hindi Literature"},
                    {"The Guide", "R. K. Narayan", "Fiction"}, {"Panchatantra Stories", "Traditional", "Children"}, {"Atlas of India", "Demo Publisher", "Reference"}};
            List<UUID> bookIds = new ArrayList<>();
            for (String[] b : books) {
                int copies = 2 + r.nextInt(5);
                bookIds.add(jdbc.sql("INSERT INTO library_book (institution_id, isbn, title, author, category, copies_total, copies_available) VALUES (?,?,?,?,?,?,?) RETURNING id")
                        .params(inst, "978" + (1000000000L + r.nextInt(999999999)), b[0], b[1], b[2], copies, copies).query(UUID.class).single());
            }
            for (int i = 0; i < Math.min(22, all.size()); i++) {
                UUID book = bookIds.get(r.nextInt(bookIds.size()));
                int avail = jdbc.sql("SELECT copies_available FROM library_book WHERE id = ?").param(book).query(Integer.class).single();
                if (avail == 0) continue;
                LocalDate issued = today.minusDays(3 + r.nextInt(30));
                boolean returned = r.nextDouble() < 0.45;
                LocalDate due = issued.plusDays(14);
                jdbc.sql("INSERT INTO library_issue (institution_id, book_id, student_id, issued_on, due_on, returned_on, fine_amount) VALUES (?,?,?,?,?,?,?)")
                        .params(inst, book, all.get(r.nextInt(all.size())), issued, due, returned ? issued.plusDays(10 + r.nextInt(8)) : null,
                                returned ? BigDecimal.valueOf(Math.max(0, 2L * (r.nextInt(8) - 4))) : BigDecimal.ZERO).update();
                if (!returned) jdbc.sql("UPDATE library_book SET copies_available = copies_available - 1 WHERE id = ?").param(book).update();
            }
            // Activities, facilities and support
            String[][] acts = spec.type().equals("SCHOOL")
                    ? new String[][]{{"Inter-house Cricket", "SPORTS"}, {"Annual Day Choir", "CULTURAL"}, {"Robotics Club", "CLUB"}, {"Science Olympiad", "COMPETITION"}, {"Eco Club", "CLUB"}, {"Debate Society", "CLUB"}}
                    : new String[][]{{"Coding Club", "CLUB"}, {"Hackathon 2026", "COMPETITION"}, {"Cultural Fest", "EVENT"}, {"Football Team", "SPORTS"}};
            for (String[] a : acts) {
                UUID act = jdbc.sql("INSERT INTO activity (institution_id, name, category, coordinator_employee_id, fee_amount) VALUES (?,?,?,?,?) RETURNING id")
                        .params(inst, a[0], a[1], allEmployees.get(allEmployees.size() - 1 - r.nextInt(4)), BigDecimal.ZERO).query(UUID.class).single();
                for (int i = 0; i < 6; i++) jdbc.sql("INSERT INTO activity_participation (activity_id, student_id, institution_id, achievement) VALUES (?,?,?,?) ON CONFLICT DO NOTHING")
                        .params(act, all.get(r.nextInt(all.size())), inst, i == 0 ? "Winner – zonal round" : null).update();
            }
            String[][] assets = {{"PRJ-01", "Classroom projector", "Electronics", "Room R-8A"}, {"LAB-PC-07", "Lab computer 7", "IT", "Computer lab"},
                    {"GEN-01", "Diesel generator 62.5 kVA", "Power", "Utility block"}, {"WC-02", "Water cooler", "Utilities", "Corridor B"}, {"CCTV-14", "CCTV camera 14", "Security", "Main gate"}};
            Map<String, UUID> assetIds = new HashMap<>();
            for (String[] a : assets) assetIds.put(a[0], jdbc.sql("INSERT INTO asset (institution_id, tag, name, category, location) VALUES (?,?,?,?,?) RETURNING id")
                    .params(inst, a[0], a[1], a[2], a[3]).query(UUID.class).single());
            String[][] maint = {{"Projector not powering on", "Room R-8A", "HIGH", "PRJ-01", "OPEN"}, {"Water cooler leaking", "Corridor B", "MEDIUM", "WC-02", "ASSIGNED"},
                    {"Replace corridor tube lights", "Block A, first floor", "LOW", null, "RESOLVED"}, {"CCTV feed intermittent", "Main gate", "HIGH", "CCTV-14", "OPEN"}};
            for (String[] m : maint) jdbc.sql("INSERT INTO maintenance_request (institution_id, title, location, priority, status, asset_id, reported_by, created_at) VALUES (?,?,?,?,?,?,?,?)")
                    .params(inst, m[0], m[1], m[2], m[4], m[3] == null ? null : assetIds.get(m[3]), users.get("admin"), OffsetDateTime.now().minusDays(r.nextInt(12))).update();
            if (spec.showcase()) {
                Object[][] cases = {{"SERVICE_REQUEST", "Bonafide certificate for passport", "Need a bonafide certificate for passport application.", false},
                        {"ACADEMIC", "Extra help in Mathematics", "Requesting remedial sessions for algebra.", false},
                        {"COUNSELLING", "Request to speak with the counsellor", "Student feels anxious before exams (restricted case – visible to wellbeing staff only).", true}};
                for (Object[] c : cases) jdbc.sql("INSERT INTO support_case (institution_id, student_id, raised_by_user_id, category, subject, details_enc, restricted) VALUES (?,?,?,?,?,?,?)")
                        .params(inst, demoStudent, users.get("parent"), c[0], c[1], encryptor.encrypt((String) c[2]), c[3]).update();
            }
            // Admissions pipeline
            String[] stages = {"NEW", "NEW", "CONTACTED", "CONTACTED", "VISIT_SCHEDULED", "APPLICATION", "APPLICATION", "ADMITTED", "LOST", "NEW", "CONTACTED", "VISIT_SCHEDULED"};
            String[] sources = {"WEBSITE", "WALK_IN", "REFERRAL", "SOCIAL_MEDIA", "NEWSPAPER"};
            UUID program = jdbc.sql("SELECT id FROM program ORDER BY code LIMIT 1").query(UUID.class).single();
            for (int i = 0; i < stages.length + 4; i++) {
                boolean f = r.nextBoolean();
                String child = DemoNames.pick(r, f ? DemoNames.GIRLS : DemoNames.BOYS) + " " + DemoNames.pick(r, DemoNames.SURNAMES);
                jdbc.sql("""
                        INSERT INTO admission_enquiry (institution_id, campus_id, program_id, student_name, guardian_name, phone, email, source, stage, assigned_to, notes, created_at)
                        VALUES (?,?,?,?,?,?,?,?,?,?,?,?)""")
                        .params(inst, mainCampus, program, child, DemoNames.pick(r, DemoNames.MEN) + " " + child.split(" ")[1], String.format("+91 00000 4%04d", i),
                                "enquiry" + i + "@example.com", sources[r.nextInt(sources.length)], stages[i % stages.length],
                                users.getOrDefault("admissions", users.get("admin")), i % 3 == 0 ? "Asked about transport from Naini" : null,
                                OffsetDateTime.now().minusDays(2L + r.nextInt(90))).update();
            }
            // Recruitment
            UUID opening = jdbc.sql("INSERT INTO job_opening (institution_id, department_id, title, positions, status) VALUES (?,?,?,2,'OPEN') RETURNING id")
                    .params(inst, dept.values().iterator().next(), spec.type().equals("SCHOOL") ? "PGT Physics" : "Assistant Professor (Data Science)").query(UUID.class).single();
            String[] apStages = {"APPLIED", "SCREENING", "INTERVIEW", "INTERVIEW", "SELECTED"};
            for (int i = 0; i < apStages.length; i++) jdbc.sql("INSERT INTO job_applicant (institution_id, job_opening_id, full_name, email, phone, stage) VALUES (?,?,?,?,?,?)")
                    .params(inst, opening, DemoNames.pick(r, DemoNames.WOMEN) + " " + DemoNames.pick(r, DemoNames.SURNAMES), "applicant" + i + "@example.com",
                            String.format("+91 00000 5%04d", i), apStages[i]).update();
        }

        // ------------------------------------------------------------- finance
        void financeData() {
            String[][] cats = {{"ELEC", "Electricity & water", "380000"}, {"MAINT", "Repairs & maintenance", "260000"}, {"STAT", "Stationery & printing", "120000"},
                    {"FUEL", "Transport fuel", "540000"}, {"EVENT", "Events & activities", "180000"}, {"IT", "Software & IT services", "150000"}};
            Map<String, UUID> ids = new HashMap<>();
            for (String[] c : cats) {
                UUID id = jdbc.sql("INSERT INTO expense_category (institution_id, code, name) VALUES (?,?,?) RETURNING id").params(inst, c[0], c[1]).query(UUID.class).single();
                ids.put(c[0], id);
                BigDecimal scale = spec.type().equals("COACHING") ? new BigDecimal("0.3") : BigDecimal.ONE;
                jdbc.sql("INSERT INTO budget (institution_id, academic_year_id, expense_category_id, amount) VALUES (?,?,?,?)")
                        .params(inst, year, id, new BigDecimal(c[2]).multiply(scale)).update();
            }
            String[][] vendors = {{"Demo Power Distribution Ltd", "Utilities"}, {"Shree Demo Stationers", "Stationery"}, {"Demo Fuels & Lubricants", "Fuel"},
                    {"Pixel Demo IT Services", "IT"}, {"Quick Fix Demo Facilities", "Maintenance"}};
            Map<String, UUID> v = new HashMap<>();
            for (String[] x : vendors) v.put(x[1], jdbc.sql("INSERT INTO vendor (institution_id, name, service_type, gstin) VALUES (?,?,?,?) RETURNING id")
                    .params(inst, x[0], x[1], "09DEMO" + (1000 + r.nextInt(8999)) + "Z1").query(UUID.class).single());
            UUID maker = users.getOrDefault("accounts", users.get("admin"));
            UUID checker = users.getOrDefault("principal", users.getOrDefault("director", users.get("admin")));
            if (maker.equals(checker)) checker = users.get("director");
            Object[][] spend = {{"ELEC", "Utilities", "Electricity bill", 28000}, {"FUEL", "Fuel", "Diesel for buses", 41000}, {"STAT", "Stationery", "Exam answer sheets & printing", 9600},
                    {"MAINT", "Maintenance", "Plumbing repairs", 7400}, {"IT", "IT", "School ERP SMS credits (sandbox)", 4500}, {"EVENT", null, "Sports day arrangements", 18500}};
            int seq = 0;
            for (LocalDate month = spec.yearStart(); !month.isAfter(today); month = month.plusMonths(1)) {
                for (Object[] s : spend) {
                    if (r.nextDouble() < 0.35 && !"ELEC".equals(s[0])) continue;
                    LocalDate d = month.plusDays(4 + r.nextInt(20));
                    if (d.isAfter(today)) continue;
                    boolean recent = d.isAfter(today.minusDays(6));
                    String status = recent ? (r.nextDouble() < 0.7 ? "SUBMITTED" : "APPROVED") : (r.nextDouble() < 0.05 ? "REJECTED" : "PAID");
                    seq++;
                    BigDecimal amt = BigDecimal.valueOf((Integer) s[3] * (0.75 + r.nextDouble() * 0.5) * (spec.type().equals("COACHING") ? 0.3 : 1)).setScale(0, RoundingMode.HALF_UP);
                    jdbc.sql("""
                            INSERT INTO expense_voucher (institution_id, voucher_no, expense_category_id, vendor_id, description, bill_no, amount, expense_date, payment_mode, status,
                              submitted_by, approved_by, approved_at, decision_note, created_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""")
                            .params(inst, "EXP/" + d.getYear() + "/" + String.format("%05d", seq), ids.get((String) s[0]), s[1] == null ? null : v.get((String) s[1]),
                                    s[2] + " – " + d.getMonth().toString().charAt(0) + d.getMonth().toString().substring(1, 3).toLowerCase(), "BILL-" + (2000 + seq), amt, d,
                                    r.nextDouble() < 0.2 ? "CASH" : "BANK_TRANSFER", status, maker, "SUBMITTED".equals(status) ? null : checker,
                                    "SUBMITTED".equals(status) ? null : d.plusDays(1).atStartOfDay().atOffset(ZoneOffset.ofHoursMinutes(5, 30)),
                                    "REJECTED".equals(status) ? "Duplicate of an earlier bill" : null, d.atStartOfDay().atOffset(ZoneOffset.ofHoursMinutes(5, 30))).update();
                }
            }
            jdbc.sql("INSERT INTO institution_counter (institution_id, counter_key, current_value) VALUES (?,?,?) ON CONFLICT (institution_id, counter_key) DO UPDATE SET current_value = EXCLUDED.current_value")
                    .params(inst, "voucher:" + today.getYear(), seq).update();
            jdbc.sql("INSERT INTO other_income (institution_id, income_head, description, amount, income_date, created_by) VALUES (?,?,?,?,?,?)")
                    .params(inst, "RENT", "Auditorium hire – community event", new BigDecimal("15000"), today.minusDays(40), maker).update();
            jdbc.sql("INSERT INTO other_income (institution_id, income_head, description, amount, income_date, created_by) VALUES (?,?,?,?,?,?)")
                    .params(inst, "SCRAP", "Sale of old newspapers and scrap", new BigDecimal("3200"), today.minusDays(18), maker).update();
            // reimbursements
            UUID e1 = allEmployees.get(allEmployees.size() - 1), e2 = allEmployees.get(allEmployees.size() - 2);
            jdbc.sql("INSERT INTO reimbursement_claim (institution_id, employee_id, category, description, amount, claim_date, status, approved_by) VALUES (?,?,?,?,?,?,?,?)")
                    .params(inst, e1, "TRAVEL", "Workshop travel – bus fare", new BigDecimal("1450"), today.minusDays(5), "APPROVED", users.get("hr") == null ? users.get("admin") : users.get("hr")).update();
            jdbc.sql("INSERT INTO reimbursement_claim (institution_id, employee_id, category, description, amount, claim_date) VALUES (?,?,?,?,?,?)")
                    .params(inst, e2, "BOOKS", "Reference books for class library", new BigDecimal("2380"), today.minusDays(2)).update();
        }

        void communicationData() {
            UUID admin = users.get("admin");
            Object[][] notices = {{"Winter uniform from 1 December", "Students should wear the winter uniform from Monday. Blazers are available at the school store.", "ALL", 20},
                    {"Parent–teacher meeting", "PTM for all classes on Saturday, 10:00–13:00. Please collect the progress report from the class teacher.", "PARENTS", 9},
                    {"Staff meeting: examination duties", "All teaching staff to meet in the conference room at 14:00 to confirm invigilation duties.", "STAFF", 3},
                    {"Science exhibition entries open", "Submit project ideas to your science teacher by Friday.", "STUDENTS", 1}};
            for (Object[] n : notices) jdbc.sql("INSERT INTO notice (institution_id, title, body, audience, published_at, created_by) VALUES (?,?,?,?,?,?)")
                    .params(inst, n[0], n[1], n[2], OffsetDateTime.now().minusDays((Integer) n[3]), admin).update();
            Object[][] events = {{"Annual sports day", "Main ground", 9}, {"Science exhibition", "Auditorium", 16}, {"Parent orientation – next session", "Seminar hall", 25}};
            for (Object[] e : events) jdbc.sql("INSERT INTO calendar_event (institution_id, title, location, starts_at) VALUES (?,?,?,?)")
                    .params(inst, e[0], e[1], today.plusDays((Integer) e[2]).atTime(9, 30).atZone(ZoneId.of("Asia/Kolkata")).toOffsetDateTime()).update();
        }

        // ----------------------------------------------------------- payroll
        void salaries() {
            UUID hr = users.getOrDefault("hr", users.get("admin"));
            Map<UUID, Integer> basics = new HashMap<>();
            int i = 0;
            for (Staff s : spec.staff()) basics.put(allEmployees.get(i++), s.basic());
            asRun(hr, () -> tx.executeWithoutResult(st -> {
                for (UUID e : allEmployees) {
                    int basic = basics.getOrDefault(e, spec.type().equals("COLLEGE") ? 68000 + r.nextInt(20) * 1000 : 34000 + r.nextInt(12) * 1000);
                    employees.setSalary(e, BigDecimal.valueOf(basic * 0.5).setScale(0, RoundingMode.HALF_UP), BigDecimal.valueOf(Math.round(basic / 200.0)),
                            spec.yearStart(), Map.of("SPECIAL", BigDecimal.valueOf(Math.round(basic * 0.18))));
                }
            }));
        }

        void payrollHistory() {
            UUID preparer = users.getOrDefault("hr", users.get("admin"));
            UUID approver = users.getOrDefault("principal", users.getOrDefault("director", users.get("admin")));
            for (int m = 2; m >= 1; m--) {
                YearMonth ym = YearMonth.from(today).minusMonths(m);
                if (ym.atDay(1).isBefore(spec.yearStart())) continue;
                UUID run = as(preparer, () -> payroll.createRun(ym.getYear(), ym.getMonthValue()));
                asRun(preparer, () -> payroll.calculate(run));
                asRun(preparer, () -> payroll.submit(run));
                asRun(approver, () -> payroll.approve(run));
                asRun(approver, () -> payroll.lock(run));
            }
        }

        // ------------------------------------------------------- examinations
        void examinations() {
            UUID controller = users.getOrDefault("exams", users.get("admin"));
            UUID publisher = users.getOrDefault("exams", users.getOrDefault("principal", users.get("admin")));
            TenantContext.asTenant(inst, () -> tx.executeWithoutResult(s -> createGradingScheme()));
            SectionInfo demo = demoSection();
            for (DemoSpecs.Exam x : spec.exams()) {
                Set<UUID> groups = new LinkedHashSet<>();
                for (var sec : sections) if (x.classFilter() == null || sec.className().equals(x.classFilter())) groups.add(sec.classGroupId());
                for (UUID cg : groups) {
                    List<SectionInfo> secs = sections.stream().filter(sec -> sec.classGroupId().equals(cg)).toList();
                    List<String[]> subs = secs.get(0).subjects();
                    LocalDate start = spec.yearStart().plusMonths(x.monthOffset()).withDayOfMonth(x.day());
                    List<ExamService.PaperInput> papers = new ArrayList<>();
                    for (int i = 0; i < subs.size(); i++) {
                        papers.add(new ExamService.PaperInput(subjects.get(subs.get(i)[0]), start.plusDays(i), LocalTime.of(9, 0), x.maxMarks() > 50 ? 180 : 60,
                                BigDecimal.valueOf(x.maxMarks()), BigDecimal.valueOf(Math.round(x.maxMarks() * 0.33)), "THEORY", "Hall " + (1 + i), null));
                    }
                    String name = x.name();
                    UUID examId = as(controller, () -> exams.create(new ExamService.ExamInput(name, x.type(), cg, gradingScheme, start, start.plusDays(subs.size() - 1), papers)));
                    if ("SCHEDULED".equals(x.status())) continue;
                    var paperRows = TenantContext.asTenant(inst, () -> jdbc.sql("SELECT p.id, s.code FROM exam_paper p JOIN subject s ON s.id = p.subject_id WHERE p.exam_id = ?")
                            .param(examId).query().listOfRows());
                    for (var p : paperRows) for (SectionInfo sec : secs) {
                        String code = (String) p.get("code");
                        if ("PARTIAL".equals(x.status()) && sec == demo && code.equals(spec.demoSubject())) continue;   // left for the demo teacher
                        if ("PARTIAL".equals(x.status()) && r.nextDouble() < 0.25) continue;
                        UUID teacherUser = userOfEmployee.get(teacherFor.get(sec.campus() + "|" + code));
                        List<ExamService.MarkInput> marks = new ArrayList<>();
                        for (UUID st : sec.students()) {
                            boolean absent = r.nextDouble() < 0.02;
                            double pct = Math.max(5, Math.min(100, ability.get(st) + r.nextGaussian() * 9));
                            marks.add(new ExamService.MarkInput(st, absent ? null : BigDecimal.valueOf(Math.round(x.maxMarks() * pct / 100.0)), absent, absent ? "Medical leave" : null));
                        }
                        UUID paperId = (UUID) p.get("id");
                        asRun(teacherUser, () -> exams.saveMarks(paperId, sec.id(), marks, true));
                    }
                    if ("PUBLISHED".equals(x.status())) {
                        asRun(controller, () -> exams.approve(examId));
                        asRun(publisher, () -> exams.publish(examId));
                        TenantContext.asTenant(inst, () -> jdbc.sql("UPDATE exam_result SET published_at = ? WHERE exam_id = ?")
                                .params(start.plusDays(12).atTime(16, 0).atZone(ZoneId.of("Asia/Kolkata")).toOffsetDateTime(), examId).update());
                        TenantContext.asTenant(inst, () -> jdbc.sql("UPDATE exam SET published_at = ? WHERE id = ?")
                                .params(start.plusDays(12).atTime(16, 0).atZone(ZoneId.of("Asia/Kolkata")).toOffsetDateTime(), examId).update());
                    }
                }
            }
        }

        void createGradingScheme() {
            String type = spec.gradingScheme().contains("CGPA") ? "CGPA" : spec.gradingScheme().contains("Percentage") ? "PERCENTAGE" : "GRADE";
            gradingScheme = jdbc.sql("INSERT INTO grading_scheme (institution_id, name, scheme_type, max_grade_point) VALUES (?,?,?,?) RETURNING id")
                    .params(inst, spec.gradingScheme(), type, "PERCENTAGE".equals(type) ? null : new BigDecimal("10")).query(UUID.class).single();
            Object[][] bands = switch (type) {
                case "CGPA" -> new Object[][]{{90, 100, "O", 10}, {80, 89.99, "A+", 9}, {70, 79.99, "A", 8}, {60, 69.99, "B+", 7}, {50, 59.99, "B", 6}, {45, 49.99, "C", 5}, {40, 44.99, "P", 4}, {0, 39.99, "F", 0}};
                case "PERCENTAGE" -> new Object[][]{{75, 100, "DIST", null}, {60, 74.99, "I", null}, {45, 59.99, "II", null}, {33, 44.99, "PASS", null}, {0, 32.99, "FAIL", null}};
                default -> new Object[][]{{91, 100, "A1", 10}, {81, 90.99, "A2", 9}, {71, 80.99, "B1", 8}, {61, 70.99, "B2", 7}, {51, 60.99, "C1", 6}, {41, 50.99, "C2", 5}, {33, 40.99, "D", 4}, {0, 32.99, "E", 0}};
            };
            for (Object[] b : bands) jdbc.sql("INSERT INTO grade_band (institution_id, grading_scheme_id, min_percent, max_percent, grade, grade_point) VALUES (?,?,?,?,?,?)")
                    .params(inst, gradingScheme, new BigDecimal(b[0].toString()), new BigDecimal(b[1].toString()), b[2], b[3] == null ? null : new BigDecimal(b[3].toString())).update();
        }

        // ------------------------------------------------- live showcase (SVPS)
        /** Turns the automation on (as the institution would) and performs a few real actions that trigger it. */
        void liveShowcase() {
            UUID admin = users.get("admin");
            TenantContext.asTenant(inst, () -> jdbc.sql("UPDATE channel_config SET enabled = true WHERE channel IN ('SMS','WHATSAPP')").update());
            asRun(admin, () -> {
                for (UUID wf : jdbc.sql("SELECT id FROM automation_workflow").query(UUID.class).list()) automation.setEnabled(wf, true);
            });
            // 1. time-based scan: late fines, exam and assignment reminders, staff not checked in
            asRun(admin, () -> scheduler.runForCurrentInstitution());
            // 2. live class attendance with absences → guardian alerts
            SectionInfo live = sections.get(0);
            UUID ctUser = TenantContext.asTenant(inst, () -> jdbc.sql("SELECT e.user_id FROM section s JOIN employee e ON e.id = s.class_teacher_employee_id WHERE s.id = ?")
                    .param(live.id()).query(UUID.class).single());
            if (workday(today) && LocalTime.now(ZoneId.of("Asia/Kolkata")).isAfter(LocalTime.of(9, 0))) {
                List<AttendanceService.Mark> marks = new ArrayList<>();
                int i = 0;
                for (UUID st : live.students()) marks.add(new AttendanceService.Mark(st, i++ % 6 == 2 ? "ABSENT" : "PRESENT", null));
                asRun(ctUser, () -> attendance.submit(new AttendanceService.SubmitInput(live.id(), null, null, today, 0, marks)));
            }
            // 3. family pays one instalment online through the sandbox gateway (signed sandbox webhook, verified like a real one)
            UUID parent = users.get("parent");
            asRun(parent, () -> {
                var line = jdbc.sql("SELECT id FROM student_fee WHERE student_id = ? AND status IN ('DUE','PARTIAL') ORDER BY due_date LIMIT 1").param(demoSibling != null ? demoSibling : demoStudent)
                        .query(UUID.class).optional();
                line.ifPresent(l -> {
                    var order = payments.createOrder(demoSibling != null ? demoSibling : demoStudent, List.of(l), "UPI");
                    payments.simulateSandbox((UUID) order.get("id"), true, "UPI");
                });
            });
            // 4. a leave request routed to the principal
            UUID teacherUser = users.get("teacher");
            asRun(teacherUser, () -> {
                UUID cl = jdbc.sql("SELECT id FROM leave_type WHERE code = 'CL'").query(UUID.class).single();
                LocalDate d = today.plusDays(6);
                while (!workday(d)) d = d.plusDays(1);
                leave.apply(new LeaveService.LeaveInput(cl, d, d, false, "Attending a family wedding"));
            });
        }
    }
}
