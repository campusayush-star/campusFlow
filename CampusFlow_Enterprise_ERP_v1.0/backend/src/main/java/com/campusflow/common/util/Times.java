package com.campusflow.common.util;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Converts JDBC temporal values (java.sql.Timestamp for timestamptz via getObject) to java.time types. */
public final class Times {
    private Times() {}

    public static OffsetDateTime odt(Object v) {
        if (v == null) return null;
        if (v instanceof OffsetDateTime o) return o;
        if (v instanceof java.sql.Timestamp t) return t.toInstant().atOffset(ZoneOffset.UTC);
        if (v instanceof Instant i) return i.atOffset(ZoneOffset.UTC);
        if (v instanceof java.util.Date d) return d.toInstant().atOffset(ZoneOffset.UTC);
        throw new IllegalArgumentException("Not a timestamp: " + v.getClass());
    }
}
