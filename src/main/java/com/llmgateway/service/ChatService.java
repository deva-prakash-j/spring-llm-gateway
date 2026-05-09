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

import com.llmgateway.model.dto.ChatChoice;
import com.llmgateway.model.dto.ChatMessage;
import com.llmgateway.model.dto.GatewayRequest;
import com.llmgateway.model.dto.GatewayResponse;
import com.llmgateway.model.dto.TokenUsage;
import com.llmgateway.provider.ProviderRouter;

import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;

@Service
@RequiredArgsConstructor
@Log4j2
public class ChatService {
    
    private final ProviderRouter providerRouter;

    public GatewayResponse complete(GatewayRequest request) {
        List<Message> messages = request.getMessages().stream()
            .map(this::toMessage)
            .toList();

        ChatModel chatModel = providerRouter.route(request.getModel());
        String providerType = providerRouter.getProviderType(request.getModel());
        ChatOptions options = buildChatOptions(providerType, request);

        log.info("Routing model '{}' to provider type '{}'", request.getModel(), providerType);

        Prompt prompt = new Prompt(messages, options);
        ChatResponse response = chatModel.call(prompt);

        return mapToGatewayResponse(request.getModel(), response);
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
        return switch(message.getRole().toLowerCase()) {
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
