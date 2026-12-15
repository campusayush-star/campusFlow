package com.campusflow.dashboard;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {
    private final DashboardService service;
    private final MyHomeService home;

    public DashboardController(DashboardService service, MyHomeService home) {
        this.service = service;
        this.home = home;
    }

    @GetMapping("/widgets")
    public Map<String, Object> widgets() { return Map.of("available", service.available(), "layout", service.layout()); }

    @PutMapping("/layout")
    public void layout(@RequestBody List<String> widgetIds) { service.saveLayout(widgetIds); }

    @GetMapping("/command-centre")
    public Map<String, Object> data(@RequestParam(required = false) UUID campusId,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.data(campusId, from, to);
    }

    @GetMapping("/me")
    public Map<String, Object> me() { return home.home(); }
}
