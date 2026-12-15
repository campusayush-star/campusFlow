package com.campusflow.student;

import com.campusflow.audit.AuditService;
import com.campusflow.common.crypto.FieldEncryptor;
import com.campusflow.common.security.Auth;
import com.campusflow.common.storage.FileService;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.util.Counters;
import com.campusflow.common.web.ApiException;
import com.campusflow.common.web.PageResult;
import com.campusflow.fees.FeeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.Period;
import java.util.*;

@Service
public class StudentService {
    private final JdbcClient jdbc;
    private final StudentAccess access;
    private final AuditService audit;
    private final FieldEncryptor encryptor;
    private final Counters counters;
    private final FileService files;
    private final FeeService fees;
    private final PasswordEncoder encoder;

    public StudentService(JdbcClient jdbc, StudentAccess access, AuditService audit, FieldEncryptor encryptor, Counters counters,
                          FileService files, FeeService fees, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.access = access;
        this.audit = audit;
        this.encryptor = encryptor;
        this.counters = counters;
        this.files = files;
        this.fees = fees;
        this.encoder = encoder;
    }

    public record GuardianInput(@NotBlank String fullName, @NotBlank String relation, @Email String email,
                                @NotBlank @Pattern(regexp = "^[0-9+ -]{8,16}$") String phone, String occupation,
                                boolean consentSms, boolean consentWhatsapp, boolean createPortalAccount) {}

    public record AdmissionInput(@NotBlank @Size(max = 100) String firstName, @NotBlank @Size(max = 100) String lastName,
                                 @NotNull @Past LocalDate dateOfBirth, @NotBlank String gender, @Email String email, String phone,
                                 String address, String city, String bloodGroup, String house, String previousSchool,
                                 String medicalInfo, @NotNull UUID campusId, @NotNull UUID sectionId,
                                 boolean hosteller, boolean usesTransport, @Valid @NotNull GuardianInput guardian,
                                 boolean guardianDataConsent) {}

    public record UpdateInput(@NotBlank String firstName, @NotBlank String lastName, String email, String phone, String address,
                              String city, String bloodGroup, String house, Boolean hosteller, Boolean usesTransport, String medicalInfo) {}

    // ----------------------------------------------------------------- queries
    public PageResult<Map<String, Object>> list(String q, UUID sectionId, UUID classGroupId, String status, Boolean hosteller,
                                                Boolean transport, int page, int size) {
        var f = access.filter("student.read");
        String where = """
                WHERE %s AND (CAST(:q AS text) IS NULL OR lower(s.first_name || ' ' || s.last_name || ' ' || s.admission_no) LIKE '%%' || lower(:q) || '%%')
                  AND (CAST(:sec AS uuid) IS NULL OR en.section_id = :sec) AND (CAST(:cg AS uuid) IS NULL OR sec.class_group_id = :cg)
                  AND (CAST(:st AS text) IS NULL OR s.lifecycle_status = :st)
                  AND (CAST(:hos AS boolean) IS NULL OR s.is_hosteller = :hos) AND (CAST(:tr AS boolean) IS NULL OR s.uses_transport = :tr)
                """.formatted(f.sql());
        String from = """
                FROM student s LEFT JOIN enrolment en ON en.student_id = s.id AND en.status = 'ACTIVE'
                LEFT JOIN section sec ON sec.id = en.section_id LEFT JOIN class_group cg ON cg.id = sec.class_group_id
                LEFT JOIN campus c ON c.id = s.campus_id\s""";
        var count = f.bind(bindListParams(jdbc.sql("SELECT count(*) " + from + where), q, sectionId, classGroupId, status, hosteller, transport))
                .query(Long.class).single();
        var rows = f.bind(bindListParams(jdbc.sql("""
                SELECT s.id, s.admission_no AS "admissionNo", s.student_code AS "studentCode", s.first_name AS "firstName", s.last_name AS "lastName",
                       s.gender, s.date_of_birth AS "dateOfBirth", s.lifecycle_status AS "status", s.is_hosteller AS "hosteller",
                       s.uses_transport AS "usesTransport", s.photo_key AS "photoKey", s.is_sample AS "isSample", s.house,
                       cg.name AS "className", sec.name AS "sectionName", sec.id AS "sectionId", en.roll_no AS "rollNo", c.name AS "campus",
                       (SELECT coalesce(sum(sf.amount - sf.concession_amount + sf.fine_amount - sf.fine_waived - sf.paid_amount), 0)
                          FROM student_fee sf WHERE sf.student_id = s.id AND sf.status IN ('DUE','PARTIAL')) AS "outstanding"
                """ + from + where + " ORDER BY cg.name NULLS LAST, sec.name, en.roll_no NULLS LAST, s.first_name LIMIT :lim OFFSET :off"),
                q, sectionId, classGroupId, status, hosteller, transport)
                .param("lim", PageResult.clamp(size)).param("off", PageResult.offset(page, size))).query().listOfRows();
        boolean seeFees = Auth.user().has("fees.read");
        rows.forEach(r -> {
            r.put("photoUrl", files.signedUrl((String) r.remove("photoKey")));
            if (!seeFees) r.remove("outstanding");
        });
        return new PageResult<>(rows, count, page, size);
    }

    private static JdbcClient.StatementSpec bindListParams(JdbcClient.StatementSpec s, String q, UUID sec, UUID cg, String st, Boolean hos, Boolean tr) {
        return s.param("q", q == null || q.isBlank() ? null : q.trim()).param("sec", sec).param("cg", cg)
                .param("st", st == null || st.isBlank() ? null : st).param("hos", hos).param("tr", tr);
    }

    public Map<String, Object> get(UUID id) {
        access.assertAccess("student.read", id);
        var s = new LinkedHashMap<>(jdbc.sql("""
                SELECT s.id, s.admission_no AS "admissionNo", s.student_code AS "studentCode", s.first_name AS "firstName", s.last_name AS "lastName",
                       s.date_of_birth AS "dateOfBirth", s.gender, s.email, s.phone, s.address, s.city, s.blood_group AS "bloodGroup", s.house,
                       s.photo_key AS "photoKey", s.medical_info_enc AS "medicalEnc", s.previous_school AS "previousSchool",
                       s.lifecycle_status AS "status", s.admission_date AS "admissionDate", s.is_hosteller AS "hosteller",
                       s.uses_transport AS "usesTransport", s.is_sample AS "isSample", s.campus_id AS "campusId", c.name AS "campus",
                       inst.name AS "institutionName", inst.brand_color AS "brandColor"
                FROM student s JOIN campus c ON c.id = s.campus_id JOIN institution inst ON inst.id = s.institution_id WHERE s.id = ?""")
                .param(id).query().singleRow());
        s.put("photoUrl", files.signedUrl((String) s.remove("photoKey")));
        String medical = (String) s.remove("medicalEnc");
        if (Auth.user().has("student.sensitive.read")) {
            s.put("medicalInfo", encryptor.decrypt(medical));
            audit.record("SENSITIVE_READ", "student", id, null, Map.of("field", "medicalInfo"));
        } else {
            s.put("medicalInfo", medical == null ? null : "Restricted");
        }
        s.put("enrolment", jdbc.sql("""
                SELECT en.id, en.roll_no AS "rollNo", en.status, ay.name AS "academicYear", cg.name AS "className", sec.name AS "sectionName",
                       sec.id AS "sectionId", p.name AS "program",
                       (SELECT e.first_name || ' ' || e.last_name FROM employee e WHERE e.id = sec.class_teacher_employee_id) AS "classTeacher"
                FROM enrolment en JOIN section sec ON sec.id = en.section_id JOIN class_group cg ON cg.id = sec.class_group_id
                JOIN program p ON p.id = cg.program_id JOIN academic_year ay ON ay.id = en.academic_year_id
                WHERE en.student_id = ? ORDER BY ay.start_date DESC""").param(id).query().listOfRows());
        s.put("guardians", jdbc.sql("""
                SELECT g.id, g.full_name AS "fullName", g.relation, g.email, g.phone, g.occupation, sg.is_primary AS "isPrimary",
                       sg.is_emergency_contact AS "emergencyContact", g.consent_sms AS "consentSms", g.consent_whatsapp AS "consentWhatsapp",
                       g.user_id IS NOT NULL AS "hasPortalAccount"
                FROM student_guardian sg JOIN guardian g ON g.id = sg.guardian_id WHERE sg.student_id = ?""").param(id).query().listOfRows());
        s.put("documents", jdbc.sql("""
                SELECT id, doc_type AS "docType", file_name AS "fileName", content_type AS "contentType", size_bytes AS "size", created_at AS "createdAt", object_key AS "key"
                FROM document_object WHERE owner_type = 'STUDENT' AND owner_id = ? ORDER BY created_at DESC""").param(id).query().listOfRows()
                .stream().peek(d -> d.put("url", files.signedUrl((String) d.remove("key")))).toList());
        s.put("lifecycle", jdbc.sql("""
                SELECT from_status AS "from", to_status AS "to", reason, certificate_no AS "certificateNo", created_at AS "at"
                FROM lifecycle_event WHERE student_id = ? ORDER BY id DESC""").param(id).query().listOfRows());
        s.put("hostel", jdbc.sql("""
                SELECT h.name AS hostel, r.room_no AS "roomNo", r.floor, r.room_type AS "roomType", a.bed_label AS bed, a.meal_plan AS "mealPlan",
                       (SELECT e.first_name || ' ' || e.last_name FROM employee e WHERE e.id = h.warden_employee_id) AS warden
                FROM hostel_allocation a JOIN hostel_room r ON r.id = a.room_id JOIN hostel h ON h.id = r.hostel_id
                WHERE a.student_id = ? AND a.status = 'ACTIVE'""").param(id).query().listOfRows().stream().findFirst().orElse(null));
        s.put("transport", jdbc.sql("""
                SELECT tr.code AS "routeCode", tr.name AS "routeName", rs.name AS stop, to_char(rs.pickup_time, 'HH12:MI AM') AS "pickupTime",
                       v.registration_no AS vehicle, (SELECT e.first_name || ' ' || e.last_name FROM employee e WHERE e.id = tr.driver_employee_id) AS driver
                FROM transport_allocation ta JOIN transport_route tr ON tr.id = ta.route_id JOIN route_stop rs ON rs.id = ta.stop_id
                LEFT JOIN vehicle v ON v.id = tr.vehicle_id WHERE ta.student_id = ? AND ta.status = 'ACTIVE'""").param(id).query().listOfRows().stream().findFirst().orElse(null));
        return s;
    }

    // ---------------------------------------------------------------- commands
    @Transactional
    public Map<String, Object> admit(AdmissionInput in) {
        Auth.require("student.create");
        UUID inst = TenantContext.requireInstitutionId();
        if (Period.between(in.dateOfBirth(), LocalDate.now()).getYears() < 2) throw ApiException.badRequest("Date of birth is not plausible");
        var section = jdbc.sql("""
                SELECT sec.id, sec.academic_year_id, sec.capacity, sec.campus_id,
                       (SELECT count(*) FROM enrolment en WHERE en.section_id = sec.id AND en.status = 'ACTIVE') AS enrolled
                FROM section sec WHERE sec.id = ?""").param(in.sectionId()).query().listOfRows().stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("Unknown section"));
        if (((Number) section.get("enrolled")).intValue() >= ((Number) section.get("capacity")).intValue()) {
            throw ApiException.conflict("The selected section is at full capacity");
        }
        boolean minor = Period.between(in.dateOfBirth(), LocalDate.now()).getYears() < 18;
        if (minor && !in.guardianDataConsent()) {
            throw ApiException.badRequest("Verifiable guardian consent is required to process a minor's personal data");
        }
        long seq = counters.next(inst, "ADMISSION_" + LocalDate.now().getYear());
        String admissionNo = "ADM/" + LocalDate.now().getYear() + "/" + String.format("%05d", seq);
        String studentCode = "STU" + LocalDate.now().getYear() % 100 + String.format("%05d", seq);
        UUID id = jdbc.sql("""
                INSERT INTO student (institution_id, campus_id, admission_no, student_code, first_name, last_name, date_of_birth, gender, email, phone,
                    address, city, blood_group, house, previous_school, medical_info_enc, lifecycle_status, is_hosteller, uses_transport)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'ENROLLED',?,?) RETURNING id""")
                .params(inst, in.campusId(), admissionNo, studentCode, in.firstName().trim(), in.lastName().trim(), in.dateOfBirth(),
                        in.gender(), blankToNull(in.email()), blankToNull(in.phone()), in.address(), in.city(), in.bloodGroup(), in.house(),
                        in.previousSchool(), encryptor.encrypt(in.medicalInfo()), in.hosteller(), in.usesTransport())
                .query(UUID.class).single();
        Integer roll = jdbc.sql("SELECT coalesce(max(roll_no), 0) + 1 FROM enrolment WHERE section_id = ?").param(in.sectionId()).query(Integer.class).single();
        jdbc.sql("INSERT INTO enrolment (institution_id, student_id, section_id, academic_year_id, roll_no) VALUES (?,?,?,?,?)")
                .params(inst, id, in.sectionId(), section.get("academic_year_id"), roll).update();
        UUID guardianId = linkGuardian(inst, id, in.guardian(), true, in.guardianDataConsent());
        jdbc.sql("INSERT INTO lifecycle_event (institution_id, student_id, from_status, to_status, reason, actor_user_id) VALUES (?,?,?,?,?,?)")
                .params(inst, id, null, "ENROLLED", "New admission", Auth.user().userId()).update();
        int allocated = fees.allocateForStudent(id, (UUID) section.get("academic_year_id"));
        audit.record("STUDENT_ADMITTED", "student", id, null, Map.of("admissionNo", admissionNo, "sectionId", in.sectionId()));
        return Map.of("id", id, "admissionNo", admissionNo, "rollNo", roll, "guardianId", guardianId, "feeLinesAllocated", allocated);
    }

    UUID linkGuardian(UUID inst, UUID studentId, GuardianInput g, boolean primary, boolean consent) {
        UUID guardianId = jdbc.sql("SELECT id FROM guardian WHERE phone = ? AND lower(full_name) = lower(?)").params(g.phone(), g.fullName())
                .query(UUID.class).optional().orElse(null);
        if (guardianId == null) {
            guardianId = jdbc.sql("""
                    INSERT INTO guardian (institution_id, full_name, relation, email, phone, occupation, consent_sms, consent_whatsapp, data_consent_at)
                    VALUES (?,?,?,?,?,?,?,?,?) RETURNING id""")
                    .params(inst, g.fullName(), g.relation(), blankToNull(g.email()), g.phone(), g.occupation(), g.consentSms(), g.consentWhatsapp(),
                            consent ? java.time.OffsetDateTime.now() : null).query(UUID.class).single();
        }
        jdbc.sql("INSERT INTO student_guardian (student_id, guardian_id, institution_id, is_primary) VALUES (?,?,?,?) ON CONFLICT DO NOTHING")
                .params(studentId, guardianId, inst, primary).update();
        if (g.createPortalAccount() && g.email() != null && !g.email().isBlank()) {
            UUID userId = jdbc.sql("SELECT user_id FROM guardian WHERE id = ?").param(guardianId).query(UUID.class).optional().orElse(null);
            if (userId == null) {
                userId = jdbc.sql("SELECT id FROM app_user WHERE lower(email) = lower(?)").param(g.email()).query(UUID.class).optional().orElse(null);
                if (userId == null) {
                    userId = jdbc.sql("""
                            INSERT INTO app_user (institution_id, email, password_hash, full_name, phone, must_change_password)
                            VALUES (?,?,?,?,?,true) RETURNING id""")
                            .params(inst, g.email().toLowerCase(), encoder.encode(UUID.randomUUID().toString()), g.fullName(), g.phone())
                            .query(UUID.class).single();
                    UUID parentRole = jdbc.sql("SELECT id FROM role WHERE code = 'PARENT'").query(UUID.class).single();
                    jdbc.sql("INSERT INTO user_role (user_id, role_id, institution_id) VALUES (?,?,?)").params(userId, parentRole, inst).update();
                }
                jdbc.sql("UPDATE guardian SET user_id = ? WHERE id = ?").params(userId, guardianId).update();
            }
        }
        return guardianId;
    }

    @Transactional
    public void update(UUID id, UpdateInput in) {
        Auth.require("student.update");
        access.assertAccess("student.update", id);
        var before = jdbc.sql("SELECT first_name, last_name, email, phone, address, city, is_hosteller, uses_transport FROM student WHERE id = ?")
                .param(id).query().singleRow();
        String medical = null;
        boolean setMedical = in.medicalInfo() != null && Auth.user().has("student.sensitive.read");
        if (setMedical) medical = encryptor.encrypt(in.medicalInfo());
        jdbc.sql("""
                UPDATE student SET first_name = ?, last_name = ?, email = ?, phone = ?, address = ?, city = ?, blood_group = ?, house = ?,
                    is_hosteller = coalesce(?, is_hosteller), uses_transport = coalesce(?, uses_transport),
                    medical_info_enc = CASE WHEN ? THEN ? ELSE medical_info_enc END, updated_at = now() WHERE id = ?""")
                .params(in.firstName(), in.lastName(), blankToNull(in.email()), blankToNull(in.phone()), in.address(), in.city(), in.bloodGroup(),
                        in.house(), in.hosteller(), in.usesTransport(), setMedical, medical, id).update();
        audit.record("STUDENT_UPDATED", "student", id, before, in.medicalInfo() == null ? in : "(includes restricted field)");
    }

    @Transactional
    public Map<String, Object> changeLifecycle(UUID id, String toStatus, String reason) {
        Auth.require("student.delete");
        access.assertAccess("student.read", id);
        Set<String> allowed = Set.of("WITHDRAWN", "TRANSFERRED", "GRADUATED", "ALUMNI", "ENROLLED");
        if (!allowed.contains(toStatus)) throw ApiException.badRequest("Unsupported lifecycle status");
        UUID inst = TenantContext.requireInstitutionId();
        String from = jdbc.sql("SELECT lifecycle_status FROM student WHERE id = ?").param(id).query(String.class).single();
        if (from.equals(toStatus)) throw ApiException.badRequest("Student is already " + toStatus.toLowerCase());
        String certificate = null;
        if ("TRANSFERRED".equals(toStatus) || "WITHDRAWN".equals(toStatus)) {
            certificate = "TC/" + LocalDate.now().getYear() + "/" + String.format("%05d", counters.next(inst, "TC_" + LocalDate.now().getYear()));
            jdbc.sql("UPDATE enrolment SET status = 'WITHDRAWN', end_date = current_date WHERE student_id = ? AND status = 'ACTIVE'").param(id).update();
        }
        if ("GRADUATED".equals(toStatus)) {
            jdbc.sql("UPDATE enrolment SET status = 'COMPLETED', end_date = current_date WHERE student_id = ? AND status = 'ACTIVE'").param(id).update();
        }
        jdbc.sql("UPDATE student SET lifecycle_status = ?, updated_at = now() WHERE id = ?").params(toStatus, id).update();
        jdbc.sql("INSERT INTO lifecycle_event (institution_id, student_id, from_status, to_status, reason, certificate_no, actor_user_id) VALUES (?,?,?,?,?,?,?)")
                .params(inst, id, from, toStatus, reason, certificate, Auth.user().userId()).update();
        audit.record("STUDENT_LIFECYCLE", "student", id, Map.of("status", from), Map.of("status", toStatus, "reason", String.valueOf(reason)));
        return certificate == null ? Map.of("status", toStatus) : Map.of("status", toStatus, "certificateNo", certificate);
    }

    /** Crops (square region chosen in the UI), resizes and re-encodes the photo. Re-encoding strips EXIF/location metadata. */
    @Transactional
    public Map<String, Object> uploadPhoto(UUID id, MultipartFile file, Integer x, Integer y, Integer w, Integer h) throws IOException {
        Auth.require("student.update");
        access.assertAccess("student.update", id);
        byte[] bytes = file.getBytes();
        String ext = Optional.ofNullable(file.getOriginalFilename()).map(n -> n.substring(n.lastIndexOf('.') + 1).toLowerCase()).orElse("");
        if (!Set.of("jpg", "jpeg", "png").contains(ext)) throw ApiException.badRequest("Photos must be JPG or PNG");
        BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
        if (img == null) throw ApiException.badRequest("The file is not a readable image");
        if (x != null && y != null && w != null && h != null) {
            if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > img.getWidth() || y + h > img.getHeight()) throw ApiException.badRequest("Crop area is outside the image");
            img = img.getSubimage(x, y, w, h);
        }
        int target = Math.min(600, Math.max(img.getWidth(), img.getHeight()));
        double scale = (double) target / Math.max(img.getWidth(), img.getHeight());
        int tw = Math.max(1, (int) Math.round(img.getWidth() * scale)), th = Math.max(1, (int) Math.round(img.getHeight() * scale));
        BufferedImage out = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, tw, th);
        g.drawImage(img, 0, 0, tw, th, null);
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(out, "jpg", baos);
        var stored = files.store(baos.toByteArray(), "photo.jpg", "STUDENT", id, "PHOTO", Set.of("jpg"));
        String old = jdbc.sql("SELECT photo_key FROM student WHERE id = ?").param(id).query(String.class).optional().orElse(null);
        if (old != null) {
            jdbc.sql("INSERT INTO student_photo_history (institution_id, student_id, object_key, uploaded_by) VALUES (?,?,?,?)")
                    .params(TenantContext.requireInstitutionId(), id, old, Auth.user().userId()).update();
        }
        jdbc.sql("UPDATE student SET photo_key = ?, is_sample = false, updated_at = now() WHERE id = ?").params(stored.objectKey(), id).update();
        audit.record("STUDENT_PHOTO_UPDATED", "student", id, Map.of("photoKey", String.valueOf(old)), Map.of("photoKey", stored.objectKey()));
        return Map.of("photoUrl", files.signedUrl(stored.objectKey()), "width", tw, "height", th);
    }

    @Transactional
    public Map<String, Object> uploadDocument(UUID id, MultipartFile file, String docType) {
        Auth.require("student.update");
        access.assertAccess("student.update", id);
        var stored = files.store(file, "STUDENT", id, docType == null ? "OTHER" : docType.toUpperCase(), Set.of("pdf", "png", "jpg", "jpeg"));
        audit.record("STUDENT_DOCUMENT_UPLOADED", "student", id, null, Map.of("docType", String.valueOf(docType), "file", stored.fileName()));
        return Map.of("id", stored.documentId(), "url", files.signedUrl(stored.objectKey()));
    }

    public List<Map<String, Object>> photoHistory(UUID id) {
        access.assertAccess("student.update", id);
        return jdbc.sql("SELECT object_key AS key, replaced_at AS \"replacedAt\" FROM student_photo_history WHERE student_id = ? ORDER BY replaced_at DESC")
                .param(id).query().listOfRows().stream().peek(r -> r.put("url", files.signedUrl((String) r.remove("key")))).toList();
    }

    public List<Map<String, Object>> myChildren() {
        var u = Auth.user();
        if (u.guardianId() == null) return List.of();
        return jdbc.sql("""
                SELECT s.id, s.first_name AS "firstName", s.last_name AS "lastName", s.admission_no AS "admissionNo", s.photo_key AS "photoKey",
                       s.is_sample AS "isSample", cg.name AS "className", sec.name AS "sectionName", s.is_hosteller AS "hosteller", s.uses_transport AS "usesTransport"
                FROM student_guardian sg JOIN student s ON s.id = sg.student_id
                LEFT JOIN enrolment en ON en.student_id = s.id AND en.status = 'ACTIVE' LEFT JOIN section sec ON sec.id = en.section_id
                LEFT JOIN class_group cg ON cg.id = sec.class_group_id WHERE sg.guardian_id = ? ORDER BY s.date_of_birth""")
                .param(u.guardianId()).query().listOfRows().stream().peek(r -> r.put("photoUrl", files.signedUrl((String) r.remove("photoKey")))).toList();
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }
}
