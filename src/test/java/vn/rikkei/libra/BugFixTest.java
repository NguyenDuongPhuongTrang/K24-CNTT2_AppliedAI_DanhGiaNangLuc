package vn.rikkei.libra;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test cho 3 lỗi B1 (tìm keyword), B2 (hạn trả), B3 (số bản còn khi trả sách).
 * Chạy trước khi sửa: các test B1, B2, B3 phải FAIL. Chạy sau khi sửa: tất cả PASS.
 *
 * Các test dùng chung một DB H2 trong bộ nhớ nên so sánh "trước / sau"
 * thay vì gán cứng số bản còn lại, và mỗi test tự tạo lượt mượn riêng.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BugFixTest {

    @Autowired
    private MockMvc mvc;

    // ---------------------------------------------------------------- helpers

    private int availableCopies(long bookId) throws Exception {
        String body = mvc.perform(get("/api/books/" + bookId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.availableCopies");
    }

    /** Mượn sách, trả về JSON phản hồi (đã kiểm tra 201). */
    private String borrow(long bookId, String email) throws Exception {
        return mvc.perform(post("/api/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\": " + bookId + ", \"readerEmail\": \"" + email + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private int loanId(String loanJson) {
        return JsonPath.read(loanJson, "$.id");
    }

    // ------------------------------------------------------------- B1: keyword

    @Test
    @DisplayName("B1: keyword=holmes tìm ra 'Sherlock Holmes Toàn Tập' (không phân biệt hoa thường)")
    void b1_keywordTheoTenSach_khongPhanBietHoaThuong() throws Exception {
        mvc.perform(get("/api/books").param("keyword", "holmes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Sherlock Holmes Toàn Tập"));

        mvc.perform(get("/api/books").param("keyword", "HOLMES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("B1: keyword=hawking tìm theo tên tác giả, ra đúng 2 cuốn (id 3 và 7)")
    void b1_keywordTheoTenTacGia() throws Exception {
        mvc.perform(get("/api/books").param("keyword", "hawking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].id", hasItems(3, 7)));

        mvc.perform(get("/api/books").param("keyword", "conan"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(2));
    }

    @Test
    @DisplayName("B1: keyword kết hợp genre vẫn lọc đúng (không phá điều kiện genre)")
    void b1_keywordKetHopGenre() throws Exception {
        mvc.perform(get("/api/books").param("keyword", "hawking").param("genre", "SCIENCE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // hawking không có sách DETECTIVE nào: nếu dấu ngoặc của "or" sai thì ca này sẽ ra sách
        mvc.perform(get("/api/books").param("keyword", "hawking").param("genre", "DETECTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("B1: không có keyword vẫn trả toàn bộ danh sách, sắp theo id")
    void b1_khongKeywordVanDung() throws Exception {
        mvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.content[0].id").value(1));

        mvc.perform(get("/api/books").param("genre", "NOVEL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    // ---------------------------------------------------------- B2: hạn trả

    @Test
    @DisplayName("B2: mượn sách hôm nay thì dueDate = borrowedAt + 14 ngày")
    void b2_hanTraLa14Ngay() throws Exception {
        LocalDate today = LocalDate.now();
        int before = availableCopies(3);

        mvc.perform(post("/api/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\": 3, \"readerEmail\": \"B2.Test@X.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.borrowedAt").value(today.toString()))
                .andExpect(jsonPath("$.dueDate").value(today.plusDays(14).toString()))
                .andExpect(jsonPath("$.readerEmail").value("b2.test@x.com"))
                .andExpect(jsonPath("$.returnedAt").doesNotExist());

        // mượn xong available_copies giảm đúng 1 (đảm bảo không làm hỏng phần mượn)
        org.junit.jupiter.api.Assertions.assertEquals(before - 1, availableCopies(3));
    }

    @Test
    @DisplayName("B2: sách hết bản thì 409 NO_COPY_AVAILABLE")
    void b2_hetBan() throws Exception {
        // sách id 6 có available_copies = 0 trong dữ liệu mẫu
        mvc.perform(post("/api/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\": 6, \"readerEmail\": \"a@x.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("NO_COPY_AVAILABLE"));
    }

    // ------------------------------------------- B3: trả sách, số bản còn lại

    @Test
    @DisplayName("B3: trả sách thì availableCopies TĂNG 1, returnedAt là hôm nay")
    void b3_traSachTangSoBanCon() throws Exception {
        int start = availableCopies(5);

        String loan = borrow(5, "b3.test@x.com");
        org.junit.jupiter.api.Assertions.assertEquals(start - 1, availableCopies(5));

        mvc.perform(post("/api/loans/" + loanId(loan) + "/return"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.returnedAt").value(LocalDate.now().toString()));

        // sau khi trả phải quay về đúng số ban đầu (nếu còn lỗi sẽ là start - 2)
        org.junit.jupiter.api.Assertions.assertEquals(start, availableCopies(5));
    }

    @Test
    @DisplayName("B3: trả lần hai thì 409 ALREADY_RETURNED và số bản còn không đổi")
    void b3_traHaiLan() throws Exception {
        String loan = borrow(8, "b3.twice@x.com");
        int id = loanId(loan);

        mvc.perform(post("/api/loans/" + id + "/return")).andExpect(status().isOk());
        int afterFirstReturn = availableCopies(8);

        mvc.perform(post("/api/loans/" + id + "/return"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ALREADY_RETURNED"));

        org.junit.jupiter.api.Assertions.assertEquals(afterFirstReturn, availableCopies(8));
    }

    @Test
    @DisplayName("B3: lượt mượn đã trả sẵn trong dữ liệu mẫu (id 3) thì 409; id không tồn tại thì 404")
    void b3_truongHopBien() throws Exception {
        mvc.perform(post("/api/loans/3/return"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ALREADY_RETURNED"));

        mvc.perform(post("/api/loans/99999/return"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }
}