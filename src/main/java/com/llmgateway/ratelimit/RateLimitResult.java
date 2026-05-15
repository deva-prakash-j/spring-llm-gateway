package com.llmgateway.ratelimit;

/**
 * Immutable result from a rate-limit check.
 *
 * @param allowed          whether the request is permitted
 * @param limit            the configured limit (requests or tokens per window)
 * @param remaining        remaining capacity after this check
 * @param resetEpochMillis epoch-millis when the oldest window entry expires
 * @param currentUsage     total tokens used in the window (token checks only; null for request checks)
 */
public record RateLimitResult(
        boolean allowed,
        int limit,
        long remaining,
        long resetEpochMillis,
        Long currentUsage) {

    public static RateLimitResult allowed(int limit, long remaining, long resetEpochMillis) {
        return new RateLimitResult(true, limit, remaining, resetEpochMillis, null);
    }

    public static RateLimitResult blocked(int limit, long remaining, long resetEpochMillis) {
        return new RateLimitResult(false, limit, remaining, resetEpochMillis, null);
    }

    public static RateLimitResult tokenBlocked(int limit, long currentUsage, long resetEpochMillis) {
        return new RateLimitResult(false, limit, 0L, resetEpochMillis, currentUsage);
    }
}
