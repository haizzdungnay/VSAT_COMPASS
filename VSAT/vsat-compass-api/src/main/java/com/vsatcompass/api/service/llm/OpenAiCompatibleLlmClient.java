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
import java.time.Duration;
import java.util.List;

@Slf4j
@Component
public class OpenAiCompatibleLlmClient implements LlmClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);
    private static final int DEFAULT_MAX_TOKENS = 600;
    private static final int MAX_ERROR_LOG_LEN = 200;

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int maxTokens;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public OpenAiCompatibleLlmClient(String baseUrl, String apiKey, String model) {
        this(baseUrl, apiKey, model, DEFAULT_MAX_TOKENS);
    }

    @Autowired
    public OpenAiCompatibleLlmClient(
            @Value("${LLM_BASE_URL:}") String baseUrl,
            @Value("${LLM_API_KEY:}") String apiKey,
            @Value("${LLM_MODEL:gemini/gemini-2.5-flash-lite}") String model,
            @Value("${app.llm.max-tokens:600}") int maxTokens
    ) {
        this.baseUrl = trimSlash(baseUrl);
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = model;
        this.maxTokens = maxTokens > 0 ? maxTokens : DEFAULT_MAX_TOKENS;
        this.objectMapper = new ObjectMapper();
        this.restClient = (!this.baseUrl.isBlank() && !this.apiKey.isBlank())
                ? buildRestClient(this.baseUrl, this.apiKey)
                : null;
    }

    @Override
    public String complete(String prompt) {
        if (restClient == null || model == null || model.isBlank()) {
            throw AppException.serviceUnavailable("LLM chua duoc cau hinh");
        }

        ChatRequest request = new ChatRequest(model, maxTokens, List.of(
                new ChatMessage("system", "Ban la tro ly giai thich bai thi V-SAT ngan gon, de hieu, khong cham diem."),
                new ChatMessage("user", prompt)
        ));

        String responseBody;
        try {
            responseBody = restClient
                    .post()
                    .uri("/chat/completions")
                    .body(request)
                    .retrieve()
                    .body(String.class);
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

    private static RestClient buildRestClient(String baseUrl, String apiKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .build();
    }

    private String extractContent(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return "";
        }
        String trimmed = responseBody.trim();
        try {
            if (trimmed.startsWith("data:") || trimmed.contains("\ndata:")) {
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
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            return "";
        }
        JsonNode choice = choices.get(0);
        JsonNode deltaContent = choice.path("delta").path("content");
        if (deltaContent.isTextual()) {
            return deltaContent.asText();
        }
        JsonNode messageContent = choice.path("message").path("content");
        return messageContent.isTextual() ? messageContent.asText() : "";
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

    private record ChatMessage(String role, String content) {}
}
