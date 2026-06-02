package com.llmgateway.guardrail;

import java.util.Set;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class GuardrailResult {

    private final boolean detected;
    private final Set<PiiPattern> matchedTypes;
    private final String redactedText;

    public static GuardrailResult clean(String originalText) {
        return GuardrailResult.builder()
                .detected(false)
                .matchedTypes(Set.of())
                .redactedText(originalText)
                .build();
    }
}
