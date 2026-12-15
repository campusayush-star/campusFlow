package com.campusflow.integration;

import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/integrations")
public class IntegrationController {
    private final IntegrationService service;

    public IntegrationController(IntegrationService service) { this.service = service; }

    @GetMapping
    public List<Map<String, Object>> list() { return service.list(); }

    @PutMapping("/{id}")
    public void configure(@PathVariable UUID id, @RequestBody IntegrationService.ConfigInput in) { service.configure(id, in); }

    @PostMapping("/{id}/test")
    public Map<String, Object> test(@PathVariable UUID id) { return service.test(id); }

    @PostMapping("/{id}/sync")
    public Map<String, Object> sync(@PathVariable UUID id) { return service.sync(id); }

    @PostMapping("/{id}/disconnect")
    public void disconnect(@PathVariable UUID id) { service.disconnect(id); }

    @GetMapping("/{id}/logs")
    public List<Map<String, Object>> logs(@PathVariable UUID id) { return service.logs(id); }

    @GetMapping("/mappings/{provider}")
    public List<Map<String, Object>> mappings(@PathVariable String provider) { return service.mappings(provider); }
}
