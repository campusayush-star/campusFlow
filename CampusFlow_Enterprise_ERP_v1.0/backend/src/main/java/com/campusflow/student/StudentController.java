package com.campusflow.student;

import com.campusflow.common.web.PageResult;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/students")
public class StudentController {
    private final StudentService service;

    public StudentController(StudentService service) { this.service = service; }

    @GetMapping
    public PageResult<Map<String, Object>> list(@RequestParam(required = false) String q, @RequestParam(required = false) UUID sectionId,
                                                @RequestParam(required = false) UUID classGroupId, @RequestParam(required = false) String status,
                                                @RequestParam(required = false) Boolean hosteller, @RequestParam(required = false) Boolean transport,
                                                @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        return service.list(q, sectionId, classGroupId, status, hosteller, transport, page, size);
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable UUID id) { return service.get(id); }

    @PostMapping
    public Map<String, Object> admit(@Valid @RequestBody StudentService.AdmissionInput in) { return service.admit(in); }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable UUID id, @Valid @RequestBody StudentService.UpdateInput in) {
        service.update(id, in);
        return Map.of("ok", true);
    }

    @PostMapping("/{id}/lifecycle")
    public Map<String, Object> lifecycle(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        return service.changeLifecycle(id, body.get("status"), body.get("reason"));
    }

    @PostMapping(value = "/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> photo(@PathVariable UUID id, @RequestPart("file") MultipartFile file,
                                     @RequestParam(required = false) Integer x, @RequestParam(required = false) Integer y,
                                     @RequestParam(required = false) Integer w, @RequestParam(required = false) Integer h,
                                     @RequestParam(defaultValue = "false") boolean consent) throws IOException {
        // A student's photo is personal data of a child: the uploader must confirm guardian consent every time.
        if (!consent) throw com.campusflow.common.web.ApiException.badRequest("Confirm that the guardian has consented to this photo");
        return service.uploadPhoto(id, file, x, y, w, h);
    }

    @GetMapping("/{id}/photo-history")
    public List<Map<String, Object>> photoHistory(@PathVariable UUID id) { return service.photoHistory(id); }

    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> document(@PathVariable UUID id, @RequestPart("file") MultipartFile file, @RequestParam(required = false) String docType) {
        return service.uploadDocument(id, file, docType);
    }

    @GetMapping("/my-children")
    public List<Map<String, Object>> children() { return service.myChildren(); }
}
