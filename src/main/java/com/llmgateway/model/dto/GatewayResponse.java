package com.llmgateway.model.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewayResponse {
    
    private String id;
    private String object;
    private Long created;
    private String model;
    private List<ChatChoice> choices;
    private TokenUsage usage;

    @JsonProperty("system_fingerprint")
    private String systemFingerprint;
}
