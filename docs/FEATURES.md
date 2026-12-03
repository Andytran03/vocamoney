# VocaMoney: tính năng hiện tại của app

_Cập nhật: 03/12/2026. Áp dụng cho app Android ở nhánh mới nhất (PR #4, nhánh `claude/project-thread-a2cshc`), gồm cả PR #2 và PR #3 bên dưới. Các PR này chưa merge vào `main`._

## Tóm tắt

App đang ở **lát L0 (nền móng) cộng giao diện**. Người dùng mở app thấy đủ 4 tab với giao diện tối xanh neon và icon Duotone, nhưng **chưa ghi được khoản chi nào**: nút mic bị khóa, chưa có parser, chưa có danh sách giao dịch. Phần đã làm thật là khung app, cơ sở dữ liệu Room, danh mục mặc định, hệ thống giao diện, bộ dữ liệu câu nói mẫu và CI.

Bản demo web (artifact, bản 6) mô phỏng nhiều hơn (ghi bằng giọng nói, xem trước, lịch sử, báo cáo), nhưng đó là bản mẫu chạy trên trình duyệt, **không phải app Android**.

## Trạng thái các PR

| PR | Nhánh | Nội dung | Trạng thái |
|---|---|---|---|
| #1 | `docs/readme` → `main` | README và PRD | Mở |
| #2 | `feat/L0-scaffold` → `main` | Khung app Android, schema Room v1, CI | Mở |
| #3 | `claude/project-thread-i1eeey` → PR #2 | Giao diện Figma tối xanh neon | Mở |
| #4 | `claude/project-thread-a2cshc` → PR #3 | Giữ neon, thêm icon Hugeicons Duotone | Mở (bản mới nhất) |

## 1. Tính năng đã có trong app

### 1.1 Khung app và điều hướng
- App Android viết bằng Kotlin và Jetpack Compose, minSdk 26, targetSdk 35, phiên bản 0.1.0.
- Thanh điều hướng dạng viên thuốc nổi ở dưới với 4 tab: **Tổng quan, Lịch sử, Ghi voice, Cài đặt**. Tab đang chọn là viên xanh có chữ, các tab khác chỉ có icon (vẫn có nhãn cho trình đọc màn hình).
- App mở thẳng vào tab **Ghi voice** (ưu tiên giọng nói).
- Giao diện tràn viền, chỉ có chế độ tối.

### 1.2 Các màn hình

| Màn hình | Đã hiển thị | Chưa hoạt động |
|---|---|---|
| **Ghi voice** | Nút mic lớn, tiêu đề, khẩu hiệu, nhãn "Đang xây dựng", 3 câu nói mẫu ("Mua cà phê 35k", "Mua rau 30k và thịt 90k", "Đổ xăng năm mươi nghìn tiền mặt") | Nút mic bị khóa (màu xám), không ghi âm, không nhận giọng nói |
| **Tổng quan** | Lời chào, "Đã chi tháng này: 0đ", thẻ "Nhấn để nói" (chuyển sang tab Ghi voice), thẻ Hộp thư ngân hàng ghi rõ "Tùy chọn, có ở Sprint 3", thẻ "Chi theo danh mục" ghi rõ sẽ có ở lát L5 | Tổng tiền thật, biểu đồ, số liệu theo ngày/tháng |
| **Lịch sử** | Trạng thái trống ("Chưa có giao dịch nào"), gợi ý câu nói, nút "Ghi giao dịch đầu tiên" (chuyển sang tab Ghi voice) | Danh sách giao dịch, tìm kiếm, bộ lọc, chi tiết |
| **Cài đặt** | Nhóm Quyền (Micro: "Chưa xin"), nhóm Riêng tư (âm thanh gốc không bao giờ lưu, dữ liệu chỉ trên máy), nhóm Dữ liệu (đếm số danh mục đọc trực tiếp từ database: 11) | Bật/tắt thông báo ngân hàng, AI, quản lý danh mục |

Màn hình nào chưa làm đều ghi rõ "Sẽ có ở bản tiếp theo", không giả vờ có dữ liệu (theo PRD §0).

### 1.3 Cơ sở dữ liệu (Room, schema v1)
- 3 bảng: `ledger_entries` (khoản thu chi), `voice_sessions` (phiên giọng nói), `categories` (danh mục).
- Số tiền lưu bằng số nguyên đồng (`Long`), không dùng số thực.
- **11 danh mục hệ thống** được tạo sẵn khi cài app: Bữa sáng, Cà phê, Bữa trưa, Đi chợ, Xăng xe, Đi lại khác, Học phí, Tiền điện, Mua sắm khác, Tiền lương (thu nhập), Chưa phân loại.
- Khóa idempotency trên phiên giọng nói là duy nhất: lưu trùng khóa sẽ bị từ chối (nền cho yêu cầu LED-02).
- Khoản chi trỏ tới danh mục không tồn tại sẽ bị từ chối (khóa ngoại).
- Chỉ khoản đã xác nhận (`CONFIRMED`) được truy vấn cho báo cáo; bản nháp không được tính.
- Đã có sẵn các trạng thái: loại khoản (chi, thu, chuyển khoản nội bộ), trạng thái khoản (nháp, đã xác nhận, loại trừ, đã xóa), phương thức (tiền mặt, ngân hàng, khác, chưa rõ), nguồn (giọng nói, ngân hàng, nhập tay), và 14 trạng thái của màn hình giọng nói.

### 1.4 Lớp domain
- `AmountVnd`: kiểu số tiền VND, chỉ nhận từ 1đ đến 100 tỷ đồng, trả về rỗng thay vì đoán nếu số không hợp lệ; định dạng kiểu Việt Nam ("35.000 ₫").
- Danh mục mặc định và tra cứu danh mục theo mã.

### 1.5 Hệ thống giao diện
- Bảng màu tối xanh neon theo file Figma (nền đen, xanh #2BEA7A, màu cam hổ phách cho mục chờ/ngân hàng), font **Plus Jakarta Sans** đóng gói trong app, số tiền to đậm.
- Thành phần dùng lại: thẻ kính mờ, nền có quầng sáng, header xanh, nút neon, nhãn trạng thái, nút mic, trạng thái trống, dòng danh sách, huy hiệu icon.
- **42 icon Hugeicons Duotone**: viền theo màu chữ, lớp nền thành xanh neon nhạt; trên nền xanh cả hai lớp đổi sang màu tối.
- Có test kiểm tra độ tương phản màu đạt chuẩn AA.

### 1.6 Riêng tư và bảo mật
- App **không xin quyền nào**, kể cả micro (micro sẽ xin đúng lúc ở lát L3).
- Tắt sao lưu tự động lên cloud và chuyển máy (`allowBackup=false`, loại trừ database, file, shared prefs).
- Không ghi âm, không lưu âm thanh.

### 1.7 Dữ liệu mẫu và kiểm thử
- `fixtures/utterances_vi.json`: 11 câu nói mẫu (U01 đến U11) kèm kết quả parser mong đợi, lấy từ PRD §9. Dùng cho parser ở lát L1/L2.
- Unit test: domain (số tiền, danh mục, fixture) và app (database với Robolectric, icon, độ tương phản).
- CI GitHub Actions: chạy test, build APK debug, tải lên artifact `vocamoney-debug-apk` và schema Room.

## 2. Đối chiếu với yêu cầu P0 trong PRD

| Yêu cầu P0 (PRD §3, §6) | Trạng thái |
|---|---|
| Màn hình chính có nút mic nổi bật | Có giao diện, nút chưa hoạt động |
| Xin quyền micro đúng lúc (VOI-01) | Chưa (lát L3) |
| Trạng thái nghe, xử lý, xem trước, lỗi, đã lưu (VOI-02) | Mới có khai báo trạng thái, chưa có màn hình |
| Nhận giọng nói tiếng Việt, có nhập bằng bàn phím (VOI-03, VOI-07) | Chưa (L1 giả lập, L3 thật) |
| Chuẩn hóa số tiền "35k", "ba mươi lăm ngàn" (VOI-04) | Chưa có parser Kotlin; có fixture và parser JS trong demo web làm tham chiếu |
| Nhiều khoản trong một câu (VOI-05, INT-03) | Chưa (L2) |
| Xem trước, sửa, lưu hoặc hủy (VOI-08) | Chưa (L1) |
| Lưu nguyên tử, idempotency (LED-01, LED-02) | Có ràng buộc database, chưa có luồng lưu |
| Lịch sử, chi tiết, sửa/xóa có nhật ký (LED-03) | Chưa (L1, L4) |
| Dashboard theo ngày/tháng/danh mục (LED-04) | Chưa (L5) |
| Chuyển khoản nội bộ không tính là chi (LED-05) | Có loại `TRANSFER`, chưa có báo cáo |
| Không lưu âm thanh gốc (VOI-10) | Đạt (app không ghi âm) |
| Onboarding và thông báo quyền riêng tư | Chưa (L6) |
| Hộp thư ngân hàng, ghép giao dịch, chống trùng (Epic C) | Chưa (L7 đến L9, tùy chọn) |
| Trạng thái trống và trợ năng cơ bản | Có trạng thái trống, nhãn cho trình đọc màn hình, test tương phản |

## 3. Việc tiếp theo theo kế hoạch lát dọc

1. **L1, lõi "Mua cà phê 35k"**: mở nút mic (nhận dạng giả), parser theo luật, màn xem trước, lưu, hiện trong Lịch sử. Đây là mốc chính.
2. **L2** parser nhiều khoản, **L3** nhận giọng nói thật (SpeechRecognizer vi-VN, xin quyền micro), **L7** hộp thư ngân hàng giả.
3. **L4** sửa/xóa và hoàn tác, **L5** tổng quan có số liệu, **L6** onboarding và riêng tư, **L8** ghép giao dịch ngân hàng.
4. **L9** ngân hàng thật (chờ Cổng 1), **L10** gia cố và Cổng 2.
5. Sprint 2: câu khó gọi Claude Haiku qua proxy.

## 4. Lưu ý trước khi phát hành
- **Giấy phép icon**: kiểu Duotone thuộc Hugeicons Pro. Cần xác nhận giấy phép trước khi lên store, nếu không thì đổi sang bộ Stroke Rounded miễn phí (MIT). Xem `third_party/hugeicons/NOTICE.md`.
- Bốn PR đang xếp chồng lên nhau, cần merge theo thứ tự #1 hoặc #2 trước, rồi #3, rồi #4.
