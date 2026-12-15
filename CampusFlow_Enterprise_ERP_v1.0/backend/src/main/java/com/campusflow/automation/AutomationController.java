package com.campusflow.automation;

import com.campusflow.common.security.Auth;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/automation")
public class AutomationController {
    private final AutomationService service;
    private final AutomationScheduler scheduler;
    private final JdbcClient jdbc;

    public AutomationController(AutomationService service, AutomationScheduler scheduler, JdbcClient jdbc) {
        this.service = service;
        this.scheduler = scheduler;
        this.jdbc = jdbc;
    }

    @GetMapping("/triggers")
    public List<WorkflowCatalogue.TriggerInfo> triggers() { Auth.require("automation.manage"); return WorkflowCatalogue.TRIGGERS; }

    @GetMapping("/templates")
    public List<Map<String, Object>> templates() {
        Auth.require("automation.manage");
        return jdbc.sql("SELECT id, code, name, channel, subject, body, version FROM message_template ORDER BY name").query().listOfRows();
    }

    @PutMapping("/templates/{id}")
    public Map<String, Object> updateTemplate(@PathVariable UUID id, @RequestBody Map<String, String> body) {
        Auth.require("automation.manage");
        jdbc.sql("UPDATE message_template SET subject = ?, body = ?, version = version + 1, updated_at = now() WHERE id = ?")
                .params(body.get("subject"), body.get("body"), id).update();
        return Map.of("ok", true);
    }

    @GetMapping("/workflows")
    public List<Map<String, Object>> list() { return service.list(); }

    @PostMapping("/workflows")
    public Map<String, Object> create(@RequestBody AutomationService.WorkflowInput in) { return Map.of("id", service.save(null, in)); }

    @PutMapping("/workflows/{id}")
    public Map<String, Object> update(@PathVariable UUID id, @RequestBody AutomationService.WorkflowInput in) { return Map.of("id", service.save(id, in)); }

    @PostMapping("/workflows/{id}/enable")
    public Map<String, Object> enable(@PathVariable UUID id) { service.setEnabled(id, true); return Map.of("ok", true); }

    @PostMapping("/workflows/{id}/disable")
    public Map<String, Object> disable(@PathVariable UUID id) { service.setEnabled(id, false); return Map.of("ok", true); }

    @PostMapping("/workflows/{id}/pause")
    public Map<String, Object> pause(@PathVariable UUID id, @RequestParam(defaultValue = "24") int hours) { service.pause(id, hours); return Map.of("ok", true); }

    @GetMapping("/workflows/{id}/versions")
    public List<Map<String, Object>> versions(@PathVariable UUID id) { return service.versions(id); }

    @GetMapping("/executions")
    public List<Map<String, Object>> executions(@RequestParam(required = false) UUID workflowId, @RequestParam(defaultValue = "100") int limit) {
        return service.executions(workflowId, limit);
    }

    /** Manual override: runs the scheduled trigger scan for this institution now. */
    @PostMapping("/run-scheduled")
    public Map<String, Object> runNow() {
        Auth.require("automation.manage");
        return scheduler.runForCurrentInstitution();
    }
}
