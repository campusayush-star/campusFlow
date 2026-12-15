package com.campusflow.common.security;

import com.campusflow.common.CampusFlowProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fixed-window rate limiter. Uses Redis (shared across instances) when
 * enabled, otherwise an in-process window (single instance / tests).
 */
@Component
public class RateLimiter {
    private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);
    private final StringRedisTemplate redis;
    private final ConcurrentHashMap<String, long[]> local = new ConcurrentHashMap<>();

    public RateLimiter(CampusFlowProperties props, ObjectProvider<StringRedisTemplate> redis) {
        this.redis = props.redis() != null && props.redis().enabled() ? redis.getIfAvailable() : null;
    }

    /** @return true if the call is allowed */
    public boolean tryAcquire(String key, int limit, Duration window) {
        if (redis != null) {
            try {
                String k = "cf:rl:" + key;
                Long n = redis.opsForValue().increment(k);
                if (n != null && n == 1L) redis.expire(k, window);
                return n == null || n <= limit;
            } catch (RuntimeException e) {
                log.warn("Redis rate limiter unavailable, falling back to local window: {}", e.getMessage());
            }
        }
        long now = Instant.now().toEpochMilli();
        long[] w = local.compute(key, (k, v) -> {
            if (v == null || now - v[0] > window.toMillis()) return new long[]{now, 1};
            v[1]++;
            return v;
        });
        return w[1] <= limit;
    }
}
