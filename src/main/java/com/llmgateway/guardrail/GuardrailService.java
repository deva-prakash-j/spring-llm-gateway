package com.llmgateway.guardrail;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;

import org.springframework.stereotype.Service;

import com.llmgateway.config.GatewayProperties;
import com.llmgateway.model.dto.ChatMessage;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class GuardrailService {

    private final GatewayProperties properties;

    public GuardrailResult scanInput(List<ChatMessage> messages) {
        StringBuilder combined = new StringBuilder();
        for (ChatMessage msg : messages) {
            if ("user".equalsIgnoreCase(msg.getRole())) {
                combined.append(msg.getContent()).append("\n");
            }
        }
        return scan(combined.toString());
    }

    public GuardrailResult scanOutput(String responseContent) {
        return scan(responseContent);
    }

    private GuardrailResult scan(String text) {
        Set<PiiPattern> matched = EnumSet.noneOf(PiiPattern.class);
        String redacted = text;

        for (PiiPattern pattern : getEnabledPatterns()) {
            Matcher matcher = pattern.getRegex().matcher(redacted);
            if (matcher.find()) {
                matched.add(pattern);
                redacted = matcher.replaceAll(pattern.getReplacement());
            }
        }

        if (matched.isEmpty()) {
            return GuardrailResult.clean(text);
        }

        log.info("PII detected: types={}", matched);
        return GuardrailResult.builder()
                .detected(true)
                .matchedTypes(matched)
                .redactedText(redacted)
                .build();
    }

    private Set<PiiPattern> getEnabledPatterns() {
        GatewayProperties.PatternProperties patterns = properties.getGuardrail().getPatterns();
        Set<PiiPattern> enabled = EnumSet.noneOf(PiiPattern.class);

        if (patterns.isEmail()) enabled.add(PiiPattern.EMAIL);
        if (patterns.isPhone()) enabled.add(PiiPattern.PHONE);
        if (patterns.isSsn()) enabled.add(PiiPattern.SSN);
        if (patterns.isCreditCard()) enabled.add(PiiPattern.CREDIT_CARD);

        return enabled;
    }

    public GuardrailAction getAction() {
        return GuardrailAction.valueOf(properties.getGuardrail().getAction().toUpperCase());
    }

    public boolean isEnabled() {
        return properties.getGuardrail().isEnabled();
    }
}
