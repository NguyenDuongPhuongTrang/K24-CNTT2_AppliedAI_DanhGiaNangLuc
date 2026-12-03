package vn.rikkei.libra;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import vn.rikkei.libra.book.Book;
import vn.rikkei.libra.book.BookRepository;
import vn.rikkei.libra.loan.Loan;
import vn.rikkei.libra.loan.LoanRepository;

/**
 * Test cho POST /api/loans/{id}/renew (Mục 4.2.1).
 * Mỗi test tự tạo lượt mượn riêng qua repository để đặt được dueDate, returnedAt,
 * renewCount tuỳ ý, nên không phụ thuộc thứ tự chạy hay dữ liệu mẫu.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RenewTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private BookRepository bookRepository;

    // ---------------------------------------------------------------- helpers

    /** Tạo và lưu một lượt mượn; trả về id. */
    private long createLoan(LocalDate dueDate, LocalDate returnedAt, int renewCount) {
        Book book = bookRepository.findById(1L).orElseThrow();
        Loan loan = new Loan();
        loan.setBook(book);
        loan.setReaderEmail("renew.test@x.com");
        loan.setBorrowedAt(dueDate.minusDays(14));
        loan.setDueDate(dueDate);
        loan.setReturnedAt(returnedAt);
        loan.setRenewCount(renewCount);
        return loanRepository.save(loan).getId();
    }

    // ---------------------------------------------------------- thành công

    @Test
    @DisplayName("Gia hạn thành công: dueDate +7 ngày, renewCount 0 -> 1, trả 200 cùng dạng LoanResponse")
    void giaHanThanhCong() throws Exception {
        LocalDate due = LocalDate.now().plusDays(5);
        long id = createLoan(due, null, 0);

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.bookId").value(1))
                .andExpect(jsonPath("$.bookTitle").value("Mắt Biếc"))
                .andExpect(jsonPath("$.readerEmail").value("renew.test@x.com"))
                .andExpect(jsonPath("$.dueDate").value(due.plusDays(7).toString()))
                .andExpect(jsonPath("$.renewCount").value(1))
                .andExpect(jsonPath("$.returnedAt").doesNotExist());
    }

    @Test
    @DisplayName("Gia hạn được 2 lần (dueDate +14 ngày), lần thứ 3 bị 409 RENEW_LIMIT")
    void giaHanToiDa2Lan() throws Exception {
        LocalDate due = LocalDate.now().plusDays(5);
        long id = createLoan(due, null, 0);

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.renewCount").value(1))
                .andExpect(jsonPath("$.dueDate").value(due.plusDays(7).toString()));

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.renewCount").value(2))
                .andExpect(jsonPath("$.dueDate").value(due.plusDays(14).toString()));

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("RENEW_LIMIT"));
    }

    @Test
    @DisplayName("Lần bị RENEW_LIMIT không làm đổi dueDate hay renewCount")
    void renewLimitKhongThayDoiDuLieu() throws Exception {
        LocalDate due = LocalDate.now().plusDays(3);
        long id = createLoan(due, null, 2);

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("RENEW_LIMIT"));

        Loan after = loanRepository.findById(id).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals(due, after.getDueDate());
        org.junit.jupiter.api.Assertions.assertEquals(2, after.getRenewCount());
    }

    // ------------------------------------------------------------- ca biên

    @Test
    @DisplayName("Hạn trả đúng hôm nay vẫn được gia hạn")
    void hanDungHomNayVanGiaHanDuoc() throws Exception {
        LocalDate today = LocalDate.now();
        long id = createLoan(today, null, 0);

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueDate").value(today.plusDays(7).toString()))
                .andExpect(jsonPath("$.renewCount").value(1));
    }

    @Test
    @DisplayName("Hạn trả là hôm qua (quá hạn) thì 409 OVERDUE")
    void quaHanThiBiTuChoi() throws Exception {
        long id = createLoan(LocalDate.now().minusDays(1), null, 0);

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("OVERDUE"));
    }

    // ------------------------------------------------------------ các lỗi khác

    @Test
    @DisplayName("Lượt mượn đã trả thì 409 ALREADY_RETURNED")
    void daTraThiBiTuChoi() throws Exception {
        long id = createLoan(LocalDate.now().plusDays(5), LocalDate.now(), 0);

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("ALREADY_RETURNED"));
    }

    @Test
    @DisplayName("Không có lượt mượn thì 404 NOT_FOUND")
    void khongTonTaiThi404() throws Exception {
        mvc.perform(post("/api/loans/99999/renew"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    // -------------------------------------------------- thứ tự kiểm tra lỗi

    @Test
    @DisplayName("Thứ tự: vừa đã trả vừa quá hạn thì ra ALREADY_RETURNED (không phải OVERDUE)")
    void thuTu_daTraTruocQuaHan() throws Exception {
        long id = createLoan(LocalDate.now().minusDays(10), LocalDate.now().minusDays(8), 0);

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ALREADY_RETURNED"));
    }

    @Test
    @DisplayName("Thứ tự: vừa quá hạn vừa đã gia hạn 2 lần thì ra OVERDUE (không phải RENEW_LIMIT)")
    void thuTu_quaHanTruocRenewLimit() throws Exception {
        long id = createLoan(LocalDate.now().minusDays(2), null, 2);

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("OVERDUE"));
    }

    @Test
    @DisplayName("Thứ tự: đã trả và đã gia hạn 2 lần thì ra ALREADY_RETURNED (không phải RENEW_LIMIT)")
    void thuTu_daTraTruocRenewLimit() throws Exception {
        long id = createLoan(LocalDate.now().plusDays(5), LocalDate.now(), 2);

        mvc.perform(post("/api/loans/" + id + "/renew"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ALREADY_RETURNED"));
    }
}
