package com.campusflow.common.util;

import java.util.Collection;
import java.util.UUID;
import java.util.stream.Collectors;

/** Builds PostgreSQL array literals for binding as text and casting in SQL: {@code ANY(CAST(:ids AS uuid[]))}. */
public final class SqlArrays {
    private SqlArrays() {}

    public static String uuids(Collection<UUID> ids) {
        if (ids == null) return null;
        return ids.stream().map(UUID::toString).collect(Collectors.joining(",", "{", "}"));
    }
}
