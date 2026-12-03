package vn.rikkei.libra.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import vn.rikkei.libra.common.BusinessException;

@Component
public class HttpLlmClient implements LlmClient {

    private final RestClient restClient;
    private final ObjectMapper mapper;
    private final String apiKey;
    private final String model;
    private static final Logger log = LoggerFactory.getLogger(HttpLlmClient.class);

    public HttpLlmClient(ObjectMapper mapper,
                         @Value("${llm.base-url}") String baseUrl,
                         @Value("${llm.api-key}") String apiKey,
                         @Value("${llm.model}") String model,
                         @Value("${llm.timeout-seconds}") int timeoutSeconds) {
        this.mapper = mapper;
        this.apiKey = apiKey;
        this.model = model;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public String chat(String systemPrompt, String userPrompt) {
        Map<String, Object> body = Map.of(
                "model", model,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)),
                "response_format", Map.of("type", "json_object"));
        String raw;
        try {
            raw = restClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RuntimeException e) {
            // Chỉ ghi tên lớp lỗi, không ghi message/stack: tránh lộ URL hay khóa API.
            log.warn("Gọi LLM thất bại: {}", e.getClass().getSimpleName());
            // Không đưa e.getMessage() ra ngoài: có thể chứa URL hoặc chi tiết nội bộ.
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "AI_UNAVAILABLE",
                    "Không gọi được dịch vụ AI, vui lòng thử lại sau");
        }
        return extractContent(raw);
    }

    private String extractContent(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        try {
            JsonNode node = mapper.readTree(raw);
            return node.path("choices").path(0).path("message").path("content").asText("");
        } catch (JsonProcessingException e) {
            return "";
        }
    }
}