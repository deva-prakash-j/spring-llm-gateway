package com.llmgateway.controller;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.llmgateway.model.dto.ApiKeyRequest;
import com.llmgateway.model.dto.ApiKeyResponse;
import com.llmgateway.model.entity.ApiKey;
import com.llmgateway.repository.ApiKeyRepository;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/admin/api-keys")
@RequiredArgsConstructor
public class AdminController {

    private static final String KEY_PREFIX = "lgw_";
    private static final int RAW_BYTES = 24; // 24 bytes → 32 base64url chars

    private final ApiKeyRepository apiKeyRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom;

    @PostMapping
    public ResponseEntity<ApiKeyResponse> createApiKey(@Valid @RequestBody ApiKeyRequest request) {
        byte[] bytes = new byte[RAW_BYTES];
        secureRandom.nextBytes(bytes);
        String rawKey = KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = passwordEncoder.encode(rawKey);

        ApiKey entity = ApiKey.builder()
                .name(request.getName())
                .keyHash(hash)
                .createdAt(Instant.now())
                .active(true)
                .build();

        ApiKey saved = apiKeyRepository.save(entity);

        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiKeyResponse.builder()
                        .id(saved.getId())
                        .name(saved.getName())
                        .key(rawKey)
                        .createdAt(saved.getCreatedAt())
                        .active(saved.isActive())
                        .build());
    }

    @GetMapping
    public ResponseEntity<List<ApiKeyResponse>> listApiKeys() {
        List<ApiKeyResponse> keys = apiKeyRepository.findAll().stream()
                .map(k -> ApiKeyResponse.builder()
                        .id(k.getId())
                        .name(k.getName())
                        .createdAt(k.getCreatedAt())
                        .expiresAt(k.getExpiresAt())
                        .active(k.isActive())
                        .build())
                .toList();
        return ResponseEntity.ok(keys);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revokeApiKey(@PathVariable Long id) {
        return apiKeyRepository.findById(id)
                .map(k -> {
                    k.setActive(false);
                    apiKeyRepository.save(k);
                    ResponseEntity<Void> ok = ResponseEntity.noContent().build();
                    return ok;
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
