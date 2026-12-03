package vn.rikkei.libra.ai;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import vn.rikkei.libra.book.Book;
import vn.rikkei.libra.book.BookRepository;
import vn.rikkei.libra.common.BusinessException;

@Service
public class RecommendationService {

    public static final int DEFAULT_LIMIT = 3;

    private final BookRepository bookRepository;
    private final LlmClient llmClient;
    private final LlmOutputParser parser;
    private final String model;

    public RecommendationService(BookRepository bookRepository, LlmClient llmClient,
                                 LlmOutputParser parser, @Value("${llm.model}") String model) {
        this.bookRepository = bookRepository;
        this.llmClient = llmClient;
        this.parser = parser;
        this.model = model;
    }

    public RecommendationResponse recommend(String query, Integer limit) {
        String q = query.trim();
        int n = limit == null ? DEFAULT_LIMIT : limit;

        List<Book> available = bookRepository.findByAvailableCopiesGreaterThanOrderByIdAsc(0);
        if (available.isEmpty()) {
            // Không còn sách nào để gợi ý: không cần tốn một lần gọi LLM.
            return new RecommendationResponse(q, List.of(), model);
        }

        String system = PromptBuilder.system(available, n);
        String user = PromptBuilder.user(q);

        // Lần 1; hỏng nội dung thì gọi lại đúng một lần; lần 2 vẫn hỏng thì 502.
        List<LlmOutputParser.Candidate> candidates = parser.parse(llmClient.chat(system, user))
                .or(() -> parser.parse(llmClient.chat(system, user)))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_GATEWAY, "AI_BAD_OUTPUT",
                        "Dịch vụ AI trả về nội dung không dùng được"));

        return new RecommendationResponse(q, validate(candidates, available, n), model);
    }

    /** Mục 4.3.3: chỉ tin CSDL, không tin mô hình. */
    private List<RecommendationResponse.Item> validate(List<LlmOutputParser.Candidate> candidates,
                                                       List<Book> available, int limit) {
        Map<Long, Book> byId = available.stream()
                .collect(Collectors.toMap(Book::getId, Function.identity()));
        Set<Long> seen = new HashSet<>();
        List<RecommendationResponse.Item> items = new ArrayList<>();
        for (LlmOutputParser.Candidate c : candidates) {
            Book book = byId.get(c.bookId());          // id bịa hoặc hết bản: không có trong map
            if (book == null || !seen.add(c.bookId())) {  // id trùng: add trả false
                continue;
            }
            items.add(new RecommendationResponse.Item(book.getId(), book.getTitle(), book.getAuthor(), c.reason()));
            if (items.size() == limit) {
                break;
            }
        }
        return items;
    }
}