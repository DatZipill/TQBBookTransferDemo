# TQB Book Transfer – Demo App Android (Thư viện Tạ Quang Bửu, HUST)

Ứng dụng Android demo được xây dựng dựa trên toàn văn báo cáo và các sơ đồ phân tích thiết kế trong thư mục cha (`BaoCao_DayDu_ChuyenQuyenMuonSach.md` và `hinh/`).

## 1. Mở và chạy bằng Android Studio

1. Mở **Android Studio** (Ladybug / Meerkat trở lên, hỗ trợ AGP `8.9.1`, Gradle `8.12`, JDK `17` hoặc `21`).
2. Chọn **File -> Open...** và chọn thư mục `TqbBookTransferDemo`.
3. Đợi Gradle Sync hoàn tất (`compileSdk = 35`, `minSdk = 26`).
4. Chọn thiết bị Android Emulator (API 26+) hoặc điện thoại Android thật rồi nhấn **Run** (`app`).

Kiểm tra nhanh từ dòng lệnh:

```bash
./gradlew testDebugUnitTest assembleDebug
```

## 2. Kiến trúc mã nguồn (khớp Hình 5.1 & Hình 4.5)

Package gốc `hn.hust.library.transfer`:

- `domain.model`: `TransferRequest` (State Machine: `PENDING`, `COMPLETED`, `REJECTED`, `EXPIRED`, `CANCELLED`), `Loan` (`transferTo`), `TransferPolicy` (`allows`), `ConditionEvidence`, `TransferConfirmation`, `TransferRecord`, `OutboxNotification`.
- `application.port`: 6 Port interfaces (`TransferRepository`, `CirculationGateway`, `StudentLookup`, `EvidenceStorage`, `NotificationPort`, `AuthPort`).
- `application.eligibility`: `TransferEligibilityService` (kiểm tra QT01 – QT04), `PolicyAdministration` (CO6 / UC07).
- `application.transfer`: `TransferApplicationService` (bảo đảm NFR2 nguyên tử khi gọi `atomicReassign()`, Idempotency-Key, lazy expire 410, Outbox), `ExpirationScheduler`.
- `application.query`: `LoanQueryService` (UC01), `AuditQueryService` (UC05, UC06).
- `infrastructure`: `TqbDatabaseHelper` (SQLite bám sát lược đồ SQL Phụ lục A.4 với `ux_one_pending_per_loan`), `SqliteTransferRepository`, `SqliteCirculationAdapter`, `SqliteStudentLookup`, `SsoIdentityAdapter`, `LocalEvidenceStorage`, `OutboxNotificationAdapter`, `NotificationWorker`.
- `presentation`: `TransferController` (GRASP Controller) + giao diện Jetpack Compose / Material 3 gồm đầy đủ **UI-01, UI-02, UI-02a, UI-03, UI-04, UI-05, UI-06, UI-07**.

## 3. Hướng dẫn demo các luồng chính (3 vai trò)

1. **Đăng nhập & Đổi nhanh vai trò (HUST SSO):**
   - `20224001` (**Nguyễn Minh An** – SV A): đang mượn 5 cuốn sách mẫu khớp Wireframe Hình 4.18 (`Giải tích 1`, `Vật lý đại cương 2` đã chuyển 2/2, `Nhập môn CNPM` có người đặt trước, `Cấu trúc dữ liệu & GT`, `Toán rời rạc` quá hạn), đồng thời có 1 yêu cầu `PENDING` do SV C gửi sang để test ngay màn **UI-03**.
   - `20235002` (**Nguyễn Văn Bình** – SV B): thẻ hoạt động, dùng để nhận sách từ SV A.
   - `20236110` (**Lê Thu Hà** – SV C): thẻ hoạt động.
   - `20224999` (**Phạm Hoàng Nam**): thẻ bị khóa (`LOCKED` – test QT04).
   - `20215678` (**Trần Quốc Bảo**): đã mượn 5/5 cuốn (đạt hạn mức – test QT04).
   - `LIB-001` (**Trần Thị C** – Thủ thư): mở Cổng quản trị **UI-05** & **UI-06**.
2. **Luồng Sender (`UI-01` → `UI-02` / `UI-02a` → `UI-07` → `UI-04`):**
   - Đăng nhập SV A (`20224001`), chọn `Giải tích 1 – GT.0123-05` → bấm **Chuyển quyền**.
   - Nhập MSSV `20235002` hoặc bấm **QR** (`UI-02a` hỗ trợ Camera preview và quét thẻ QR mẫu).
   - Chụp 1–2 ảnh (bằng Camera thật, Thư viện hoặc nút **Ảnh mẫu (Demo)**), tích checklist và bấm **Gửi yêu cầu chuyển quyền**.
3. **Luồng Receiver (`Push Notification` / `UI-04` → `UI-03` → `UI-07`):**
   - Chuyển sang tài khoản SV B (`20235002`) bằng biểu tượng tài khoản góc phải trên.
   - Chạm vào banner thông báo hoặc mục **Yêu cầu**, kiểm tra ảnh hiện trạng (chạm để phóng to/thu nhỏ), tích cam kết v1.2 rồi bấm **Xác nhận nhận sách** (hoặc **Từ chối** kèm lý do).
4. **Cổng Thủ thư (`UI-05` & `UI-06`):**
   - Chuyển sang **Thủ thư: Trần Thị C** để tra cứu chuỗi luân chuyển theo `GT.0123-01` / MSSV, đối soát ảnh hiện trạng và chỉnh sửa quy tắc (`max_transfer_count`, `timeout_minutes`).
5. **Phòng thí nghiệm Mô phỏng (Tab *Thông báo & Lab*):**
   - Thử bật lỗi CSDL lõi (`503` – TC11 / NFR2), lỗi kênh Push (`Retry Outbox` – TC12), tua nhanh `+25 giờ` (TC08), khóa thẻ SV B đột xuất (TC06) và đặt lại dữ liệu mẫu bất kỳ lúc nào.
# TQBBookTransferDemo
