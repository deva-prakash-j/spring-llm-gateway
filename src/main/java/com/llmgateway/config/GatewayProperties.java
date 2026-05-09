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

    @Data
    public static class ProviderProperties {
        private String type;       // "ollama", "openai", "gemini"
        private String baseUrl;
        private String apiKey;
        private List<String> models;
    }
}
