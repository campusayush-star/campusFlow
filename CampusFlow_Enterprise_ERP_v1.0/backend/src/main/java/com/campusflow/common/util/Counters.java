package com.campusflow.common.util;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Gap-free per-institution sequences (receipts, vouchers, admission numbers). Must run inside a transaction. */
@Component
public class Counters {
    private final JdbcClient jdbc;

    public Counters(JdbcClient jdbc) { this.jdbc = jdbc; }

    public long next(UUID institutionId, String key) {
        return jdbc.sql("""
                INSERT INTO institution_counter (institution_id, counter_key, current_value) VALUES (?, ?, 1)
                ON CONFLICT (institution_id, counter_key) DO UPDATE SET current_value = institution_counter.current_value + 1
                RETURNING current_value""")
                .params(institutionId, key).query(Long.class).single();
    }
}
