package com.vsatcompass.api.service.llm;

import com.sun.net.httpserver.HttpServer;
import com.vsatcompass.api.exception.AppException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("OpenAI-compatible LLM client")
class OpenAiCompatibleLlmClientTest {

    private HttpServer server;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("complete parses text/event-stream chunks from router and sends max_tokens")
    void complete_streamingResponse_success() {
        StringBuilder capturedRequestBody = new StringBuilder();
        server.createContext("/v1/chat/completions", exchange -> {
            capturedRequestBody.append(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = ("data: {\"choices\":[{\"delta\":{\"role\":\"assistant\"}}]}\n\n"
                    + "data: {\"choices\":[{\"delta\":{\"content\":\"pong\"}}]}\n\n"
                    + "data: [DONE]\n").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        OpenAiCompatibleLlmClient client = new OpenAiCompatibleLlmClient(baseUrl(), "test-key", "test-model");

        assertThat(client.complete("ping")).isEqualTo("pong");
        assertThat(capturedRequestBody.toString()).contains("\"max_tokens\":600");
    }

    @Test
    @DisplayName("complete maps provider non-2xx responses to 503")
    void complete_providerError_serviceUnavailable() {
        server.createContext("/v1/chat/completions", exchange -> {
            byte[] body = "{\"error\":{\"message\":\"model not found\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(404, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        OpenAiCompatibleLlmClient client = new OpenAiCompatibleLlmClient(baseUrl(), "test-key", "bad-model");

        assertThatThrownBy(() -> client.complete("ping"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(appException.getMessage()).isEqualTo("AI provider loi: 404");
                });
    }

    @Test
    @DisplayName("complete supports Anthropic Messages API with x-api-key, system prompt, and multi-block content")
    void complete_anthropicMessagesJson_success() {
        StringBuilder capturedHeaders = new StringBuilder();
        StringBuilder capturedRequestBody = new StringBuilder();
        server.createContext("/v1/messages", exchange -> {
            capturedHeaders.append("x-api-key=").append(exchange.getRequestHeaders().getFirst("x-api-key"))
                    .append(";anthropic-version=").append(exchange.getRequestHeaders().getFirst("anthropic-version"));
            capturedRequestBody.append(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = ("{\"id\":\"msg_1\",\"type\":\"message\",\"role\":\"assistant\",\"content\":["
                    + "{\"type\":\"thinking\",\"thinking\":\"internal reasoning\"},"
                    + "{\"type\":\"text\",\"text\":\"Đáp án đúng là A. \"},"
                    + "{\"type\":\"text\",\"text\":\"Vì $2+2=4$.\"}"
                    + "]}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        OpenAiCompatibleLlmClient client = new OpenAiCompatibleLlmClient(
                anthropicMessagesUrl(), "sk-ant-test", "deepseek-v4.1-flash-1214", 1024, "anthropic");

        assertThat(client.complete("Giai thich 2+2")).isEqualTo("Đáp án đúng là A. Vì $2+2=4$.");
        assertThat(capturedHeaders.toString()).contains("x-api-key=sk-ant-test").contains("anthropic-version=2023-06-01");
        assertThat(capturedRequestBody.toString())
                .contains("\"model\":\"deepseek-v4.1-flash-1214\"")
                .contains("\"max_tokens\":1024")
                .contains("\"system\":");
    }

    @Test
    @DisplayName("complete parses Anthropic SSE content_block_delta chunks")
    void complete_anthropicSseStreaming_success() {
        server.createContext("/v1/messages", exchange -> {
            byte[] body = ("event: content_block_delta\n"
                    + "data: {\"type\":\"content_block_delta\",\"delta\":{\"type\":\"text_delta\",\"text\":\"Xin \"}}\n\n"
                    + "event: content_block_delta\n"
                    + "data: {\"type\":\"content_block_delta\",\"delta\":{\"type\":\"text_delta\",\"text\":\"chào\"}}\n\n"
                    + "event: message_stop\n"
                    + "data: {\"type\":\"message_stop\"}\n").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        OpenAiCompatibleLlmClient client = new OpenAiCompatibleLlmClient(
                anthropicMessagesUrl(), "sk-ant-test", "deepseek-v4.1-flash-1214");

        assertThat(client.complete("ping")).isEqualTo("Xin chào");
    }

    @Test
    @DisplayName("complete maps Anthropic 403 error to 503")
    void complete_anthropicError_serviceUnavailable() {
        server.createContext("/v1/messages", exchange -> {
            byte[] body = "{\"error\":{\"message\":\"forbidden\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(403, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });

        OpenAiCompatibleLlmClient client = new OpenAiCompatibleLlmClient(
                anthropicMessagesUrl(), "sk-ant-test", "bad-model");

        assertThatThrownBy(() -> client.complete("ping"))
                .isInstanceOf(AppException.class)
                .satisfies(ex -> {
                    AppException appException = (AppException) ex;
                    assertThat(appException.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(appException.getMessage()).isEqualTo("AI provider loi: 403");
                });
    }

    private String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort() + "/v1";
    }

    private String anthropicMessagesUrl() {
        return "http://localhost:" + server.getAddress().getPort() + "/v1/messages";
    }
}
