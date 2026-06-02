package com.llmgateway.config;

import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

@Data
@ConfigurationProperties(prefix = "gateway")
public class GatewayProperties {

    private Map<String, ProviderProperties> providers;
    private String defaultProvider;
    private AuthProperties auth = new AuthProperties();
    private RateLimitProperties rateLimit = new RateLimitProperties();
    private RetryProperties retry = new RetryProperties();
    private GuardrailProperties guardrail = new GuardrailProperties();

    @Data
    public static class ProviderProperties {
        private String type;       // "ollama", "openai", "gemini"
        private String baseUrl;
        private String apiKey;
        private List<String> models;
        private boolean secured = false;
    }

    @Data
    public static class AuthProperties {
        private boolean enabled = true;
        private String header = "Authorization";
    }

    @Data
    public static class RateLimitProperties {
        private boolean enabled = true;
        private int requestsPerMinute = 60;
        private int tokensPerMinute = 100000;
        private String storage = "redis";
    }

    @Data
    public static class RetryProperties {
        private int maxAttempts = 3;
        private long backoffMs = 500;
        private boolean failoverEnabled = true;
    }

    @Data
    public static class GuardrailProperties {
        private boolean enabled = true;
        private String action = "REDACT";   // REJECT or REDACT
        private PatternProperties patterns = new PatternProperties();
    }

    @Data
    public static class PatternProperties {
        private boolean email = true;
        private boolean phone = true;
        private boolean ssn = true;
        private boolean creditCard = true;
    }
}
