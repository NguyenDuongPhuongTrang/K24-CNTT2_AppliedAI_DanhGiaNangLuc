package vn.rikkei.libra.ai;

/** Cổng gọi LLM. Tách thành interface để test thay bằng LLM giả (Mục 4.3.5c). */
public interface LlmClient {

    /**
     * Gửi một tin system và một tin user, trả về nội dung choices[0].message.content.
     * Trả chuỗi rỗng nếu phản hồi không có nội dung dùng được.
     * Ném BusinessException 503 AI_UNAVAILABLE nếu không gọi được, lỗi HTTP hoặc quá thời gian.
     */
    String chat(String systemPrompt, String userPrompt);
}