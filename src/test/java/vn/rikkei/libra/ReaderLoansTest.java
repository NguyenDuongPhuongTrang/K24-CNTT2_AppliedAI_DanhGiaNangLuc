package vn.rikkei.libra;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import vn.rikkei.libra.book.Book;
import vn.rikkei.libra.book.BookRepository;
import vn.rikkei.libra.loan.Loan;
import vn.rikkei.libra.loan.LoanRepository;

/**
 * Test cho GET /api/readers/{email}/loans?status= (Mục 4.2.2).
 *
 * Mỗi test tự tạo lượt mượn cho một email riêng (không trùng test khác) nên không ảnh hưởng nhau.
 * Hai test đầu đọc dữ liệu mẫu trong data.sql (an.nguyen, binh.tran).
 */
@SpringBootTest
@AutoConfigureMockMvc
class ReaderLoansTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private BookRepository bookRepository;

    // ---------------------------------------------------------------- helpers

    private long createLoan(String email, LocalDate dueDate, LocalDate returnedAt) {
        Book book = bookRepository.findById(1L).orElseThrow();
        Loan loan = new Loan();
        loan.setBook(book);
        loan.setReaderEmail(email);
        loan.setBorrowedAt(dueDate.minusDays(14));
        loan.setDueDate(dueDate);
        loan.setReturnedAt(returnedAt);
        loan.setRenewCount(0);
        return loanRepository.save(loan).getId();
    }

    private String listJson(String email) throws Exception {
        return mvc.perform(get("/api/readers/" + email + "/loans"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Lấy giá trị một trường của phần tử có id cho trước trong mảng JSON, dưới dạng chuỗi. */
    private String field(String json, long id, String name) {
        List<Object> found = JsonPath.read(json, "$[?(@.id==" + id + ")]." + name);
        assertEquals(1, found.size(), "Không thấy lượt mượn id=" + id + " trong kết quả");
        return String.valueOf(found.get(0));
    }

    // ------------------------------------------------------- dữ liệu rỗng / mẫu

    @Test
    @DisplayName("Bạn đọc chưa mượn lần nào: 200 và mảng rỗng")
    void banDocChuaMuonTraMangRong() throws Exception {
        mvc.perform(get("/api/readers/chua.muon.bao.gio@example.com/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("Dữ liệu mẫu an.nguyen: id 2 (OVERDUE 6 ngày, 30000) đứng trước id 1 (ACTIVE); lọc OVERDUE chỉ ra id 2")
    void duLieuMauAnNguyen() throws Exception {
        mvc.perform(get("/api/readers/an.nguyen@example.com/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[0].bookId").value(2))
                .andExpect(jsonPath("$[0].bookTitle").value("Sherlock Holmes Toàn Tập"))
                .andExpect(jsonPath("$[0].status").value("OVERDUE"))
                .andExpect(jsonPath("$[0].overdueDays").value(6))
                .andExpect(jsonPath("$[0].lateFee").value(30000))
                .andExpect(jsonPath("$[0].returnedAt").value(nullValue()))
                .andExpect(jsonPath("$[1].id").value(1))
                .andExpect(jsonPath("$[1].status").value("ACTIVE"))
                .andExpect(jsonPath("$[1].overdueDays").value(0))
                .andExpect(jsonPath("$[1].lateFee").value(0));

        mvc.perform(get("/api/readers/an.nguyen@example.com/loans").param("status", "OVERDUE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(2));
    }

    @Test
    @DisplayName("Dữ liệu mẫu binh.tran: id 3 đã trả muộn 4 ngày (20000) rồi đến id 4 (ACTIVE)")
    void duLieuMauBinhTran() throws Exception {
        mvc.perform(get("/api/readers/binh.tran@example.com/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[0].status").value("RETURNED"))
                .andExpect(jsonPath("$[0].renewCount").value(1))
                .andExpect(jsonPath("$[0].overdueDays").value(4))
                .andExpect(jsonPath("$[0].lateFee").value(20000))
                .andExpect(jsonPath("$[1].id").value(4))
                .andExpect(jsonPath("$[1].status").value("ACTIVE"));
    }

    // --------------------------------------------------------------- sắp xếp

    @Test
    @DisplayName("Sắp theo dueDate tăng dần, dueDate bằng nhau thì theo id")
    void sapXepTheoDueDateRoiId() throws Exception {
        String email = "sapxep@example.com";
        LocalDate today = LocalDate.now();
        long muon = createLoan(email, today.plusDays(5), null);        // hạn muộn nhất
        long somA = createLoan(email, today.plusDays(2), null);        // cùng hạn, id nhỏ hơn
        long somB = createLoan(email, today.plusDays(2), null);        // cùng hạn, id lớn hơn

        mvc.perform(get("/api/readers/" + email + "/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].id").value(somA))
                .andExpect(jsonPath("$[1].id").value(somB))
                .andExpect(jsonPath("$[2].id").value(muon));
    }

    // ------------------------------------------------- status, overdueDays, lateFee

    @Test
    @DisplayName("Tính đúng status, overdueDays, lateFee cho các trường hợp (kể cả ca biên)")
    void tinhStatusVaPhiTreHan() throws Exception {
        String email = "tinhphi@example.com";
        LocalDate today = LocalDate.now();

        long quaHan1Ngay = createLoan(email, today.minusDays(1), null);
        long hanHomNay = createLoan(email, today, null);
        long conHan = createLoan(email, today.plusDays(10), null);
        long traMuon3Ngay = createLoan(email, today.minusDays(10), today.minusDays(7));
        long traDungHan = createLoan(email, today.minusDays(10), today.minusDays(10));
        long traSom = createLoan(email, today.minusDays(10), today.minusDays(13));

        String json = listJson(email);

        // chưa trả, hạn hôm qua: OVERDUE, 1 ngày, 5000
        assertEquals("OVERDUE", field(json, quaHan1Ngay, "status"));
        assertEquals("1", field(json, quaHan1Ngay, "overdueDays"));
        assertEquals("5000", field(json, quaHan1Ngay, "lateFee"));

        // chưa trả, hạn đúng hôm nay: vẫn ACTIVE
        assertEquals("ACTIVE", field(json, hanHomNay, "status"));
        assertEquals("0", field(json, hanHomNay, "overdueDays"));
        assertEquals("0", field(json, hanHomNay, "lateFee"));

        // chưa trả, còn hạn: ACTIVE
        assertEquals("ACTIVE", field(json, conHan, "status"));
        assertEquals("0", field(json, conHan, "overdueDays"));

        // đã trả muộn 3 ngày: RETURNED, 3 ngày, 15000
        assertEquals("RETURNED", field(json, traMuon3Ngay, "status"));
        assertEquals("3", field(json, traMuon3Ngay, "overdueDays"));
        assertEquals("15000", field(json, traMuon3Ngay, "lateFee"));

        // đã trả đúng hạn và trả sớm: RETURNED nhưng 0 ngày, 0 đồng
        assertEquals("RETURNED", field(json, traDungHan, "status"));
        assertEquals("0", field(json, traDungHan, "overdueDays"));
        assertEquals("0", field(json, traDungHan, "lateFee"));

        assertEquals("RETURNED", field(json, traSom, "status"));
        assertEquals("0", field(json, traSom, "overdueDays"));
        assertEquals("0", field(json, traSom, "lateFee"));
    }

    // ------------------------------------------------------------ lọc status

    @Test
    @DisplayName("Tham số status lọc đúng từng nhóm ACTIVE / OVERDUE / RETURNED")
    void locTheoStatus() throws Exception {
        String email = "loc@example.com";
        LocalDate today = LocalDate.now();
        long active = createLoan(email, today.plusDays(4), null);
        long overdue = createLoan(email, today.minusDays(3), null);
        long returned = createLoan(email, today.minusDays(8), today.minusDays(9));

        mvc.perform(get("/api/readers/" + email + "/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        mvc.perform(get("/api/readers/" + email + "/loans").param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(active))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));

        mvc.perform(get("/api/readers/" + email + "/loans").param("status", "OVERDUE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(overdue))
                .andExpect(jsonPath("$[0].overdueDays").value(3))
                .andExpect(jsonPath("$[0].lateFee").value(15000));

        mvc.perform(get("/api/readers/" + email + "/loans").param("status", "RETURNED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(returned));
    }

    @Test
    @DisplayName("Lọc status ra không có phần tử nào: 200 và mảng rỗng")
    void locKhongCoKetQuaTraMangRong() throws Exception {
        String email = "chicohantra@example.com";
        createLoan(email, LocalDate.now().plusDays(4), null);

        mvc.perform(get("/api/readers/" + email + "/loans").param("status", "RETURNED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    @DisplayName("status không hợp lệ (XYZ, chữ thường) thì 400 BAD_REQUEST")
    void statusKhongHopLeThi400() throws Exception {
        mvc.perform(get("/api/readers/an.nguyen@example.com/loans").param("status", "XYZ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/readers/an.nguyen@example.com/loans").param("status", "overdue"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // bạn đọc không tồn tại nhưng status sai: vẫn là 400
        mvc.perform(get("/api/readers/khong.ton.tai@example.com/loans").param("status", "XYZ"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    // ---------------------------------------------------- email, dạng JSON, tích hợp

    @Test
    @DisplayName("Email trên đường dẫn viết hoa vẫn tìm ra lượt mượn (email lưu chữ thường)")
    void emailKhongPhanBietHoaThuong() throws Exception {
        createLoan("hoathuong@example.com", LocalDate.now().plusDays(4), null);

        mvc.perform(get("/api/readers/HoaThuong@Example.COM/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    @DisplayName("Mỗi phần tử có đủ 10 trường theo đặc tả")
    void phanTuCoDuTruong() throws Exception {
        String email = "dutruong@example.com";
        createLoan(email, LocalDate.now().plusDays(4), null);

        Map<String, Object> item = JsonPath.read(listJson(email), "$[0]");
        List<String> expected = List.of("id", "bookId", "bookTitle", "borrowedAt", "dueDate",
                "returnedAt", "renewCount", "status", "overdueDays", "lateFee");
        assertTrue(item.keySet().containsAll(expected),
                "Thiếu trường, hiện có: " + item.keySet());
    }

    @Test
    @DisplayName("Mượn sách qua API rồi xem danh sách: thấy lượt mượn ACTIVE (email được chuẩn hoá chữ thường)")
    void muonQuaApiRoiXemDuoc() throws Exception {
        mvc.perform(post("/api/loans")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\": 5, \"readerEmail\": \"Qua.Api@Example.com\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/readers/qua.api@example.com/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].bookId").value(5))
                .andExpect(jsonPath("$[0].bookTitle").value("Dế Mèn Phiêu Lưu Ký"))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].overdueDays").value(0))
                .andExpect(jsonPath("$[0].lateFee").value(0));
    }
}