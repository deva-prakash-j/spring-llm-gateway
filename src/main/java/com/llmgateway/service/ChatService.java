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
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.stereotype.Service;

import com.llmgateway.model.dto.ChatChoice;
import com.llmgateway.model.dto.ChatMessage;
import com.llmgateway.model.dto.GatewayRequest;
import com.llmgateway.model.dto.GatewayResponse;
import com.llmgateway.model.dto.TokenUsage;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChatService {
    
    private final ChatModel chatModel;

    public GatewayResponse complete(GatewayRequest request) {
        List<Message> messages = request.getMessages().stream()
            .map(this::toMessage)
            .toList();
        
        OllamaChatOptions.Builder optionsBuilder = OllamaChatOptions.builder()
            .model(request.getModel());

        if(request.getTemperature() != null) {
            optionsBuilder.temperature(request.getTemperature());
        }

        if (request.getMaxTokens() != null) {
            optionsBuilder.numPredict(request.getMaxTokens());
        }

        if (request.getTopP() != null) {
            optionsBuilder.topP(request.getTopP());
        }

        Prompt prompt = new Prompt(messages, optionsBuilder.build());
        ChatResponse response = chatModel.call(prompt);

        return mapToGatewayResponse(request.getModel(), response);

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
