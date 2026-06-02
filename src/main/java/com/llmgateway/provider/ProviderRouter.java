package com.llmgateway.provider;

import java.util.HashMap;
import java.util.Map;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;

import com.llmgateway.config.GatewayProperties;
import com.llmgateway.exception.GatewayException;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;

@Component
@RequiredArgsConstructor
@Log4j2
public class ProviderRouter {

    private final GatewayProperties properties;
    private final ProviderRegistry registry;
    private final Map<String, String> modelToProvider = new HashMap<>();

    @PostConstruct
    public void init() {
        properties.getProviders().forEach((providerName, config) -> {
            config.getModels().forEach(model -> {
                String existing = modelToProvider.put(model, providerName);
                if (existing != null) {
                    log.warn("Model '{}' mapped to multiple providers: '{}' and '{}'. Using '{}'.",
                            model, existing, providerName, providerName);
                }
                log.debug("Mapped model '{}' → provider '{}'", model, providerName);
            });
        });
        log.info("Provider router initialized with {} model mappings: {}", modelToProvider.size(), modelToProvider);
    }

    public ChatModel route(String modelName) {
        String providerName = modelToProvider.get(modelName);
        if (providerName == null) {
            throw new GatewayException("MODEL_NOT_FOUND", 404,
                    "No provider configured for model: " + modelName);
        }
        return registry.getProvider(providerName);
    }

    /** Route directly to a named provider (used for failover). */
    public ChatModel routeByProviderName(String providerName) {
        return registry.getProvider(providerName);
    }

    public String getProviderName(String modelName) {
        return modelToProvider.get(modelName);
    }

    public String getProviderType(String modelName) {
        String providerName = modelToProvider.get(modelName);
        return providerName != null ? registry.getProviderType(providerName) : null;
    }

    /**
     * Returns {@code true} for cloud-hosted providers (OpenAI, Gemini) where token
     * budgeting makes sense; {@code false} for local providers like Ollama.
     */
    public boolean isCloudProvider(String modelName) {
        String type = getProviderType(modelName);
        return "openai".equalsIgnoreCase(type) || "gemini".equalsIgnoreCase(type);
    }

    /**
     * Returns {@code true} if the provider for the given model has {@code secured: true},
     * meaning PII guardrails should be applied.
     */
    public boolean isSecuredProvider(String modelName) {
        String providerName = modelToProvider.get(modelName);
        if (providerName == null) return false;
        GatewayProperties.ProviderProperties config = properties.getProviders().get(providerName);
        return config != null && config.isSecured();
    }

    /**
     * Finds an alternate provider suitable for failover.
     *
     * <ul>
     *   <li>openai ↔ gemini (both use the OpenAI-compatible API)</li>
     *   <li>ollama — no failover (local model)</li>
     * </ul>
     *
     * @param modelName the originally requested model
     * @return the failover provider name, or {@code null} if none is available
     */
    public String findFailoverProvider(String modelName) {
        String originalProvider = modelToProvider.get(modelName);
        if (originalProvider == null) return null;

        String originalType = registry.getProviderType(originalProvider);
        if (originalType == null || "ollama".equalsIgnoreCase(originalType)) return null;

        // openai → try gemini; gemini → try openai
        String targetType = "openai".equalsIgnoreCase(originalType) ? "gemini" : "openai";

        return properties.getProviders().entrySet().stream()
                .filter(e -> targetType.equalsIgnoreCase(e.getValue().getType()))
                .filter(e -> !e.getKey().equals(originalProvider))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }
}