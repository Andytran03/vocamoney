# Review spec Tích lũy & Thử thách (v2.0 → v2.1)

_03/12/2026. Đối chiếu spec v2.0 với code thật ở nhánh PR #4 (commit `6cbcf56`), `docs/PRD.md`, `docs/FEATURES.md` và `docs/ARCHITECTURE.md`._

## Kết luận

Spec v2.0 viết cẩn thận, các nguyên tắc đúng (không giả số dư, không ghi bút toán giả, mọi thao tác phải xác nhận, tính lại từ dữ liệu gốc). Phần lớn chỉ cần chỉnh để khớp với code thật. Có **4 chỗ phải sửa trước khi giao cho agent code**, và **7 quyết định** cần Andy chốt.

## Phải sửa (đã sửa trong v2.1)

1. **Chưa có file schema Room v1 trong repo.** Room chỉ xuất `1.json` lúc build trên CI (artifact `room-schema`), chưa commit. Không có file này thì không viết được test migration v1 → v2. Đã thêm vào S0 và AND-01.
2. **Công thức kế hoạch tiết kiệm bị sai khi hạn gần.** Ví dụ còn 300.000đ, hạn 3 ngày: công thức cũ ra "mỗi tháng khoảng 3.000.000đ", gấp 10 lần số còn thiếu. v2.1 chặn tuần/tháng không vượt số còn thiếu.
3. **Schema đặt khác quy ước đang có.** Code dùng ID kiểu chuỗi (UUID), cột thời gian `*_utc` dạng epoch millis, enum lưu chữ. Spec cũ dùng `created_at`, `version`, `evidence_fingerprint` và thiếu cột nguồn (`source`, `voice_session_id`) để biết khoản tích lũy nào đến từ giọng nói, thiếu `icon_key` dù màn danh sách có icon, và `priority` chưa định nghĩa giá trị. Đã chỉnh.
4. **Mâu thuẫn về hoàn tiền.** Spec vừa nói "chưa có liên kết hoàn tiền thì hoãn", vừa có test AC15 yêu cầu tính lại khi hoàn tiền. Bảng `ledger_entries` thật không có liên kết hoàn tiền, nên v2.1 hoãn AC15 và ghi rõ khoản thu (INCOME) không bao giờ được coi là hoàn tiền.

## Thiếu hoặc chưa rõ (đã bổ sung)

- **Vị trí so với PRD.** PRD không có tiết kiệm/thử thách trong P0; ngân sách và hỏi bằng giọng nói là P1; PRD loại trừ "dự báo tài sản phức tạp". v2.1 ghi rõ đây là nhánh việc ngoài P0, không được làm chậm Cổng 2.
- **Điều hướng.** Thanh tab hiện chỉ sáng khi route trùng tên tab. Nếu thêm màn Tích lũy kiểu phẳng thì vào đó không tab nào sáng. v2.1 yêu cầu đặt Tích lũy làm graph con của Tổng quan.
- **Chưa có ViewModel, repository, DI.** Spec cũ nói "dùng pattern sẵn có" nhưng app chưa có pattern nào; L1 sẽ tạo ra. v2.1 yêu cầu S1 chép pattern của L1, không tự nghĩ ra.
- **Thiếu icon.** 42 icon Duotone hiện có không có heo đất, mục tiêu, cúp, lịch, ngọn lửa chuỗi ngày, tạm dừng. Cần thêm khoảng 6 icon cùng bộ Pro, nên câu hỏi giấy phép Hugeicons càng quan trọng.
- **Khoản chi chưa phân loại** trong thử thách hạn mức cà phê và "không tiêu": v2.1 tính là chi tùy ý cho "không tiêu", và cảnh báo (không tính) cho hạn mức.
- **Danh mục bị xóa giữa thử thách** (khóa ngoại đang `SET NULL`), **tạm dừng mục tiêu đang gắn thử thách 30 ngày**: thêm quy tắc và test AC27 đến AC29.
- **Mất dữ liệu khi đổi máy.** App tắt sao lưu và chưa có xuất dữ liệu, nên mục tiêu sẽ mất khi cài lại. Cài đặt cần nói rõ.
- **Chỉ số North Star không đo được**, vì app không có analytics và spec cấm analytics từ xa. Đề xuất đo bằng khảo sát ở closed beta.
- **Quyền thông báo** (Android 13+) cho nhắc nhở ở S4.
- Bỏ trạng thái "offline/lỗi mạng" và "thử lại qua mạng" vì tính năng chạy hoàn toàn trên máy; bỏ ca giờ mùa hè vì Việt Nam không có.
- Tên intent theo kiểu PRD (`CREATE_GOAL`, `CREATE_ALLOCATION`, `CREATE_RELEASE`); fixture tiết kiệm để file riêng để không đụng U01–U11.
- Gán agent phụ trách cho từng bước S0–S5 theo đội 9 agent.

## Andy cần chốt

| # | Câu hỏi | Đề xuất |
|---|---|---|
| D1 | Làm S1–S3 sau L5, hay ngay sau L1? | **Đã chốt 03/12/2026: sau L5** |
| D2 | Tích lũy nằm trong Tổng quan hay thành tab thứ 5? | Nằm trong Tổng quan |
| D3 | "Không tiêu" mặc định loại trừ danh mục nào? | Đi chợ, xăng xe, học phí, tiền điện |
| D4 | Xác nhận "hôm nay không tiêu" bằng cách nào? | Chạm vào ô ngày trên lịch |
| D5 | Giấy phép Hugeicons Pro | Chốt trước khi merge S1, không thì đổi bộ MIT |
| D6 | Đo chỉ số khi không có analytics | Khảo sát ở closed beta |
| D7 | Merge chồng PR #1 đến #5 trước khi bắt đầu | Có, theo thứ tự |

## Việc nhỏ ngoài spec

Tiêu đề và mô tả PR #4 vẫn ghi "vàng chanh, cam san hô" dù code đã quay về xanh neon. Nên sửa lại cho khỏi nhầm khi merge.
