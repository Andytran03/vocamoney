# Kiến trúc VocaMoney

Tài liệu này mô tả app sau các lát **L1–L6**: ghi chi tiêu bằng câu nói hoặc gõ, xem trước, lưu, sửa/xóa/hoàn tác, tổng quan, onboarding và quyền riêng tư. Mỗi lát sau cập nhật lại khi thêm thành phần mới. Nguồn yêu cầu: [PRD](PRD.md) §0, §8, §10.

## Tổng quan

- Android native: Kotlin, Jetpack Compose, Material 3. `minSdk 26`, `targetSdk 35`.
- MVVM + repository, trạng thái UI một chiều. L1 tạo mẫu đầu tiên: `VoiceViewModel` (StateFlow) + `LedgerRepository`.
- Dữ liệu lưu trên máy bằng Room. Không có backend trong P0; proxy cho LLM cloud chỉ thêm từ Sprint 2 khi cần.
- DI thủ công qua `VocaMoneyApp` (một `database` dùng chung). Đổi sang Hilt khi số binding đủ lớn.

## Module Gradle

```text
android/
├── domain/   # Kotlin thuần (JVM), không phụ thuộc Android: model, quy tắc, sau này là use-case và parser
└── app/      # Ứng dụng Android: core/, data/, feature/*
```

`domain` tách riêng để test nhanh trên JVM và để logic tiền tệ, parser không phụ thuộc Android. Trong `app`, thư mục theo §10:

| Gói | Nội dung |
|---|---|
| `core/designsystem` | Màu §5 (`#137C69`, `#112B3C`, `#E7F5EF`, `#F6BC61`, `#F5F7F8`), khoảng cách 8dp, bo góc 16–20dp |
| `core/navigation` | Thanh điều hướng 4 tab: Tổng quan / Lịch sử / Ghi voice / Cài đặt. App mở ở tab Ghi voice |
| `data/local` | Room: entity, DAO, `VocaMoneyDatabase`, seed danh mục |
| `feature/*` | Màn hình theo tab. Trong L0 các màn hình chỉ báo "Sẽ có ở bản tiếp theo", không giả vờ có chức năng |

## Luồng L1: câu nói → lịch sử

```text
Mic (giả lập, chỉ debug) hoặc ô gõ câu
  → RuleBasedIntentParser (domain, thuần Kotlin, chạy trên máy)
  → Draft | NeedClarification | Deferred | Unknown
  → Màn xem trước: sửa mô tả, số tiền, danh mục, thanh toán; bỏ bớt khoản
  → "Lưu": LedgerRepository.save() trong một transaction Room
  → Lịch sử (nhóm theo ngày) và tổng chi tháng ở Tổng quan
```

| Thành phần | Vị trí | Ghi chú |
|---|---|---|
| `AmountExtractor` | `domain/parser` | "35k", "35 nghìn", "35.000đ", "1tr5", "ba mươi lăm ngàn", "hai triệu rưỡi". Số không đơn vị dưới 1.000 ("cà phê 35") bị coi là chưa rõ, không đoán (BR-02) |
| `CategoryMatcher` | `domain/parser` | Từ khóa → ID danh mục hệ thống. Không khớp thì `UNCATEGORIZED` và màn xem trước nhắc chọn lại. Gõ không dấu chỉ dùng khi cả câu không dấu |
| `RuleBasedIntentParser` | `domain/parser` | Chia nhiều khoản theo số tiền, nhận "tiền mặt"/"chuyển khoản", "sáng nay"/"hôm qua". Câu sửa khoản (L4) và ghép ngân hàng (L8) trả về `Deferred`, không ghi gì |
| `EditableItem`, `DraftTotals` | `domain/ledger` | Kiểm tra từng ô trên màn xem trước; tổng chỉ hiện khi mọi ô hợp lệ |
| `LedgerRepository` | `app/data/ledger` | Ghi `voice_sessions` + `ledger_entries` trong một transaction. Khóa idempotency tạo khi có bản nháp, nên bấm Lưu hai lần chỉ ghi một lần (LED-01, LED-02) |
| `SpeechInput` | `app/feature/voice` | `AndroidSpeechInput` (L3): SpeechRecognizer của Android, tiếng Việt `vi-VN`, chỉ trả về chữ, không lưu âm thanh. Quyền micro chỉ xin khi người dùng nhấn mic; từ chối thì vẫn gõ được và có nút mở cài đặt. Bản debug có thêm nút "Giả lập một câu mẫu" (`SimulatedSpeechInput`, source set `debug/`), bản release không chứa |

Nguồn của mỗi khoản được lưu lại: `source = VOICE` khi nói (kể cả giả lập), `MANUAL` khi gõ; `recognizer_provider` là `simulated-debug` hoặc `typed`.

## Sửa, xóa, hoàn tác (L4)

- Nhấn một dòng ở Lịch sử để mở chi tiết: nguồn (giọng nói/gõ), câu gốc, sửa mô tả/số tiền/danh mục/thanh toán, xóa.
- Xóa là xóa mềm (`status = DELETED`): khoản rời Lịch sử và tổng, Lịch sử hiện "Đã xóa · Hoàn tác". Màn "Đã lưu" cũng có Hoàn tác.
- Bảng `audit_events` (schema v2) ghi CREATE/UPDATE/DELETE/RESTORE với ảnh chụp các trường tiền, không chứa câu gốc.

## Tổng quan (L5)

`DashboardStats` (domain) tính chi hôm nay, chi/thu tháng, chi theo danh mục và 7 ngày gần nhất từ các khoản đã xác nhận. Chuyển khoản nội bộ không tính là chi.

## Onboarding và quyền riêng tư (L6)

- 3 trang giới thiệu lần đầu mở app (không xin quyền nào ở đây). Xem lại được trong Cài đặt.
- Câu gốc giữ 30 ngày (`retention_expires_at`), xóa khi app khởi động. Cài đặt có: xuất CSV (người dùng chọn nơi lưu, không cần quyền bộ nhớ), xóa các câu gốc, xóa toàn bộ dữ liệu (có hỏi lại). Xem [PRIVACY.md](PRIVACY.md).

## Dữ liệu (schema Room v2)

| Bảng | Ghi chú |
|---|---|
| `categories` | 11 danh mục hệ thống seed khi tạo DB (§8). ID ổn định như `FOOD_COFFEE` |
| `voice_sessions` | Một lần bấm mic. `idempotency_key` UNIQUE để thử lại không lưu trùng (BR-04). Không lưu audio |
| `ledger_entries` | Nguồn sự thật tài chính. FK tới `voice_sessions` và `categories` |
| `audit_events` | Từ v2 (L4). Nhật ký thay đổi, chỉ thêm, không chứa câu gốc |

Quy ước:
- Tiền: `Long` đơn vị đồng, không bao giờ dùng `Float`/`Double`. `AmountVnd.of()` trả `null` cho số ≤ 0 hoặc quá 100 tỷ (BR-13).
- Thời gian: epoch millis UTC. Chỉ đổi sang giờ địa phương (`Asia/Ho_Chi_Minh`) khi hiển thị hoặc khi hiểu "hôm qua", "sáng nay".
- Enum lưu dạng TEXT theo tên.
- Schema được Room xuất ra `android/app/schemas/` khi build và **phải được commit** (CI báo lỗi nếu thiếu hoặc khác). L1 không đổi schema. Từ v2 trở đi mọi thay đổi schema cần migration và test migration.

Schema v5 (L7) thêm `bank_transactions` (chỉ các trường đã tách, không giữ văn bản gốc; `fingerprint` duy nhất để chống trùng), `bank_entry_allocations` (một giao dịch ngân hàng trả cho một hoặc nhiều khoản sổ cái, tổng không vượt số ngân hàng) và `processed_notifications` (băm của thông báo đã nhận, giữ 7 ngày). `user_rules` (P1) chưa có. `MigrationTest` dựng DB thật từ từng `N.json` rồi mở bằng phiên bản mới nhất để kiểm tra migration.

## Ngân hàng (L7–L8, tùy chọn)

- Chỉ có nguồn giả "Ngân hàng Mẫu" (`MockBankAdapter`, định dạng tự đặt), và chỉ trong bản debug. Bản release ghi rõ "Chưa hỗ trợ ngân hàng nào". Ngân hàng thật là L9, chờ Cổng 1.
- Nguồn tắt mặc định; bật phải qua hộp giải thích. Chỉ gói trong danh sách cho phép mới được đọc. OTP, quảng cáo, giao dịch thất bại bị bỏ. Thiếu trường thì để trống, không đoán.
- Giao dịch chờ không tính vào tổng. Mọi ghi vào sổ đi qua `LedgerRepository.save` với `BankLink`, trong cùng một transaction, nên một giao dịch chỉ được tính một lần. Xóa hết các khoản của một giao dịch thì nó quay lại hộp thư; khôi phục khoản cũ bị từ chối nếu giao dịch đã được ghép lại.
- Giọng nói: mở từ hộp thư thì số tiền lấy từ ngân hàng ("Tiền ăn trưa" là đủ). Nói "85 nghìn vừa chuyển khoản là ăn trưa" thì `BankMatcher` tìm giao dịch chờ cùng số tiền trong 48 giờ: một thì gợi ý, nhiều thì người dùng chọn, không có thì không ghép.

## Riêng tư và bảo mật

- Quyền duy nhất là `RECORD_AUDIO` (từ L3), chỉ xin lúc người dùng nhấn mic. Cài đặt hiện trạng thái thật của quyền.
- Tắt sao lưu: `allowBackup=false` và `data_extraction_rules.xml` loại trừ mọi miền dữ liệu, để dữ liệu tài chính không rời máy qua bản sao lưu không mã hóa (§12).

## Dữ liệu mẫu

`fixtures/utterances_vi.json` chứa câu nói tiếng Việt và kết quả parser mong đợi, gồm đủ 8 dòng bảng fixture §9 và các ví dụ §1. `FixturesTest` kiểm tra mọi danh mục trong fixture đều có trong seed và mọi số tiền hợp lệ, và câu chưa rõ số tiền không sinh khoản nào.

## Build và test

Cần JDK 17+ và Android SDK (compileSdk 35).

```bash
cd android
./gradlew :domain:test :app:testDebugUnitTest   # unit test, Room test chạy bằng Robolectric
./gradlew :app:assembleDebug                    # APK debug
./gradlew -PskipAndroid=true :domain:test       # máy không có Android SDK: chỉ module domain
```

CI (`.github/workflows/android.yml`) chạy cả hai lệnh đầu cho mỗi PR và lưu báo cáo test, schema Room và APK debug làm artifact.
