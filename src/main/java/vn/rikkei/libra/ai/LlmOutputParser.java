package vn.rikkei.libra.ai;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class LlmOutputParser {

    /** Một gợi ý thô từ mô hình, chưa được kiểm tra với CSDL. */
    public record Candidate(long bookId, String reason) {
    }

    private final ObjectMapper mapper;

    public LlmOutputParser(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /**
     * Trả Optional.empty() nếu nội dung không đúng dạng {"recommendations":[...]}.
     * Trả danh sách (có thể rỗng) nếu đúng dạng. Phần tử hỏng riêng lẻ thì bị bỏ qua.
     */
    public Optional<List<Candidate>> parse(String content) {
        if (content == null || content.isBlank()) {
            return Optional.empty();
        }
        // Thử từng dấu '{' làm điểm bắt đầu: bỏ qua chữ thừa phía trước (kể cả ```json),
        // chữ thừa phía sau tự bị bỏ vì chỉ đọc đúng một giá trị JSON.
        int from = content.indexOf('{');
        while (from >= 0) {
            JsonNode root = readFirstJson(content.substring(from));
            if (root != null && root.path("recommendations").isArray()) {
                return Optional.of(toCandidates(root.path("recommendations")));
            }
            from = content.indexOf('{', from + 1);
        }
        return Optional.empty();
    }

    private JsonNode readFirstJson(String text) {
        try (JsonParser p = mapper.getFactory().createParser(text)) {
            return mapper.readTree(p);
        } catch (IOException e) {
            return null;
        }
    }

    private List<Candidate> toCandidates(JsonNode arr) {
        List<Candidate> result = new ArrayList<>();
        for (JsonNode item : arr) {
            if (!item.isObject()) {
                continue;
            }
            Long id = readId(item.get("bookId"));
            if (id == null) {
                continue;
            }
            JsonNode r = item.get("reason");
            String reason = (r != null && r.isTextual()) ? r.asText().trim() : "";
            result.add(new Candidate(id, reason));
        }
        return result;
    }

    private Long readId(JsonNode n) {
        if (n == null) {
            return null;
        }
        if (n.isIntegralNumber() && n.canConvertToLong()) {
            return n.asLong();
        }
        if (n.isTextual()) {
            try {
                return Long.parseLong(n.asText().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}