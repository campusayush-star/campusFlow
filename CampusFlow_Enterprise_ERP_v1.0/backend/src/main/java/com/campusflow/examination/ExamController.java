package com.campusflow.examination;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams")
public class ExamController {
    private final ExamService service;

    public ExamController(ExamService service) { this.service = service; }

    @GetMapping
    public List<Map<String, Object>> list() { return service.list(); }

    @GetMapping("/grading-schemes")
    public List<Map<String, Object>> schemes() { return service.gradingSchemes(); }

    @GetMapping("/my-marking")
    public List<Map<String, Object>> myMarking() { return service.myMarking(); }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable UUID id) { return service.detail(id); }

    @PostMapping
    public Map<String, Object> create(@RequestBody ExamService.ExamInput in) { return Map.of("id", service.create(in)); }

    @GetMapping("/papers/{paperId}/marks")
    public Map<String, Object> sheet(@PathVariable UUID paperId, @RequestParam UUID sectionId) { return service.marksSheet(paperId, sectionId); }

    public record MarksBody(UUID sectionId, List<ExamService.MarkInput> marks, boolean submit) {}

    @PutMapping("/papers/{paperId}/marks")
    public Map<String, Object> save(@PathVariable UUID paperId, @RequestBody MarksBody b) {
        return Map.of("saved", service.saveMarks(paperId, b.sectionId(), b.marks(), b.submit()));
    }

    @PostMapping("/{id}/approve")
    public Map<String, Object> approve(@PathVariable UUID id) { service.approve(id); return Map.of("ok", true); }

    @PostMapping("/{id}/publish")
    public Map<String, Object> publish(@PathVariable UUID id) { return service.publish(id); }

    @GetMapping("/{id}/analysis")
    public Map<String, Object> analysis(@PathVariable UUID id) { return service.analysis(id); }

    @GetMapping("/students/{studentId}/results")
    public List<Map<String, Object>> results(@PathVariable UUID studentId) { return service.studentResults(studentId); }
}
