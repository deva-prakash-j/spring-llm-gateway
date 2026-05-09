# Spring LLM Gateway

An OpenAI-compatible LLM gateway built with Spring Boot and Spring AI. Routes chat completion requests to local or remote LLM providers through a unified API.

## Features

- **OpenAI-compatible API** — `POST /v1/chat/completions` with standard request/response format
- **Multi-provider routing** — Ollama, OpenAI, and Google Gemini behind a single endpoint
- **Model-based routing** — the `model` field in the request determines which provider handles it
- **YAML-driven configuration** — add providers without code changes
- **Spring AI integration** — uses `ChatModel` abstraction for provider-agnostic LLM calls
- **Request validation** — Jakarta Bean Validation on all inputs
- **Structured error handling** — consistent error responses with appropriate HTTP status codes
- **Drop-in compatible** — any OpenAI SDK or Spring AI OpenAI client can connect with config only

## Prerequisites

| Tool | Version | Purpose |
|------|---------|---------|
| Java JDK | 21+ | Runtime |
| Maven | 3.9+ | Build tool |
| Ollama | latest | Local LLM runtime |
| OpenAI API key | optional | For GPT models |
| Gemini API key | optional | For Gemini models |

## Quick Start

### 1. Install and start Ollama

```bash
# Install: https://ollama.com/download
ollama serve
ollama pull llama3
```

### 2. Build and run

```bash
cd spring-llm-gateway

# Ollama only (no API keys needed)
./mvnw spring-boot:run

# With all providers
OPENAI_API_KEY=sk-your-key GEMINI_API_KEY=your-key ./mvnw spring-boot:run
```

The gateway starts on `http://localhost:8080`.

### 3. Test

```bash
# Ollama
curl -s http://localhost:8080/v1/chat/completions \
  -H "Content-Type: application/json" \
  -d '{"model":"llama3","messages":[{"role":"user","content":"Say hello"}]}' | jq

# OpenAI
curl -s http://localhost:8080/v1/chat/completions \
  -H "Content-Type: application/json" \
  -d '{"model":"gpt-4o-mini","messages":[{"role":"user","content":"Say hello"}]}' | jq

# Gemini
curl -s http://localhost:8080/v1/chat/completions \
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

**Error Response (400/500):**

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "model: Model cannot be blank"
  }
}
```

**Error Response (404 — unknown model):**

```json
{
  "error": {
    "code": "MODEL_NOT_FOUND",
    "message": "No provider configured for model: unknown-model"
  }
}
```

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
│   └── GatewayProperties.java
├── controller/
│   └── ChatController.java
├── provider/
│   ├── ProviderRegistry.java
│   └── ProviderRouter.java
├── model/
│   └── dto/
│       ├── GatewayRequest.java
│       ├── GatewayResponse.java
│       ├── ChatMessage.java
│       ├── ChatChoice.java
│       └── TokenUsage.java
├── service/
│   └── ChatService.java
└── exception/
    ├── GatewayException.java
    └── GlobalExceptionHandler.java
```

## Tech Stack

- Java 21
- Spring Boot 3.5.x
- Spring AI 1.1.x
- Ollama (local LLM provider)
- Lombok

## Roadmap

- [x] Multi-provider support (OpenAI, Gemini, Ollama)
- [x] Provider registry and model-based routing
- [ ] API key authentication
- [ ] Rate limiting
- [ ] Retry and failover
- [ ] PII guardrails
- [ ] Observability and metrics
- [ ] Response caching
- [ ] Streaming support
