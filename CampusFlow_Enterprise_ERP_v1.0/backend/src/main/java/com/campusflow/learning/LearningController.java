package com.campusflow.learning;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/learning")
public class LearningController {
    private final LearningService service;

    public LearningController(LearningService service) { this.service = service; }

    @GetMapping("/syllabus")
    public List<Map<String, Object>> syllabus(@RequestParam UUID sectionId, @RequestParam UUID subjectId) { return service.syllabus(sectionId, subjectId); }

    @GetMapping("/syllabus/progress")
    public List<Map<String, Object>> progress() { return service.syllabusProgress(); }

    @PostMapping("/syllabus")
    public Map<String, Object> addTopic(@RequestBody Map<String, String> b) {
        return Map.of("id", service.addTopic(UUID.fromString(b.get("sectionId")), UUID.fromString(b.get("subjectId")), Integer.parseInt(b.getOrDefault("unit", "1")),
                b.get("chapter"), b.get("topic"), b.get("sessionType"), b.get("plannedDate") == null ? null : LocalDate.parse(b.get("plannedDate")), b.get("objectives")));
    }

    @PostMapping("/syllabus/{id}/status")
    public Map<String, Object> topic(@PathVariable UUID id, @RequestBody Map<String, String> b) {
        service.updateTopic(id, b.get("status"), b.get("completedDate") == null ? null : LocalDate.parse(b.get("completedDate")));
        return Map.of("ok", true);
    }

    @GetMapping("/materials")
    public List<Map<String, Object>> materials(@RequestParam(required = false) UUID sectionId, @RequestParam(required = false) UUID subjectId) {
        return service.materials(sectionId, subjectId);
    }

    @PostMapping(value = "/materials", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> upload(@RequestParam UUID sectionId, @RequestParam UUID subjectId, @RequestParam String title,
                                      @RequestParam(required = false) String description, @RequestParam(required = false) String type,
                                      @RequestPart(name = "file", required = false) MultipartFile file, @RequestParam(required = false) String url,
                                      @RequestParam(required = false) List<UUID> studentIds) {
        return Map.of("id", service.uploadMaterial(sectionId, subjectId, title, description, type, file, url, studentIds));
    }

    @GetMapping("/assignments")
    public List<Map<String, Object>> assignments(@RequestParam(required = false) UUID sectionId) { return service.assignments(sectionId); }

    @PostMapping("/assignments")
    public Map<String, Object> create(@RequestBody LearningService.AssignmentInput in) { return Map.of("id", service.createAssignment(in)); }

    @GetMapping("/assignments/{id}")
    public Map<String, Object> detail(@PathVariable UUID id) { return service.assignmentDetail(id); }

    @GetMapping("/students/{studentId}/assignments")
    public List<Map<String, Object>> studentAssignments(@PathVariable UUID studentId) { return service.studentAssignments(studentId); }

    @PostMapping(value = "/assignments/{id}/submit", consumes = {MediaType.MULTIPART_FORM_DATA_VALUE})
    public Map<String, Object> submit(@PathVariable UUID id, @RequestParam(required = false) String text,
                                      @RequestPart(name = "file", required = false) MultipartFile file) {
        return service.submit(id, text, file);
    }

    @PostMapping("/submissions/{id}/evaluate")
    public Map<String, Object> evaluate(@PathVariable UUID id, @RequestBody Map<String, Object> b) {
        service.evaluate(id, b.get("marks") == null ? null : new BigDecimal(b.get("marks").toString()), (String) b.get("feedback"),
                Boolean.TRUE.equals(b.get("requestResubmission")));
        return Map.of("ok", true);
    }

    @PostMapping("/assignments/{id}/publish")
    public Map<String, Object> publish(@PathVariable UUID id) { service.publishResults(id); return Map.of("ok", true); }
}
