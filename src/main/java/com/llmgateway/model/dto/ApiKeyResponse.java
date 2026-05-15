package com.llmgateway.model.dto;

import java.time.Instant;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ApiKeyResponse {

    private Long id;
    private String name;

    /** Raw key — only present on creation, null in list/revoke responses. */
    private String key;

    private Instant createdAt;
    private Instant expiresAt;
    private boolean active;
}
