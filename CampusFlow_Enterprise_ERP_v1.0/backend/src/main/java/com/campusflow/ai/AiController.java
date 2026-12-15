package com.campusflow.ai;

import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/ai")
public class AiController {
    private final AiService service;

    public AiController(AiService service) { this.service = service; }

    @GetMapping("/status")
    public Map<String, Object> status() { return service.status(); }

    @GetMapping("/early-warnings")
    public List<Map<String, Object>> earlyWarnings() { return service.earlyWarnings(); }
}
