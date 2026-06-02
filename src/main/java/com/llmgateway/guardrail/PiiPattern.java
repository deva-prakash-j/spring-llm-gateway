package com.llmgateway.guardrail;

import java.util.regex.Pattern;

import lombok.Getter;

@Getter
public enum PiiPattern {

    EMAIL(
        "Email",
        Pattern.compile("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}"),
        "[REDACTED_EMAIL]"
    ),
    PHONE(
        "Phone",
        Pattern.compile("(\\+1[-.\\s]?)?(\\(?\\d{3}\\)?[-.\\s]?\\d{3}[-.\\s]?\\d{4})"),
        "[REDACTED_PHONE]"
    ),
    SSN(
        "SSN",
        Pattern.compile("\\b\\d{3}-\\d{2}-\\d{4}\\b"),
        "[REDACTED_SSN]"
    ),
    CREDIT_CARD(
        "CreditCard",
        Pattern.compile("\\b\\d{4}[-.\\s]?\\d{4}[-.\\s]?\\d{4}[-.\\s]?\\d{4}\\b"),
        "[REDACTED_CREDIT_CARD]"
    );

    private final String displayName;
    private final Pattern regex;
    private final String replacement;

    PiiPattern(String displayName, Pattern regex, String replacement) {
        this.displayName = displayName;
        this.regex = regex;
        this.replacement = replacement;
    }
}
