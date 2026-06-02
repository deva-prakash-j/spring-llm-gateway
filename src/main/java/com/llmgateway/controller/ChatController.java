package com.llmgateway.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.llmgateway.model.dto.GatewayRequest;
import com.llmgateway.model.dto.GatewayResponse;
import com.llmgateway.ratelimit.RateLimitResult;
import com.llmgateway.security.ApiKeyAuthFilter;
import com.llmgateway.service.ChatService;
import com.llmgateway.service.CompletionResult;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @PostMapping("/chat/completions")
    public ResponseEntity<GatewayResponse> chatCompletions(
            @Valid @RequestBody GatewayRequest request,
            HttpServletRequest httpRequest) {

        Long apiKeyId = (Long) httpRequest.getAttribute(ApiKeyAuthFilter.API_KEY_ID_ATTRIBUTE);
        CompletionResult result = chatService.complete(request, apiKeyId);

        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        applyRateLimitHeaders(builder, result.requestLimit(), result.tokenLimit());
        if (result.fallbackProvider() != null) {
            builder.header("X-Fallback-Provider", result.fallbackProvider());
        }
        builder.header("X-Guardrail-Applied", String.valueOf(result.guardrailApplied()));
        if (result.inputRedacted() || result.outputRedacted()) {
            builder.header("X-Guardrail-Redacted", "true");
        }
        return builder.body(result.response());
    }

    private void applyRateLimitHeaders(ResponseEntity.BodyBuilder builder,
                                       RateLimitResult req, RateLimitResult tkn) {
        if (req != null) {
            long resetSecs = req.resetEpochMillis() / 1000L;
            builder.header("X-RateLimit-Limit", String.valueOf(req.limit()));
            builder.header("X-RateLimit-Remaining", String.valueOf(req.remaining()));
            builder.header("X-RateLimit-Reset", String.valueOf(resetSecs));
        }
        if (tkn != null) {
            long resetSecs = tkn.resetEpochMillis() / 1000L;
            builder.header("X-TokenLimit-Limit", String.valueOf(tkn.limit()));
            builder.header("X-TokenLimit-Remaining", String.valueOf(tkn.remaining()));
            builder.header("X-TokenLimit-Reset", String.valueOf(resetSecs));
        }
    }
}
