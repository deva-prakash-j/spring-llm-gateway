# Spring LLM Gateway

An OpenAI-compatible LLM gateway built with Spring Boot and Spring AI. Routes chat completion requests to local or remote LLM providers through a unified API.

## Features

- **OpenAI-compatible API** — `POST /v1/chat/completions` with standard request/response format
- **Spring AI integration** — uses `ChatModel` abstraction for provider-agnostic LLM calls
- **Ollama support** — run models locally at zero cost
- **Request validation** — Jakarta Bean Validation on all inputs
- **Structured error handling** — consistent error responses with appropriate HTTP status codes
- **Drop-in compatible** — any OpenAI SDK or Spring AI OpenAI client can connect with config only

## Prerequisites

| Tool | Version | Purpose |
|------|---------|---------|
| Java JDK | 21+ | Runtime |
| Maven | 3.9+ | Build tool |
| Ollama | latest | Local LLM runtime |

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
./mvnw spring-boot:run
```

The gateway starts on `http://localhost:8080`.

### 3. Test

```bash
curl -s http://localhost:8080/v1/chat/completions \
  -H "Content-Type: application/json" \
  -d '{
    "model": "llama3",
    "messages": [
      {"role": "user", "content": "Say hello in one word"}
    ]
  }' | jq .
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
├── controller/
│   └── ChatController.java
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

- [ ] Multi-provider support (OpenAI, Anthropic, Gemini)
- [ ] Provider registry and routing
- [ ] API key authentication
- [ ] Rate limiting
- [ ] Retry and failover
- [ ] PII guardrails
- [ ] Observability and metrics
- [ ] Response caching
- [ ] Streaming support
