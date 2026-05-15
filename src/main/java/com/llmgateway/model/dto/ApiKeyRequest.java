package com.llmgateway.model.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ApiKeyRequest {

    @NotBlank(message = "name is required")
    private String name;
}
