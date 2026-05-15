package com.llmgateway.provider;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.management.ModelManagementOptions;
import org.springframework.ai.ollama.management.PullModelStrategy;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.stereotype.Component;

import com.llmgateway.config.GatewayProperties;
import com.llmgateway.config.GatewayProperties.ProviderProperties;
import com.llmgateway.exception.GatewayException;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;

@Component
@RequiredArgsConstructor
@Log4j2
public class ProviderRegistry {
    

    private final GatewayProperties properties;
    private final Map<String, ChatModel> providers = new HashMap<>();

        @PostConstruct
    public void init() {
        properties.getProviders().forEach((name, config) -> {
            ChatModel model = createChatModel(name, config);
            providers.put(name, model);
            log.info("Registered provider: {} (type={}, models={})", name, config.getType(), config.getModels());
        });
        log.info("Provider registry initialized with {} providers: {}", providers.size(), providers.keySet());
    }

    private ChatModel createChatModel(String name, ProviderProperties config) {
        return switch (config.getType().toLowerCase()) {
            case "ollama" -> createOllamaModel(config);
            case "openai" -> createOpenAiModel(config);
            case "gemini" -> createGeminiModel(config);
            default -> throw new GatewayException("INVALID_PROVIDER", 500,
                    "Unknown provider type: " + config.getType());
        };
    }

    private ChatModel createOllamaModel(ProviderProperties config) {
        OllamaApi api = OllamaApi.builder()
                .baseUrl(config.getBaseUrl())
                .build();
        return OllamaChatModel.builder()
                .ollamaApi(api)
                .defaultOptions(OllamaChatOptions.builder()
                        .model(config.getModels().get(0))
                        .build())
                .modelManagementOptions(ModelManagementOptions.builder()
                        .pullModelStrategy(PullModelStrategy.NEVER)
                        .build())
                .build();
    }

    private ChatModel createOpenAiModel(ProviderProperties config) {
        OpenAiApi openAiApi = OpenAiApi.builder()
                .baseUrl(config.getBaseUrl())
                .apiKey(config.getApiKey())
                .build();
        return OpenAiChatModel.builder()
                .openAiApi(openAiApi)
                .defaultOptions(OpenAiChatOptions.builder()
                        .model(config.getModels().get(0))
                        .build())
                .build();
    }

    private ChatModel createGeminiModel(ProviderProperties config) {
        OpenAiApi openAiApi = OpenAiApi.builder()
                .baseUrl(config.getBaseUrl())
                .apiKey(config.getApiKey())
                .build();
        return OpenAiChatModel.builder()
                .openAiApi(openAiApi)
                .defaultOptions(OpenAiChatOptions.builder()
                        .model(config.getModels().get(0))
                        .build())
                .build();
    }

    public ChatModel getProvider(String providerName) {
        ChatModel model = providers.get(providerName);
        if (model == null) {
            throw new GatewayException("PROVIDER_NOT_FOUND", 404,
                    "No provider registered with name: " + providerName);
        }
        return model;
    }

    public Set<String> getAvailableProviders() {
        return Collections.unmodifiableSet(providers.keySet());
    }

    public String getProviderType(String providerName) {
        ProviderProperties config = properties.getProviders().get(providerName);
        return config != null ? config.getType() : null;
    }
}
