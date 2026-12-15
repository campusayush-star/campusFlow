package com.campusflow.student;

import com.campusflow.audit.AuditService;
import com.campusflow.common.events.DomainEvents;
import com.campusflow.common.security.Auth;
import com.campusflow.common.tenancy.TenantContext;
import com.campusflow.common.web.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Admissions CRM: enquiry → contact → visit → application → admission (or lost). */
@RestController
@RequestMapping("/api/v1/admissions")
public class AdmissionController {
    private static final Set<String> STAGES = Set.of("NEW", "CONTACTED", "VISIT_SCHEDULED", "APPLICATION", "ADMITTED", "LOST");
    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;
    private final AuditService audit;

    public AdmissionController(JdbcClient jdbc, ApplicationEventPublisher events, AuditService audit) {
        this.jdbc = jdbc;
        this.events = events;
        this.audit = audit;
    }

    public record EnquiryInput(@NotBlank String studentName, String guardianName, @NotBlank String phone, String email,
                               UUID programId, UUID campusId, String source, String notes) {}

    @GetMapping("/enquiries")
    public List<Map<String, Object>> list(@RequestParam(required = false) String stage) {
        Auth.require("admission.manage");
        return jdbc.sql("""
                SELECT e.id, e.student_name AS "studentName", e.guardian_name AS "guardianName", e.phone, e.email, e.source, e.stage, e.notes,
                       p.name AS "program", c.name AS "campus", u.full_name AS "assignedTo", e.created_at AS "createdAt", e.updated_at AS "updatedAt"
                FROM admission_enquiry e LEFT JOIN program p ON p.id = e.program_id LEFT JOIN campus c ON c.id = e.campus_id
                LEFT JOIN app_user u ON u.id = e.assigned_to WHERE (CAST(:st AS text) IS NULL OR e.stage = :st) ORDER BY e.created_at DESC LIMIT 300""")
                .param("st", stage).query().listOfRows();
    }

    @GetMapping("/funnel")
    public List<Map<String, Object>> funnel() {
        Auth.require("admission.manage");
        return jdbc.sql("SELECT stage, count(*) AS count FROM admission_enquiry GROUP BY stage").query().listOfRows();
    }

    @PostMapping("/enquiries")
    @Transactional
    public Map<String, Object> create(@Valid @RequestBody EnquiryInput in) {
        Auth.require("admission.manage");
        UUID inst = TenantContext.requireInstitutionId();
        UUID id = jdbc.sql("""
                INSERT INTO admission_enquiry (institution_id, campus_id, program_id, student_name, guardian_name, phone, email, source, notes, assigned_to)
                VALUES (?,?,?,?,?,?,?,?,?,?) RETURNING id""")
                .params(inst, in.campusId(), in.programId(), in.studentName(), in.guardianName(), in.phone(), in.email(),
                        in.source() == null ? "WALK_IN" : in.source(), in.notes(), Auth.user().userId()).query(UUID.class).single();
        audit.record("ENQUIRY_CREATED", "admission_enquiry", id, null, in);
        events.publishEvent(new DomainEvents.AdmissionEnquiryCreated(inst, id, in.studentName()));
        return Map.of("id", id);
    }

    @PostMapping("/enquiries/{id}/stage")
    @Transactional
    public Map<String, Object> stage(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        Auth.require("admission.manage");
        String stage = body.get("stage");
        if (!STAGES.contains(stage)) throw ApiException.badRequest("Unknown stage");
        String old = jdbc.sql("SELECT stage FROM admission_enquiry WHERE id = ?").param(id).query(String.class).optional()
                .orElseThrow(() -> ApiException.notFound("Enquiry"));
        jdbc.sql("UPDATE admission_enquiry SET stage = ?, notes = coalesce(?, notes), updated_at = now() WHERE id = ?")
                .params(stage, body.get("notes"), id).update();
        audit.record("ENQUIRY_STAGE", "admission_enquiry", id, Map.of("stage", old), Map.of("stage", stage));
        return Map.of("ok", true);
    }
}
