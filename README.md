# Spring LLM Gateway

An OpenAI-compatible LLM gateway built with Spring Boot and Spring AI. Routes chat completion requests to local or remote LLM providers through a unified API.

## Features

- **OpenAI-compatible API** — `POST /v1/chat/completions` with standard request/response format
- **Multi-provider routing** — Ollama, OpenAI, and Google Gemini behind a single endpoint
- **Model-based routing** — the `model` field in the request determines which provider handles it
- **API key authentication** — `Authorization: Bearer lgw_...` headers, bcrypt-hashed keys, 401 on invalid/missing credentials
- **Rate limiting** — Redis sliding-window per API key: 60 req/min for all providers, 100k tokens/min for cloud providers
- **Retry with exponential backoff** — configurable attempts and base delay on provider errors
- **Cloud provider failover** — automatic OpenAI ↔ Gemini failover after retry exhaustion, `X-Fallback-Provider` header on response
- **PII guardrails** — regex-based input/output scanning for emails, phone numbers, SSNs, and credit card numbers. REJECT (block with 400) or REDACT (mask and proceed). Per-provider `secured` toggle skips local models.
- **YAML-driven configuration** — add providers, toggle guardrails, switch strategies without code changes
- **Spring AI integration** — uses `ChatModel` abstraction for provider-agnostic LLM calls
- **Request validation** — Jakarta Bean Validation on all inputs
- **Structured error handling** — consistent error responses with appropriate HTTP status codes
- **Drop-in compatible** — any OpenAI SDK or Spring AI OpenAI client can connect with config only

## Prerequisites

| Tool | Version | Purpose |
|------|---------|---------|
| Java JDK | 21+ | Runtime |
| Maven | 3.9+ | Build tool || Docker | latest | Runs Redis for rate limiting || Ollama | latest | Local LLM runtime |
| OpenAI API key | optional | For GPT models |
| Gemini API key | optional | For Gemini models |

## Quick Start

### 1. Install and start Ollama

```bash
# Install: https://ollama.com/download
ollama serve
ollama pull llama3
```

### 2. Start Redis

```bash
docker compose up -d
```

### 3. Build and run

```bash
cd spring-llm-gateway

# Ollama only (no API keys needed)
./mvnw spring-boot:run

# With all providers
OPENAI_API_KEY=sk-your-key GEMINI_API_KEY=your-key ./mvnw spring-boot:run
```

The gateway starts on `http://localhost:8080`.

### 4. Create an API key

```bash
curl -s -X POST http://localhost:8080/admin/api-keys \
  -H 'Content-Type: application/json' \
  -d '{"name":"my-key"}' | jq
```

Save the returned `key` value — it is only shown once.

### 5. Test

```bash
KEY=lgw_your_key_here

# Ollama
curl -s http://localhost:8080/v1/chat/completions \
  -H "Authorization: Bearer $KEY" \
  -H "Content-Type: application/json" \
  -d '{"model":"llama3","messages":[{"role":"user","content":"Say hello"}]}' | jq

# OpenAI
curl -s http://localhost:8080/v1/chat/completions \
  -H "Authorization: Bearer $KEY" \
  -H "Content-Type: application/json" \
  -d '{"model":"gpt-4o-mini","messages":[{"role":"user","content":"Say hello"}]}' | jq

# Gemini
curl -s http://localhost:8080/v1/chat/completions \
  -H "Authorization: Bearer $KEY" \
  -H "Content-Type: application/json" \
  -d '{"model":"gemini-2.0-flash","messages":[{"role":"user","content":"Say hello"}]}' | jq
```

## Supported Providers

| Provider | Type | Models | Requires API Key |
|----------|------|--------|------------------|
| Ollama | `ollama` | llama3, mistral, etc. | No |
| OpenAI | `openai` | gpt-4o, gpt-4o-mini, gpt-3.5-turbo | Yes |
| Google Gemini | `gemini` | gemini-2.0-flash, gemini-1.5-pro | Yes |
| Any OpenAI-compatible | `openai` | Varies | Yes |

Gemini uses Google's OpenAI-compatible endpoint, so no Vertex AI SDK is needed.

To add a new OpenAI-compatible provider (Together AI, Groq, Mistral AI, etc.), just add a YAML entry:

```yaml
gateway:
  providers:
    together:
      type: openai
      base-url: https://api.together.xyz/v1
      api-key: ${TOGETHER_API_KEY:not-configured}
      models:
        - meta-llama/Llama-3-70b-chat-hf
```

## Configuration

```yaml
spring:
  ai:
    model:
      chat: none          # Disable Spring AI chat auto-configuration
    openai:
      api-key: none       # Placeholder to satisfy OpenAI starter validation

gateway:
  default-provider: ollama
  providers:
    ollama:
      type: ollama
      base-url: http://localhost:11434
      models: [llama3, mistral]
    openai:
      type: openai
      base-url: https://api.openai.com
      api-key: ${OPENAI_API_KEY:not-configured}
      models: [gpt-4o, gpt-4o-mini, gpt-3.5-turbo]
    gemini:
      type: gemini
      base-url: https://generativelanguage.googleapis.com/v1beta/openai/
      api-key: ${GEMINI_API_KEY:not-configured}
      models: [gemini-2.0-flash, gemini-1.5-pro]
```

## API

### Admin: API Key Management

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/admin/api-keys` | Create a new API key (returns raw key once) |
| `GET` | `/admin/api-keys` | List all active keys (raw key never returned) |
| `DELETE` | `/admin/api-keys/{id}` | Revoke a key |

```bash
# Create
curl -s -X POST http://localhost:8080/admin/api-keys \
  -H 'Content-Type: application/json' \
  -d '{"name":"my-app"}' | jq

# List
curl -s http://localhost:8080/admin/api-keys | jq

# Revoke
curl -s -X DELETE http://localhost:8080/admin/api-keys/1
```

### POST /v1/chat/completions

**Request:**

```json
{
  "model": "llama3",
  "messages": [
    {"role": "system", "content": "You are a helpful assistant."},
    {"role": "user", "content": "What is Spring AI?"}
  ],
  "temperature": 0.7,
  "max_tokens": 1024,
  "top_p": 1.0
}
```

**Response:**

```json
{
  "id": "chatcmpl-ee0b0603f6c346799756417f",
  "object": "chat.completion",
  "created": 1777552454,
  "model": "llama3",
  "choices": [
    {
      "index": 0,
      "message": {
        "role": "assistant",
        "content": "Spring AI is a framework that..."
      },
      "finish_reason": "stop"
    }
  ],
  "usage": {
    "prompt_tokens": 28,
    "completion_tokens": 156,
    "total_tokens": 184
  }
}
```

**Response headers (all authenticated requests):**

```
X-RateLimit-Limit: 60
X-RateLimit-Remaining: 58
X-RateLimit-Reset: 1778846084
```

Cloud providers (OpenAI, Gemini) additionally return:

```
X-TokenLimit-Limit: 100000
X-TokenLimit-Remaining: 99832
X-TokenLimit-Reset: 1778846084
```

When failover to an alternate cloud provider occurred:

```
X-Fallback-Provider: gemini
```

Guardrail headers (secured providers only):

```
X-Guardrail-Applied: true          # Request was scanned
X-Guardrail-Redacted: true          # PII was found and masked (input or output)
```

**Error responses:**

| Code | HTTP | Cause |
|------|------|-------|
| `UNAUTHORIZED` | 401 | Missing, invalid, or revoked API key |
| `RATE_LIMITED` | 429 | Request count exceeded |
| `TOKEN_RATE_LIMITED` | 429 | Token budget exhausted (cloud only) |
| `PII_DETECTED` | 400 | PII found in input and action is REJECT |
| `PROVIDER_ERROR` | 502 | All retries and failover exhausted |
| `MODEL_NOT_FOUND` | 404 | Model not configured |
| `VALIDATION_ERROR` | 400 | Missing or invalid request fields |

## Using as an OpenAI-Compatible Backend

Any application that speaks the OpenAI protocol can point at this gateway. For example, a Spring Boot app with Spring AI:

```yaml
spring:
  ai:
    openai:
      base-url: http://localhost:8080
      api-key: not-needed
      chat:
        options:
          model: llama3
```

## Project Structure

```
com.llmgateway
├── SpringLlmGatewayApplication.java
├── config/
│   ├── GatewayProperties.java
│   ├── RedisConfig.java
│   └── SecurityConfig.java
├── controller/
│   ├── ChatController.java
│   └── AdminController.java
├── security/
│   └── ApiKeyAuthFilter.java
├── provider/
│   ├── ProviderRegistry.java
│   └── ProviderRouter.java
├── guardrail/
│   ├── GuardrailAction.java
│   ├── GuardrailResult.java
│   ├── GuardrailService.java
│   └── PiiPattern.java
├── ratelimit/
│   ├── RateLimiterService.java
│   └── RateLimitResult.java
├── model/
│   ├── entity/
│   │   └── ApiKey.java
│   └── dto/
│       ├── GatewayRequest.java
│       ├── GatewayResponse.java
│       ├── ChatMessage.java
│       ├── ChatChoice.java
│       ├── TokenUsage.java
│       ├── ApiKeyRequest.java
│       └── ApiKeyResponse.java
├── repository/
│   └── ApiKeyRepository.java
├── service/
│   ├── ChatService.java
│   └── CompletionResult.java
└── exception/
    ├── GatewayException.java
    └── GlobalExceptionHandler.java
```

## Tech Stack

- Java 21
- Spring Boot 3.5.x
- Spring AI 1.1.x
- Spring Security (API key auth, BCrypt)
- Spring Data JPA + H2 (API key storage)
- Spring Data Redis (rate limiting)
- Redis 8 via Docker Compose
- Ollama (local LLM provider)
- Lombok

## Roadmap

- [x] Multi-provider support (OpenAI, Gemini, Ollama)
- [x] Provider registry and model-based routing
- [x] API key authentication (bcrypt-hashed, Bearer token)
- [x] Rate limiting (Redis sliding window — requests + tokens)
- [x] Retry with exponential backoff
- [x] Cloud provider failover (OpenAI ↔ Gemini)
- [x] PII guardrails (input/output scan, REJECT or REDACT, per-provider toggle)
- [ ] Observability and metrics
- [ ] Response caching
- [ ] Streaming support
