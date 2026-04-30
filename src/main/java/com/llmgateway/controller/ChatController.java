package com.llmgateway.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.llmgateway.model.dto.GatewayRequest;
import com.llmgateway.model.dto.GatewayResponse;
import com.llmgateway.service.ChatService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/v1")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @PostMapping("/chat/completions")
    public ResponseEntity<GatewayResponse> chatCompletions(@Valid @RequestBody GatewayRequest request) {
        GatewayResponse response = chatService.complete(request);
        return ResponseEntity.ok(response);
    }
}
