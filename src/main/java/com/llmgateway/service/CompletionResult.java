package com.llmgateway.service;

import com.llmgateway.model.dto.GatewayResponse;
import com.llmgateway.ratelimit.RateLimitResult;

/**
 * Return value from {@link ChatService#complete(com.llmgateway.model.dto.GatewayRequest, Long)}.
 * Bundles the LLM response with rate-limit metadata and failover info so the controller
 * can apply the correct response headers.
 *
 * @param response         the gateway response
 * @param requestLimit     request-count rate-limit result; null when rate limiting is disabled
 * @param tokenLimit       token rate-limit result; null when rate limiting is disabled or for Ollama
 * @param fallbackProvider provider name used for failover, or null when the primary succeeded
 */
public record CompletionResult(
        GatewayResponse response,
        RateLimitResult requestLimit,
        RateLimitResult tokenLimit,
        String fallbackProvider) {
}
