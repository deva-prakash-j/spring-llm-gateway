package com.llmgateway.security;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.llmgateway.config.GatewayProperties;
import com.llmgateway.model.entity.ApiKey;
import com.llmgateway.repository.ApiKeyRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String API_KEY_ID_ATTRIBUTE = "gateway.apiKeyId";

    private static final String BEARER_PREFIX = "Bearer ";

    private final GatewayProperties gatewayProperties;
    private final ApiKeyRepository apiKeyRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // Admin and H2 console paths are unauthenticated in dev
        return path.startsWith("/admin/") || path.startsWith("/h2-console");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        if (!gatewayProperties.getAuth().isEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        String authHeader = request.getHeader(gatewayProperties.getAuth().getHeader());
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            rejectUnauthorized(response);
            return;
        }

        String rawKey = authHeader.substring(BEARER_PREFIX.length()).strip();
        if (rawKey.isBlank()) {
            rejectUnauthorized(response);
            return;
        }

        List<ApiKey> activeKeys = apiKeyRepository.findAllByActiveTrue();
        ApiKey matched = activeKeys.stream()
                .filter(k -> passwordEncoder.matches(rawKey, k.getKeyHash()))
                .findFirst()
                .orElse(null);

        if (matched == null) {
            rejectUnauthorized(response);
            return;
        }

        request.setAttribute(API_KEY_ID_ATTRIBUTE, matched.getId());
        filterChain.doFilter(request, response);
    }

    private void rejectUnauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType("application/json");
        objectMapper.writeValue(response.getWriter(),
                java.util.Map.of("error", java.util.Map.of(
                        "code", "UNAUTHORIZED",
                        "message", "Invalid or missing API key")));
    }
}
