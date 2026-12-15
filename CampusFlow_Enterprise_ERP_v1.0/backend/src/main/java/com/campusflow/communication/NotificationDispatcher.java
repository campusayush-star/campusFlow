package com.campusflow.communication;

import com.campusflow.common.tenancy.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Background delivery from the outbox: claims due rows with SKIP LOCKED (safe
 * with several instances), respects quiet hours, retries with back-off and
 * marks permanent failures for the delivery-failure dashboard.
 */
@Component
public class NotificationDispatcher {
    private static final Logger log = LoggerFactory.getLogger(NotificationDispatcher.class);
    static final int MAX_ATTEMPTS = 5;
    private static final int[] BACKOFF_MINUTES = {1, 5, 15, 60, 240};

    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final Map<String, ChannelSender> senders;

    public NotificationDispatcher(JdbcClient jdbc, TransactionTemplate tx, List<ChannelSender> senders) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.senders = senders.stream().collect(Collectors.toMap(ChannelSender::channel, Function.identity()));
    }

    @Scheduled(fixedDelayString = "${campusflow.notifications.dispatch-interval:5000}", initialDelay = 10000)
    public void scheduled() {
        try { dispatchBatch(100); } catch (RuntimeException e) { log.warn("Dispatch cycle failed: {}", e.getMessage()); }
    }

    public int dispatchBatch(int limit) {
        List<Map<String, Object>> batch = TenantContext.asSystem(() -> tx.execute(s -> jdbc.sql("""
                UPDATE notification SET status = 'SENDING' WHERE id IN (
                    SELECT id FROM notification WHERE status IN ('QUEUED','DEFERRED') AND next_attempt_at <= now()
                    ORDER BY next_attempt_at LIMIT ? FOR UPDATE SKIP LOCKED)
                RETURNING id, institution_id, channel, recipient_address, recipient_name, subject, body, attempts""")
                .param(limit).query().listOfRows()));
        for (var n : batch) deliver(n);
        return batch.size();
    }

    private void deliver(Map<String, Object> n) {
        UUID id = (UUID) n.get("id");
        UUID inst = (UUID) n.get("institution_id");
        String channel = (String) n.get("channel");
        TenantContext.asTenant(inst, () -> tx.executeWithoutResult(s -> {
            OffsetDateTime deferUntil = quietHoursEnd(channel);
            if (deferUntil != null) {
                jdbc.sql("UPDATE notification SET status = 'DEFERRED', next_attempt_at = ?, last_error = 'Quiet hours' WHERE id = ?")
                        .params(deferUntil, id).update();
                return;
            }
            ChannelSender sender = senders.get(channel);
            int attempts = ((Number) n.get("attempts")).intValue() + 1;
            try {
                String providerId = sender.send(new ChannelSender.Outgoing(id, (String) n.get("recipient_address"),
                        (String) n.get("recipient_name"), (String) n.get("subject"), (String) n.get("body")));
                jdbc.sql("UPDATE notification SET status = 'SENT', attempts = ?, sent_at = now(), provider_message_id = ?, last_error = ? WHERE id = ?")
                        .params(attempts, providerId, sender.isSandbox() ? "Sandbox/mock adapter: not delivered to a real recipient" : null, id).update();
            } catch (Exception e) {
                boolean finalFailure = attempts >= MAX_ATTEMPTS;
                jdbc.sql("UPDATE notification SET status = ?, attempts = ?, next_attempt_at = ?, last_error = ? WHERE id = ?")
                        .params(finalFailure ? "FAILED" : "DEFERRED", attempts,
                                OffsetDateTime.now().plusMinutes(BACKOFF_MINUTES[Math.min(attempts - 1, BACKOFF_MINUTES.length - 1)]),
                                truncate(e.getMessage()), id).update();
            }
        }));
    }

    /** Returns the end of quiet hours if the channel is currently inside them (in-app and email are never deferred). */
    private OffsetDateTime quietHoursEnd(String channel) {
        if ("IN_APP".equals(channel) || "EMAIL".equals(channel)) return null;
        var cfg = jdbc.sql("""
                SELECT c.quiet_hours_start, c.quiet_hours_end, i.timezone FROM channel_config c JOIN institution i ON i.id = c.institution_id
                WHERE c.channel = ?""").param(channel).query().listOfRows().stream().findFirst().orElse(null);
        if (cfg == null || cfg.get("quiet_hours_start") == null) return null;
        ZoneId zone = ZoneId.of((String) cfg.get("timezone"));
        LocalTime start = ((java.sql.Time) cfg.get("quiet_hours_start")).toLocalTime();
        LocalTime end = ((java.sql.Time) cfg.get("quiet_hours_end")).toLocalTime();
        ZonedDateTime now = ZonedDateTime.now(zone);
        LocalTime t = now.toLocalTime();
        boolean inside = start.isAfter(end) ? (t.isAfter(start) || t.isBefore(end)) : (t.isAfter(start) && t.isBefore(end));
        if (!inside) return null;
        ZonedDateTime until = now.with(end);
        if (!until.isAfter(now)) until = until.plusDays(1);
        return until.toOffsetDateTime();
    }

    private static String truncate(String s) { return s == null ? "Unknown error" : s.length() > 480 ? s.substring(0, 480) : s; }
}
