# Bài làm Applied AI

Họ tên:
Mã sinh viên:
Lớp:
Repository:
Công cụ AI đã dùng (ví dụ ChatGPT, Gemini, Claude, Copilot):

## 1. Nhật ký dùng AI (Mục 4.4 – tối thiểu 5 dòng, mỗi dòng đủ 4 cột)

| # | Bạn hỏi / giao việc gì cho AI | AI trả lời / sinh ra gì (tóm tắt) | Bạn giữ, sửa hay bỏ – vì sao | Bạn kiểm chứng bằng cách nào (lệnh, test, kết quả) |
|---|---|---|---|---|
| 1 |  |  |  |  |
| 2 |  |  |  |  |
| 3 |  |  |  |  |
| 4 |  |  |  |  |
| 5 |  |  |  |  |

## 2. Lỗi đã sửa (Mục 4.1)

| Lỗi | Nguyên nhân (tệp, dòng) | Cách sửa | Test chứng minh |
|---|---|---|---|
| B1 |  BookRepository.java dòng 13–14: chỉ so title, LIKE phân biệt hoa thường|Thêm điều kiện author, bọc lower() cả hai vế, đặt cặp or trong ngoặc  |BugFixTest.b1_keywordTheoTenSach_khongPhanBietHoaThuong, b1_keywordTheoTenTacGia, b1_keywordKetHopGenre. <br/>Trước sửa: FAILED. Sau sửa: PASSED.  |
| B2 |  LoanService.java dòng 39: today.plusWeeks(LOAN_DAYS) cộng 14 tuần thay vì 14 ngày|Đổi plusWeeks thành plusDays  |BugFixTest.b2_hanTraLa14Ngay. <br/>Trước sửa: FAILED. Sau sửa: PASSED.  |
| B3 |  LoanService.java dòng 51: getAvailableCopies() - 1|Đổi thành + 1  |BugFixTest.b3_traSachTangSoBanCon.<br/>Trước sửa: FAILED. Sau sửa: PASSED.  |

- Lệnh: ./gradlew test --tests "vn.rikkei.libra.BugFixTest" 

    Trước khi sửa: 9 tests completed, 5 failed -> BUILD FAILED (FAILED: 3 test B1, b2_hanTraLa14Ngay, b3_traSachTangSoBanCon)

- Lệnh: ./gradlew test 

    Sau khi sửa: BUILD SUCCESSFUL in 10s (toàn bộ test pass, gồm cả TuKiemTraTest và các test bảo vệ b1_khongKeyword, b2_hetBan, b3_traHaiLan, b3_truongHopBien, chứng minh không làm hỏng chức năng khác)

## 3. Tính năng AI POST /api/ai/recommendations (Mục 4.3)

### Prompt hệ thống bạn dùng (dán nguyên văn)

### Bạn xử lý thế nào khi mô hình trả sai định dạng, bịa dữ liệu, hoặc dịch vụ lỗi

### Một lần AI (trợ lý lập trình) gợi ý sai và bạn phát hiện ra
