package com.campusflow.common.web;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;

/**
 * JDBC row maps carry java.sql.Date / java.sql.Time values. They are written
 * as plain ISO dates ("2026-12-15") and times ("08:45") rather than as
 * midnight-UTC timestamps, which would shift dates in browsers west of UTC.
 */
@Configuration
public class JsonConfig {

    @Bean
    SimpleModule sqlTemporalModule() {
        SimpleModule m = new SimpleModule("campusflow-sql-temporal");
        m.addSerializer(java.sql.Date.class, new StdSerializer<>(java.sql.Date.class) {
            @Override
            public void serialize(java.sql.Date value, JsonGenerator gen, SerializationContext ctx) {
                gen.writeString(value.toLocalDate().toString());
            }
        });
        m.addSerializer(java.sql.Time.class, new StdSerializer<>(java.sql.Time.class) {
            @Override
            public void serialize(java.sql.Time value, JsonGenerator gen, SerializationContext ctx) {
                gen.writeString(value.toLocalTime().toString());
            }
        });
        m.addSerializer(org.postgresql.util.PGobject.class, new StdSerializer<>(org.postgresql.util.PGobject.class) {
            @Override
            public void serialize(org.postgresql.util.PGobject value, JsonGenerator gen, SerializationContext ctx) {
                String t = value.getType();
                if (value.getValue() == null) gen.writeNull();
                else if ("json".equals(t) || "jsonb".equals(t)) gen.writeRawValue(value.getValue());   // already valid JSON from PostgreSQL
                else gen.writeString(value.getValue());
            }
        });
        return m;
    }
}
