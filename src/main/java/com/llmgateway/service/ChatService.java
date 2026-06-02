package com.llmgateway.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Service;

import com.llmgateway.config.GatewayProperties;
import com.llmgateway.exception.GatewayException;
import com.llmgateway.guardrail.GuardrailAction;
import com.llmgateway.guardrail.GuardrailResult;
import com.llmgateway.guardrail.GuardrailService;
import com.llmgateway.guardrail.PiiPattern;
import com.llmgateway.model.dto.ChatChoice;
import com.llmgateway.model.dto.ChatMessage;
import com.llmgateway.model.dto.GatewayRequest;
import com.llmgateway.model.dto.GatewayResponse;
import com.llmgateway.model.dto.TokenUsage;
import com.llmgateway.provider.ProviderRouter;
import com.llmgateway.ratelimit.RateLimitResult;
import com.llmgateway.ratelimit.RateLimiterService;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;

@Service
@RequiredArgsConstructor
@Log4j2
public class ChatService {

    private final ProviderRouter providerRouter;
    private final GatewayProperties gatewayProperties;
    private final RateLimiterService rateLimiterService;
    private final GuardrailService guardrailService;

    public CompletionResult complete(GatewayRequest request, Long apiKeyId) {
        List<Message> messages = request.getMessages().stream()
                .map(this::toMessage)
                .toList();

        ChatModel chatModel = providerRouter.route(request.getModel());
        String providerType = providerRouter.getProviderType(request.getModel());
        boolean isCloud = providerRouter.isCloudProvider(request.getModel());
        ChatOptions options = buildChatOptions(providerType, request);

        log.info("Routing model '{}' to provider type '{}'", request.getModel(), providerType);

        // ── Rate limiting (pre-request) ───────────────────────────────────────
        boolean rateLimitActive = gatewayProperties.getRateLimit().isEnabled() && apiKeyId != null;
        String keyId = apiKeyId != null ? apiKeyId.toString() : null;

        RateLimitResult reqLimit = null;
        RateLimitResult tknLimit = null;

        if (rateLimitActive) {
            reqLimit = rateLimiterService.checkRequestLimit(keyId);
            if (!reqLimit.allowed()) {
                long secs = waitSeconds(reqLimit.resetEpochMillis());
                throw new GatewayException("RATE_LIMITED", 429,
                        "Request rate limit exceeded. Try again in " + secs + " seconds.");
            }

            if (isCloud) {
                tknLimit = rateLimiterService.checkTokenLimit(keyId);
                if (!tknLimit.allowed()) {
                    long secs = waitSeconds(tknLimit.resetEpochMillis());
                    long used = tknLimit.currentUsage() != null ? tknLimit.currentUsage() : 0L;
                    throw new GatewayException("TOKEN_RATE_LIMITED", 429,
                            String.format("Token rate limit exceeded (%,d / %,d tokens used). Try again in %d seconds.",
                                    used, tknLimit.limit(), secs));
                }
            }
        }

        // ── Input guardrail (pre-request) ─────────────────────────────────────
        boolean guardrailApplied = guardrailService.isEnabled()
                && providerRouter.isSecuredProvider(request.getModel());
        boolean inputRedacted = false;

        if (guardrailApplied) {
            GuardrailResult scanResult = guardrailService.scanInput(request.getMessages());
            if (scanResult.isDetected()) {
                GuardrailAction action = guardrailService.getAction();
                if (action == GuardrailAction.REJECT) {
                    String types = scanResult.getMatchedTypes().stream()
                            .map(PiiPattern::getDisplayName)
                            .reduce((a, b) -> a + ", " + b)
                            .orElse("UNKNOWN");
                    throw new GatewayException("PII_DETECTED", 400,
                            "Request blocked: PII detected in input [" + types + "]");
                }
                // REDACT: replace message content with redacted versions
                inputRedacted = true;
                messages = redactMessages(request.getMessages());
                log.info("PII redacted from input: types={}", scanResult.getMatchedTypes());
            }
        }

        // ── Call LLM with retry + failover ────────────────────────────────────
        Prompt prompt = new Prompt(messages, options);
        GatewayProperties.RetryProperties retryCfg = gatewayProperties.getRetry();
        int maxAttempts = retryCfg.getMaxAttempts();

        Exception lastException = null;

        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            if (attempt > 0) {
                long backoff = retryCfg.getBackoffMs() * (1L << (attempt - 1));
                log.warn("Retry attempt {}/{} for model '{}' after {}ms backoff",
                        attempt, maxAttempts - 1, request.getModel(), backoff);
                try {
                    Thread.sleep(backoff);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new GatewayException("PROVIDER_ERROR", 502, "Request interrupted during retry");
                }
            }
            try {
                ChatResponse response = chatModel.call(prompt);
                GatewayResponse gatewayResponse = mapToGatewayResponse(request.getModel(), response);
                recordTokens(rateLimitActive, isCloud, keyId, gatewayResponse);
                boolean outputRedacted = applyOutputGuardrail(guardrailApplied, gatewayResponse);
                return new CompletionResult(gatewayResponse, reqLimit, tknLimit, null,
                        guardrailApplied, inputRedacted, outputRedacted);
            } catch (GatewayException | IllegalArgumentException e) {
                throw e; // don't retry our own exceptions
            } catch (Exception e) {
                log.warn("Provider call failed on attempt {}/{}: {}", attempt + 1, maxAttempts, e.getMessage());
                lastException = e;
            }
        }

        // All retries exhausted — try failover if enabled
        if (retryCfg.isFailoverEnabled()) {
            String failoverProviderName = providerRouter.findFailoverProvider(request.getModel());
            if (failoverProviderName != null) {
                log.warn("All {} retries failed for model '{}'. Attempting failover to provider '{}'.",
                        maxAttempts, request.getModel(), failoverProviderName);
                try {
                    ChatModel failoverModel = providerRouter.routeByProviderName(failoverProviderName);
                    ChatResponse response = failoverModel.call(prompt);
                    GatewayResponse gatewayResponse = mapToGatewayResponse(request.getModel(), response);
                    recordTokens(rateLimitActive, isCloud, keyId, gatewayResponse);
                    boolean outputRedacted = applyOutputGuardrail(guardrailApplied, gatewayResponse);
                    return new CompletionResult(gatewayResponse, reqLimit, tknLimit, failoverProviderName,
                            guardrailApplied, inputRedacted, outputRedacted);
                } catch (Exception e) {
                    log.error("Failover to '{}' also failed: {}", failoverProviderName, e.getMessage());
                    throw new GatewayException("PROVIDER_ERROR", 502,
                            "All providers failed after " + maxAttempts + " retries and failover", e);
                }
            }
        }

        throw new GatewayException("PROVIDER_ERROR", 502,
                "All providers failed after " + maxAttempts + " retries", lastException);
    }

    private void recordTokens(boolean rateLimitActive, boolean isCloud,
                               String keyId, GatewayResponse gatewayResponse) {
        if (rateLimitActive && isCloud && gatewayResponse.getUsage() != null) {
            rateLimiterService.recordTokenUsage(keyId, gatewayResponse.getUsage().getTotalTokens().intValue());
        }
    }

    private boolean applyOutputGuardrail(boolean guardrailApplied, GatewayResponse gatewayResponse) {
        if (!guardrailApplied) return false;

        boolean redacted = false;
        for (var choice : gatewayResponse.getChoices()) {
            if (choice.getMessage() != null && choice.getMessage().getContent() != null) {
                GuardrailResult result = guardrailService.scanOutput(choice.getMessage().getContent());
                if (result.isDetected()) {
                    choice.getMessage().setContent(result.getRedactedText());
                    redacted = true;
                    log.info("PII redacted from output: types={}", result.getMatchedTypes());
                }
            }
        }
        return redacted;
    }

    // ── private helpers ───────────────────────────────────────────────────────

    private List<Message> redactMessages(List<ChatMessage> originalMessages) {
        return originalMessages.stream()
                .map(msg -> {
                    if ("user".equalsIgnoreCase(msg.getRole())) {
                        GuardrailResult result = guardrailService.scanOutput(msg.getContent());
                        ChatMessage redacted = ChatMessage.builder()
                                .role(msg.getRole())
                                .content(result.getRedactedText())
                                .build();
                        return toMessage(redacted);
                    }
                    return toMessage(msg);
                })
                .toList();
    }

    private long waitSeconds(long resetEpochMillis) {
        return Math.max(0L, (resetEpochMillis - System.currentTimeMillis()) / 1000L);
    }

    private ChatOptions buildChatOptions(String providerType, GatewayRequest request) {
        return switch (providerType.toLowerCase()) {
            case "ollama" -> buildOllamaOptions(request);
            case "openai", "gemini" -> buildOpenAiOptions(request);
            default -> throw new IllegalArgumentException("Unknown provider type: " + providerType);
        };
    }

    private OllamaChatOptions buildOllamaOptions(GatewayRequest request) {
        OllamaChatOptions.Builder builder = OllamaChatOptions.builder()
                .model(request.getModel());
        if (request.getTemperature() != null) builder.temperature(request.getTemperature());
        if (request.getMaxTokens() != null) builder.numPredict(request.getMaxTokens());
        if (request.getTopP() != null) builder.topP(request.getTopP());
        return builder.build();
    }

    private OpenAiChatOptions buildOpenAiOptions(GatewayRequest request) {
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder()
                .model(request.getModel());
        if (request.getTemperature() != null) builder.temperature(request.getTemperature());
        if (request.getMaxTokens() != null) builder.maxTokens(request.getMaxTokens());
        if (request.getTopP() != null) builder.topP(request.getTopP());
        return builder.build();
    }

    private Message toMessage(ChatMessage message) {
        return switch (message.getRole().toLowerCase()) {
            case "system" -> new SystemMessage(message.getContent());
            case "user" -> new UserMessage(message.getContent());
            case "assistant" -> new AssistantMessage(message.getContent());
            default -> throw new IllegalArgumentException("Invalid role: " + message.getRole());
        };
    }

    private GatewayResponse mapToGatewayResponse(String model, ChatResponse response) {
        List<ChatChoice> choices = IntStream.range(0, response.getResults().size())
                .mapToObj(i -> {
                    var generation = response.getResults().get(i);
                    return ChatChoice.builder()
                            .index(i)
                            .message(ChatMessage.builder()
                                    .role("assistant")
                                    .content(generation.getOutput().getText())
                                    .build())
                            .finishReason(
                                    generation.getMetadata() != null
                                            ? generation.getMetadata().getFinishReason()
                                            : null)
                            .build();
                })
                .toList();

        var usage = response.getMetadata() != null && response.getMetadata().getUsage() != null
                ? response.getMetadata().getUsage()
                : null;

        return GatewayResponse.builder()
                .id("chatcmpl-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24))
                .object("chat.completion")
                .created(Instant.now().getEpochSecond())
                .model(model)
                .choices(choices)
                .usage(usage != null
                        ? TokenUsage.builder()
                                .promptTokens(usage.getPromptTokens().longValue())
                                .completionTokens(usage.getCompletionTokens().longValue())
                                .totalTokens(usage.getTotalTokens().longValue())
                                .build()
                        : null)
                .build();
    }
}
