# Quyền riêng tư trong VocaMoney (bản MVP)

Tài liệu kỹ thuật mô tả app đang xử lý dữ liệu thế nào. Đây **không** phải chính sách quyền riêng tư pháp lý; bản đó cần rà soát pháp lý theo quy định Việt Nam trước khi phát hành (PRD §12).

| Dữ liệu | Ở đâu | Giữ bao lâu | Người dùng làm được gì |
|---|---|---|---|
| Âm thanh | Không lưu. SpeechRecognizer của Android nhận giọng nói và chỉ trả về chữ | Không có | Không áp dụng |
| Câu gốc (nói hoặc gõ) | `voice_sessions.transcript`, trên máy | 30 ngày, xóa khi app khởi động | Xóa tất cả câu gốc trong Cài đặt |
| Khoản thu chi | `ledger_entries`, trên máy | Đến khi người dùng xóa | Sửa, xóa (có hoàn tác), xuất CSV, xóa toàn bộ |
| Nhật ký thay đổi | `audit_events`, trên máy, chỉ các trường tiền | Theo khoản | Xóa cùng "Xóa toàn bộ dữ liệu" |

- **Quyền**: chỉ `RECORD_AUDIO`, xin lúc người dùng nhấn mic lần đầu. Từ chối vẫn gõ câu được.
- **Sao lưu**: tắt (`allowBackup=false`, `data_extraction_rules.xml` loại trừ mọi miền), dữ liệu tài chính không rời máy qua bản sao lưu.
- **Mạng**: app không gửi dữ liệu nào lên máy chủ của mình. Việc nhận giọng nói có thể dùng mạng tùy dịch vụ nhận giọng nói của máy; app không hứa chạy offline.
- **Cloud AI (Sprint 2, chưa làm)**: gửi câu khó lên Claude Haiku qua proxy cần người dùng bật rõ ràng, và cần quyết định riêng về quyền riêng tư trước khi làm.
- **Xuất CSV**: người dùng chọn nơi lưu qua hộp thoại hệ thống; ô bắt đầu bằng `= + - @` được thêm dấu `'` để bảng tính không chạy như công thức.
