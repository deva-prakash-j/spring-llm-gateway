package com.llmgateway.ratelimit;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.stereotype.Service;

import com.llmgateway.config.GatewayProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;

/**
 * Redis sliding-window rate limiter.
 *
 * <p>Request window: sorted set {@code rate_limit:req:{apiKeyId}} — members are request UUIDs,
 * scores are epoch-millis timestamps.
 *
 * <p>Token window: sorted set {@code rate_limit:tkn:{apiKeyId}} — members are
 * {@code {uuid}:{tokenCount}}, scores are epoch-millis timestamps. Token counts are
 * summed post-removal so that only usage within the current 60-second window counts.
 */
@Service
@RequiredArgsConstructor
@Log4j2
public class RateLimiterService {

    private static final long WINDOW_MS = 60_000L;
    private static final long TTL_BUFFER_MS = 5_000L;

    private final RedisTemplate<String, String> redisTemplate;
    private final GatewayProperties gatewayProperties;

    /**
     * Sliding-window request-count check. Records the current request if allowed.
     */
    public RateLimitResult checkRequestLimit(String apiKeyId) {
        int limit = gatewayProperties.getRateLimit().getRequestsPerMinute();
        long now = System.currentTimeMillis();
        String key = "rate_limit:req:" + apiKeyId;

        ZSetOperations<String, String> ops = redisTemplate.opsForZSet();

        // Evict entries outside the window
        ops.removeRangeByScore(key, 0, now - WINDOW_MS);

        Long count = ops.zCard(key);
        long current = count != null ? count : 0L;
        long resetMs = computeResetTime(ops, key, now);

        if (current >= limit) {
            log.debug("Request rate limit exceeded for key {}: {}/{}", apiKeyId, current, limit);
            return RateLimitResult.blocked(limit, 0L, resetMs);
        }

        // Record this request
        ops.add(key, UUID.randomUUID().toString(), now);
        redisTemplate.expire(key, Duration.ofMillis(WINDOW_MS + TTL_BUFFER_MS));

        long remaining = limit - current - 1;
        // Recompute reset time after the add so it reflects the oldest entry
        resetMs = computeResetTime(ops, key, now);
        return RateLimitResult.allowed(limit, remaining, resetMs);
    }

    /**
     * Sliding-window token-count check (pre-request).
     * Does NOT record — call {@link #recordTokenUsage} after the LLM responds.
     */
    public RateLimitResult checkTokenLimit(String apiKeyId) {
        int limit = gatewayProperties.getRateLimit().getTokensPerMinute();
        long now = System.currentTimeMillis();
        String key = "rate_limit:tkn:" + apiKeyId;

        ZSetOperations<String, String> ops = redisTemplate.opsForZSet();
        ops.removeRangeByScore(key, 0, now - WINDOW_MS);

        Set<String> members = ops.range(key, 0, -1);
        long totalTokens = sumTokens(members);
        long resetMs = computeResetTime(ops, key, now);

        if (totalTokens >= limit) {
            log.debug("Token rate limit exceeded for key {}: {}/{}", apiKeyId, totalTokens, limit);
            return RateLimitResult.tokenBlocked(limit, totalTokens, resetMs);
        }

        long remaining = limit - totalTokens;
        return RateLimitResult.allowed(limit, remaining, resetMs);
    }

    /**
     * Records token usage after a successful LLM response (cloud providers only).
     */
    public void recordTokenUsage(String apiKeyId, int totalTokens) {
        long now = System.currentTimeMillis();
        String key = "rate_limit:tkn:" + apiKeyId;
        // Member encodes the token count so it can be summed during window checks
        String member = UUID.randomUUID() + ":" + totalTokens;

        ZSetOperations<String, String> ops = redisTemplate.opsForZSet();
        ops.add(key, member, now);
        redisTemplate.expire(key, Duration.ofMillis(WINDOW_MS + TTL_BUFFER_MS));
        log.debug("Recorded {} tokens for key {}", totalTokens, apiKeyId);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private long sumTokens(Set<String> members) {
        if (members == null) return 0L;
        long sum = 0L;
        for (String member : members) {
            int colon = member.lastIndexOf(':');
            if (colon >= 0) {
                try {
                    sum += Long.parseLong(member.substring(colon + 1));
                } catch (NumberFormatException ignored) {
                    log.warn("Malformed token member in Redis sorted set: {}", member);
                }
            }
        }
        return sum;
    }

    /**
     * Returns the epoch-millis when the oldest entry in the window will expire
     * (i.e. oldest score + window size). Falls back to {@code now + WINDOW_MS}
     * if the set is empty.
     */
    private long computeResetTime(ZSetOperations<String, String> ops, String key, long now) {
        // rangeWithScores(key, 0, 0) → sorted set rank 0 = lowest score = oldest entry
        Set<TypedTuple<String>> oldest = ops.rangeWithScores(key, 0, 0);
        if (oldest != null && !oldest.isEmpty()) {
            Double score = oldest.iterator().next().getScore();
            if (score != null) {
                return (long) (score + WINDOW_MS);
            }
        }
        return now + WINDOW_MS;
    }
}
