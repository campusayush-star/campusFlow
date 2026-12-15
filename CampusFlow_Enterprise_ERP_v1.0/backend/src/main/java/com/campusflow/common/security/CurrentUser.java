package com.campusflow.common.security;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The authenticated principal, rebuilt from the verified access token on every request. */
public record CurrentUser(
        UUID userId,
        UUID institutionId,          // null for platform operators
        String email,
        String fullName,
        List<String> roles,
        Map<String, AccessScope> permissions,
        Set<UUID> campusIds,         // empty = all campuses
        UUID employeeId,
        UUID studentId,
        UUID guardianId,
        String portal) {

    public boolean has(String permission) { return permissions.containsKey(permission); }

    public AccessScope scope(String permission) { return permissions.get(permission); }

    public boolean isPlatformOperator() { return institutionId == null; }
}
