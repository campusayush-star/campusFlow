package com.campusflow.access;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/access")
public class AccessControlController {
    private final AccessControlService service;

    public AccessControlController(AccessControlService service) { this.service = service; }

    public record ScopeChange(String scope) {}
    public record NewRole(@NotBlank String code, @NotBlank String name, @NotBlank String portal, String description, UUID copyFromRoleId) {}
    public record NewUser(@NotBlank @Email String email, @NotBlank String fullName, String phone, @NotNull UUID roleId, UUID campusId) {}
    public record Grant(@NotNull UUID roleId, UUID campusId, OffsetDateTime validUntil) {}
    public record StatusChange(@NotBlank String status) {}

    @GetMapping("/matrix")
    public Map<String, Object> matrix() { return service.matrix(); }

    @PutMapping("/roles/{roleId}/permissions/{permission}")
    public Map<String, Object> set(@PathVariable UUID roleId, @PathVariable String permission, @RequestBody ScopeChange body) {
        service.setPermission(roleId, permission, body.scope());
        return Map.of("ok", true);
    }

    @PostMapping("/roles")
    public Map<String, Object> createRole(@Valid @RequestBody NewRole r) {
        return Map.of("id", service.createRole(r.code(), r.name(), r.portal(), r.description(), r.copyFromRoleId()));
    }

    @GetMapping("/users")
    public List<Map<String, Object>> users(@RequestParam(required = false) String q) { return service.users(q); }

    @PostMapping("/users")
    public Map<String, Object> createUser(@Valid @RequestBody NewUser u) {
        return service.createUser(u.email(), u.fullName(), u.phone(), u.roleId(), u.campusId());
    }

    @PostMapping("/users/{id}/roles")
    public Map<String, Object> grant(@PathVariable UUID id, @Valid @RequestBody Grant g) {
        service.grantRole(id, g.roleId(), g.campusId(), g.validUntil());
        return Map.of("ok", true);
    }

    @DeleteMapping("/users/{id}/roles/{userRoleId}")
    public Map<String, Object> revoke(@PathVariable UUID id, @PathVariable UUID userRoleId) {
        service.revokeRole(id, userRoleId);
        return Map.of("ok", true);
    }

    @PostMapping("/users/{id}/status")
    public Map<String, Object> status(@PathVariable UUID id, @Valid @RequestBody StatusChange s) {
        service.setStatus(id, s.status());
        return Map.of("ok", true);
    }

    @PostMapping("/users/{id}/reset-password")
    public Map<String, Object> reset(@PathVariable UUID id) { return service.resetPassword(id); }
}
