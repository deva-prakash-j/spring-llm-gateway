package com.llmgateway.model.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage {
    
    @NotBlank(message = "Role cannot be blank")
    private String role;

    @NotBlank(message = "Content cannot be blank")
    private String content;
}
