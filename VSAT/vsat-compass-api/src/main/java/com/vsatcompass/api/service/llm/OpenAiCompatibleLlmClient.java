package com.vsatcompass.api.service.llm;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vsatcompass.api.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

@Slf4j
@Component
public class OpenAiCompatibleLlmClient implements LlmClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(45);
    private static final int DEFAULT_MAX_TOKENS = 600;
    private static final int MAX_ERROR_LOG_LEN = 200;
    private static final String ANTHROPIC_VERSION = "2023-06-01";
    private static final String SYSTEM_PROMPT = "Bạn là trợ lý giải thích bài thi V-SAT ngắn gọn, dễ hiểu, chính xác bằng tiếng Việt. "
            + "Giải thích rõ vì sao đáp án đúng là chính xác, phân tích bẫy thường gặp nếu học sinh chọn sai, "
            + "dùng công thức LaTeX ($...$) cho toán/khoa học khi cần, không tự chấm điểm lại.";

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int maxTokens;
    private final boolean anthropicMode;
    private final boolean postDirectToBaseUrl;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiCompatibleLlmClient(String baseUrl, String apiKey, String model) {
        this(baseUrl, apiKey, model, DEFAULT_MAX_TOKENS);
    }

    public OpenAiCompatibleLlmClient(String baseUrl, String apiKey, String model, int maxTokens) {
        this(baseUrl, apiKey, model, maxTokens, "auto");
    }

    @Autowired
    public OpenAiCompatibleLlmClient(
            @Value("${LLM_BASE_URL:}") String baseUrl,
            @Value("${LLM_API_KEY:}") String apiKey,
            @Value("${LLM_MODEL:gemini/gemini-2.5-flash-lite}") String model,
            @Value("${app.llm.max-tokens:${LLM_MAX_TOKENS:600}}") int maxTokens,
            @Value("${LLM_API_FORMAT:auto}") String apiFormat
    ) {
        this.baseUrl = trimSlash(baseUrl);
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = model != null ? model.trim() : "";
        this.maxTokens = maxTokens > 0 ? maxTokens : DEFAULT_MAX_TOKENS;
        this.anthropicMode = isAnthropicMessagesApi(this.baseUrl, apiFormat);
        this.postDirectToBaseUrl = this.anthropicMode
                ? this.baseUrl.toLowerCase(Locale.ROOT).endsWith("/messages")
                : this.baseUrl.toLowerCase(Locale.ROOT).endsWith("/chat/completions");
        this.objectMapper = new ObjectMapper();
        this.restClient = (!this.baseUrl.isBlank() && !this.apiKey.isBlank())
                ? buildRestClient(this.baseUrl, this.apiKey, this.anthropicMode)
                : null;
    }

    @Override
    public String complete(String prompt) {
        if (restClient == null || model == null || model.isBlank()) {
            throw AppException.serviceUnavailable("LLM chua duoc cau hinh");
        }

        Object requestBody = anthropicMode
                ? new AnthropicMessagesRequest(model, maxTokens, SYSTEM_PROMPT, List.of(
                        new ChatMessage("user", prompt)
                ))
                : new ChatRequest(model, maxTokens, List.of(
                        new ChatMessage("system", SYSTEM_PROMPT),
                        new ChatMessage("user", prompt)
                ));
        String endpointUri = postDirectToBaseUrl
                ? ""
                : (anthropicMode ? "/messages" : "/chat/completions");

        String responseBody;
        try {
            byte[] responseBytes = restClient
                    .post()
                    .uri(endpointUri)
                    .body(requestBody)
                    .retrieve()
                    .body(byte[].class);
            responseBody = responseBytes != null ? new String(responseBytes, StandardCharsets.UTF_8) : "";
        } catch (RestClientResponseException ex) {
            String bodySnippet = ex.getResponseBodyAsString();
            if (bodySnippet.length() > MAX_ERROR_LOG_LEN) {
                bodySnippet = bodySnippet.substring(0, MAX_ERROR_LOG_LEN) + "...";
            }
            log.warn("AI provider HTTP error status={} body={}", ex.getStatusCode().value(), bodySnippet);
            throw AppException.serviceUnavailable("AI provider loi: " + ex.getStatusCode().value());
        } catch (ResourceAccessException ex) {
            log.warn("AI provider connection failed: {}", ex.getMessage());
            throw AppException.serviceUnavailable("Khong ket noi duoc AI provider");
        } catch (RestClientException ex) {
            log.error("AI provider request failed", ex);
            throw AppException.serviceUnavailable("AI provider loi khi xu ly yeu cau");
        }

        String content = extractContent(responseBody);
        if (content.isBlank()) {
            throw AppException.serviceUnavailable("LLM khong tra ve giai thich hop le");
        }
        return content.trim();
    }

    private static boolean isAnthropicMessagesApi(String baseUrl, String apiFormat) {
        String normalizedFormat = apiFormat != null ? apiFormat.trim().toLowerCase(Locale.ROOT) : "auto";
        if ("anthropic".equals(normalizedFormat)) {
            return true;
        }
        if ("openai".equals(normalizedFormat)) {
            return false;
        }
        String normalizedUrl = baseUrl != null ? baseUrl.toLowerCase(Locale.ROOT) : "";
        return normalizedUrl.endsWith("/messages") || normalizedUrl.contains("/v1/messages");
    }

    private static RestClient buildRestClient(String baseUrl, String apiKey, boolean anthropicMode) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, "application/json");
        if (anthropicMode) {
            builder.defaultHeader("x-api-key", apiKey)
                    .defaultHeader("anthropic-version", ANTHROPIC_VERSION);
        } else {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey);
        }
        return builder.build();
    }

    private String extractContent(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return "";
        }
        String trimmed = responseBody.trim();
        try {
            if (trimmed.startsWith("data:") || trimmed.contains("\ndata:") || trimmed.startsWith("event:")) {
                return extractStreamingContent(trimmed);
            }
            return extractJsonContent(objectMapper.readTree(trimmed));
        } catch (IOException ex) {
            log.warn("AI provider returned invalid response body: {}", ex.getMessage());
            throw AppException.serviceUnavailable("AI provider tra ve phan hoi khong hop le");
        }
    }

    private String extractStreamingContent(String responseBody) throws IOException {
        StringBuilder content = new StringBuilder();
        for (String line : responseBody.split("\\R")) {
            String trimmedLine = line.trim();
            if (!trimmedLine.startsWith("data:")) {
                continue;
            }
            String payload = trimmedLine.substring("data:".length()).trim();
            if (payload.isBlank() || "[DONE]".equals(payload)) {
                continue;
            }
            content.append(extractJsonContent(objectMapper.readTree(payload)));
        }
        return content.toString();
    }

    private static String extractJsonContent(JsonNode root) {
        // 1. OpenAI chat completions (non-streaming & SSE delta)
        JsonNode choices = root.path("choices");
        if (choices.isArray() && !choices.isEmpty()) {
            JsonNode choice = choices.get(0);
            JsonNode deltaContent = choice.path("delta").path("content");
            if (deltaContent.isTextual()) {
                return deltaContent.asText();
            }
            JsonNode messageContent = choice.path("message").path("content");
            if (messageContent.isTextual()) {
                return messageContent.asText();
            }
        }

        // 2. Anthropic Messages API non-streaming: content[] blocks (keep "text", ignore "thinking")
        JsonNode anthropicContent = root.path("content");
        if (anthropicContent.isArray() && !anthropicContent.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (JsonNode block : anthropicContent) {
                String blockType = block.path("type").asText("");
                if ("text".equals(blockType) && block.path("text").isTextual()) {
                    sb.append(block.path("text").asText());
                }
            }
            return sb.toString();
        }

        // 3. Anthropic Messages API SSE streaming: content_block_delta -> delta.text
        if ("content_block_delta".equals(root.path("type").asText(""))) {
            JsonNode delta = root.path("delta");
            if ("text_delta".equals(delta.path("type").asText("")) && delta.path("text").isTextual()) {
                return delta.path("text").asText();
            }
        }
        return "";
    }

    private static String trimSlash(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private record ChatRequest(
            String model,
            @JsonProperty("max_tokens") int maxTokens,
            List<ChatMessage> messages
    ) {}

    private record AnthropicMessagesRequest(
            String model,
            @JsonProperty("max_tokens") int maxTokens,
            String system,
            List<ChatMessage> messages
    ) {}

    private record ChatMessage(String role, String content) {}
}
