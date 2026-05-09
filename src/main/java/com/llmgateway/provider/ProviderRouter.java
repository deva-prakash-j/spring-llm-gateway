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

    public String getProviderName(String modelName) {
        return modelToProvider.get(modelName);
    }

    public String getProviderType(String modelName) {
        String providerName = modelToProvider.get(modelName);
        return providerName != null ? registry.getProviderType(providerName) : null;
    }
}