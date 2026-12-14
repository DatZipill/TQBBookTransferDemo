package hn.hust.library.transfer.infrastructure.persistence

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import hn.hust.library.transfer.domain.model.CardStatus
import hn.hust.library.transfer.domain.model.LoanStatus
import hn.hust.library.transfer.domain.model.OutboxStatus
import hn.hust.library.transfer.domain.model.ReservationStatus
import hn.hust.library.transfer.domain.model.TransferEventType
import hn.hust.library.transfer.domain.model.TransferStatus
import hn.hust.library.transfer.infrastructure.storage.LocalEvidenceStorage
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Cơ sở dữ liệu SQLite bám sát Lược đồ SQL tại Phụ lục A.4 & Hình 4.16.
 * Gồm 3 bảng tham chiếu CSDL lõi (students, book_copies, loans) và 6 bảng phân hệ + policy_audit_logs.
 */
class TqbDatabaseHelper(
    private val appContext: Context,
    private val evidenceStorage: LocalEvidenceStorage
) : SQLiteOpenHelper(appContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        createTables(db)
        seedInitialData(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        dropAllTables(db)
        onCreate(db)
    }

    fun resetToDemoSeed() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            dropAllTables(db)
            createTables(db)
            seedInitialData(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun dropAllTables(db: SQLiteDatabase) {
        db.execSQL("DROP TABLE IF EXISTS notification_outbox")
        db.execSQL("DROP TABLE IF EXISTS transfer_records")
        db.execSQL("DROP TABLE IF EXISTS transfer_confirmations")
        db.execSQL("DROP TABLE IF EXISTS condition_evidences")
        db.execSQL("DROP TABLE IF EXISTS transfer_requests")
        db.execSQL("DROP TABLE IF EXISTS policy_audit_logs")
        db.execSQL("DROP TABLE IF EXISTS transfer_policies")
        db.execSQL("DROP TABLE IF EXISTS loans")
        db.execSQL("DROP TABLE IF EXISTS book_copies")
        db.execSQL("DROP TABLE IF EXISTS students")
    }

    private fun createTables(db: SQLiteDatabase) {
        // 3 bảng mô phỏng Core Circulation DB
        db.execSQL(
            """
            CREATE TABLE students (
                student_id TEXT PRIMARY KEY,
                full_name TEXT NOT NULL,
                card_status TEXT NOT NULL,
                active_loan_count INTEGER NOT NULL,
                max_loan_limit INTEGER NOT NULL DEFAULT 5,
                qr_token TEXT NOT NULL,
                faculty TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE book_copies (
                copy_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                course_code TEXT NOT NULL,
                reservation_status TEXT NOT NULL,
                cover_seed INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE loans (
                loan_id TEXT PRIMARY KEY,
                copy_id TEXT NOT NULL,
                holder_id TEXT NOT NULL,
                due_date TEXT NOT NULL,
                transfer_count INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL,
                borrowed_at TEXT NOT NULL,
                initial_librarian_name TEXT NOT NULL
            )
            """.trimIndent()
        )

        // 6 bảng của phân hệ theo Phụ lục A.4
        db.execSQL(
            """
            CREATE TABLE transfer_requests (
                request_id TEXT PRIMARY KEY,
                loan_id TEXT NOT NULL,
                sender_id TEXT NOT NULL,
                receiver_id TEXT NOT NULL,
                status TEXT NOT NULL CHECK (status IN ('PENDING','COMPLETED','REJECTED','EXPIRED','CANCELLED')),
                created_at TEXT NOT NULL,
                expires_at TEXT NOT NULL,
                version INTEGER NOT NULL DEFAULT 0,
                reject_reason TEXT,
                CHECK (sender_id <> receiver_id)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX ix_transfer_requests_loan ON transfer_requests(loan_id)")
        db.execSQL(
            "CREATE UNIQUE INDEX ux_one_pending_per_loan ON transfer_requests(loan_id) WHERE status = 'PENDING'"
        )

        db.execSQL(
            """
            CREATE TABLE condition_evidences (
                evidence_id TEXT PRIMARY KEY,
                request_id TEXT NOT NULL,
                image_url TEXT NOT NULL,
                checklist_json TEXT NOT NULL,
                captured_at TEXT NOT NULL,
                FOREIGN KEY(request_id) REFERENCES transfer_requests(request_id)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE transfer_confirmations (
                confirmation_id TEXT PRIMARY KEY,
                request_id TEXT NOT NULL UNIQUE,
                receiver_id TEXT NOT NULL,
                accepted INTEGER NOT NULL,
                reject_reason TEXT,
                consent_version TEXT,
                confirmed_at TEXT NOT NULL,
                FOREIGN KEY(request_id) REFERENCES transfer_requests(request_id)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE transfer_records (
                record_id TEXT PRIMARY KEY,
                request_id TEXT NOT NULL UNIQUE,
                loan_id TEXT NOT NULL,
                old_holder_id TEXT NOT NULL,
                new_holder_id TEXT NOT NULL,
                effective_at TEXT NOT NULL,
                FOREIGN KEY(request_id) REFERENCES transfer_requests(request_id)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE transfer_policies (
                policy_id INTEGER PRIMARY KEY,
                max_transfer_count INTEGER NOT NULL DEFAULT 2 CHECK (max_transfer_count >= 1),
                timeout_minutes INTEGER NOT NULL DEFAULT 1440 CHECK (timeout_minutes > 0),
                updated_by TEXT,
                updated_at TEXT
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE policy_audit_logs (
                log_id TEXT PRIMARY KEY,
                max_transfer_count INTEGER NOT NULL,
                timeout_minutes INTEGER NOT NULL,
                updated_by TEXT NOT NULL,
                updated_at TEXT NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE notification_outbox (
                event_id TEXT PRIMARY KEY,
                request_id TEXT NOT NULL,
                recipient_id TEXT NOT NULL,
                event_type TEXT NOT NULL,
                title TEXT NOT NULL,
                message TEXT NOT NULL,
                status TEXT NOT NULL,
                retry_count INTEGER NOT NULL DEFAULT 0,
                next_retry_at TEXT,
                created_at TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun seedInitialData(db: SQLiteDatabase) {
        val now = LocalDateTime.now()
        val today = now.toLocalDate()

        // 1. Students (khớp H4.18 & H4.19)
        insertStudent(db, "20224001", "Nguyễn Minh An", CardStatus.ACTIVE, 5, 5, "Trường CNTT & TT (SOICT)")
        insertStudent(db, "20235002", "Nguyễn Văn Bình", CardStatus.ACTIVE, 1, 5, "Trường Điện - Điện tử (SEEE)")
        insertStudent(db, "20236110", "Lê Thu Hà", CardStatus.ACTIVE, 2, 5, "Trường Cơ khí (SME)")
        insertStudent(db, "20224999", "Phạm Hoàng Nam", CardStatus.LOCKED, 1, 5, "Trường Hóa & KH Sự sống")
        insertStudent(db, "20215678", "Trần Quốc Bảo", CardStatus.ACTIVE, 5, 5, "Viện Toán ứng dụng & Tin học")

        // Lưu ý: Để SV A (20224001) còn nhận được sách trong Demo (ví dụ nhận Đại số tuyến tính từ SV C),
        // nâng max_loan_limit của 20224001 lên 8 cuốn (hoặc đặt active_loan_count = 5 / 8).
        db.execSQL("UPDATE students SET max_loan_limit = 8 WHERE student_id = '20224001'")

        // 2. Book Copies (khớp Wireframe H4.18 & H4.19)
        insertBookCopy(db, "GT.0123-05", "Giải tích 1", "GS. Nguyễn Đình Trí", "MI1111", ReservationStatus.NONE, 0)
        insertBookCopy(db, "VL.0204-01", "Vật lý đại cương 2", "PGS. Lương Duyên Bình", "PH1120", ReservationStatus.NONE, 1)
        insertBookCopy(db, "IT.3180-02", "Nhập môn CNPM", "TS. Nguyễn Thanh Bình", "IT3180", ReservationStatus.RESERVED, 2)
        insertBookCopy(db, "IT.3011-04", "Cấu trúc dữ liệu & GT", "PGS. Đỗ Xuân Lôi", "IT3011", ReservationStatus.NONE, 3)
        insertBookCopy(db, "MI.1130-03", "Toán rời rạc", "PGS. Nguyễn Đức Nghĩa", "MI1130", ReservationStatus.NONE, 4)
        insertBookCopy(db, "MI.1140-08", "Đại số tuyến tính", "TS. Bùi Xuân Diệu", "MI1140", ReservationStatus.NONE, 5)
        insertBookCopy(db, "GT.0123-01", "Giải tích 1", "GS. Nguyễn Đình Trí", "MI1111", ReservationStatus.NONE, 0)
        insertBookCopy(db, "IT.1110-09", "Kỹ thuật lập trình", "TS. Lê Tấn Hùng", "IT1110", ReservationStatus.NONE, 2)

        // 3. Active Loans cho SV A (20224001) - khớp 4 thẻ đầu của UI-01 trong Hình 4.18 + 1 thẻ quá hạn
        insertLoan(db, "L501", "GT.0123-05", "20224001", today.plusDays(33), 0, LoanStatus.ACTIVE, now.minusDays(20))
        insertLoan(db, "L502", "VL.0204-01", "20224001", today.plusDays(7), 2, LoanStatus.ACTIVE, now.minusDays(45))
        insertLoan(db, "L503", "IT.3180-02", "20224001", today.plusDays(20), 0, LoanStatus.ACTIVE, now.minusDays(15))
        insertLoan(db, "L504", "IT.3011-04", "20224001", today.plusDays(28), 1, LoanStatus.ACTIVE, now.minusDays(30))
        insertLoan(db, "L505", "MI.1130-03", "20224001", today.minusDays(2), 0, LoanStatus.ACTIVE, now.minusDays(65))

        // Active Loans cho SV B & SV C
        insertLoan(db, "L601", "IT.1110-09", "20235002", today.plusDays(21), 0, LoanStatus.ACTIVE, now.minusDays(10))
        insertLoan(db, "L602", "MI.1140-08", "20236110", today.plusDays(25), 0, LoanStatus.ACTIVE, now.minusDays(12))
        // Loan GT.0123-01 khớp Timeline Thủ thư trong Hình 4.19 (đã chuyển 2/2 lần: 20224001 -> 20235002 -> 20236110)
        insertLoan(db, "L500", "GT.0123-01", "20236110", today.plusDays(33), 2, LoanStatus.ACTIVE, now.minusDays(95))

        // 4. Transfer Policy mặc định (2 lần, 1440 phút = 24h)
        db.insert(
            "transfer_policies",
            null,
            ContentValues().apply {
                put("policy_id", 1)
                put("max_transfer_count", 2)
                put("timeout_minutes", 1440)
                put("updated_by", "Trần Thị C")
                put("updated_at", now.minusDays(12).toString())
            }
        )
        db.insert(
            "policy_audit_logs",
            null,
            ContentValues().apply {
                put("log_id", "POL-INIT-001")
                put("max_transfer_count", 2)
                put("timeout_minutes", 1440)
                put("updated_by", "Trần Thị C")
                put("updated_at", now.minusDays(12).toString())
            }
        )

        // 5. Tạo ảnh mẫu cho các giao dịch lịch sử + giao dịch PENDING gửi tới SV A
        val imgFront1 = evidenceStorage.createSampleEvidencePhoto("Đại số tuyến tính", "MI.1140-08", "Ảnh 1: Bìa trước", now.minusMinutes(18))
        val imgInside1 = evidenceStorage.createSampleEvidencePhoto("Đại số tuyến tính", "MI.1140-08", "Ảnh 2: Gáy & trang", now.minusMinutes(18))

        val imgCsdl = evidenceStorage.createSampleEvidencePhoto("Cấu trúc dữ liệu & GT", "IT.3011-04", "Ảnh 1: Bìa sách", now.minusDays(6))
        val imgGt1 = evidenceStorage.createSampleEvidencePhoto("Giải tích 1", "GT.0123-01", "Ảnh 1: Bìa trước", now.minusDays(38))
        val imgGt2 = evidenceStorage.createSampleEvidencePhoto("Giải tích 1", "GT.0123-01", "Ảnh 2: Trang trong", now.minusDays(6))

        // Yêu cầu PENDING từ SV C (20236110) -> SV A (20224001) cho cuốn Đại số tuyến tính (để SV A trải nghiệm ngay UI-03!)
        insertTransferHistorySample(
            db = db,
            requestId = "TR-DEMO-PENDING-01",
            loanId = "L602",
            senderId = "20236110",
            receiverId = "20224001",
            status = TransferStatus.PENDING,
            createdAt = now.minusMinutes(18),
            expiresAt = now.plusHours(23).plusMinutes(42),
            imageUrls = listOf(imgFront1, imgInside1),
            checklistJson = "[\"Bìa nguyên vẹn\",\"Không rách / mất trang\"]"
        )
        insertOutboxRow(
            db = db,
            eventId = "EVT-DEMO-001",
            requestId = "TR-DEMO-PENDING-01",
            recipientId = "20224001",
            eventType = TransferEventType.TransferCreated,
            title = "Yêu cầu nhận sách mới: Đại số tuyến tính",
            message = "Lê Thu Hà (20236110) muốn chuyển quyền mượn 'Đại số tuyến tính (MI.1140-08)' cho bạn. Bấm để kiểm tra ảnh và xác nhận.",
            status = OutboxStatus.SENT,
            createdAt = now.minusMinutes(18)
        )

        // Giao dịch COMPLETED khớp H4.18 UI-04 (REC-20261207-0019) cho Cấu trúc dữ liệu & GT
        insertTransferHistorySample(
            db = db,
            requestId = "TR-20261207-0019",
            loanId = "L504",
            senderId = "20215678",
            receiverId = "20224001",
            status = TransferStatus.COMPLETED,
            createdAt = now.minusDays(6).minusHours(1),
            expiresAt = now.minusDays(5).minusHours(1),
            imageUrls = listOf(imgCsdl),
            checklistJson = "[\"Bìa nguyên vẹn\",\"Không rách / mất trang\"]",
            accepted = true,
            confirmedAt = now.minusDays(6),
            recordId = "REC-20261207-0019"
        )

        // 2 giao dịch COMPLETED trên GT.0123-01 khớp Timeline Thủ thư trong Hình 4.19
        insertTransferHistorySample(
            db = db,
            requestId = "TR-20261105-0007",
            loanId = "L500",
            senderId = "20224001",
            receiverId = "20235002",
            status = TransferStatus.COMPLETED,
            createdAt = now.minusDays(38).minusHours(2),
            expiresAt = now.minusDays(37),
            imageUrls = listOf(imgGt1, imgGt2),
            checklistJson = "[\"Bìa nguyên vẹn\",\"Không rách / mất trang\"]",
            accepted = true,
            confirmedAt = now.minusDays(38),
            recordId = "REC-20261105-0007"
        )
        insertTransferHistorySample(
            db = db,
            requestId = "TR-20261207-0021",
            loanId = "L500",
            senderId = "20235002",
            receiverId = "20236110",
            status = TransferStatus.COMPLETED,
            createdAt = now.minusDays(6).minusHours(3),
            expiresAt = now.minusDays(5),
            imageUrls = listOf(imgGt1, imgGt2),
            checklistJson = "[\"Bìa nguyên vẹn\",\"Không rách / mất trang\"]",
            accepted = true,
            confirmedAt = now.minusDays(6),
            recordId = "REC-20261207-0021"
        )

        // Mẫu REJECTED, EXPIRED, CANCELLED để UI-04 hiển thị đầy đủ các trạng thái như Hình 4.18
        insertTransferHistorySample(
            db = db,
            requestId = "TR-DEMO-REJECTED",
            loanId = "L502",
            senderId = "20224001",
            receiverId = "20235002",
            status = TransferStatus.REJECTED,
            createdAt = now.minusDays(14),
            expiresAt = now.minusDays(13),
            imageUrls = listOf(imgGt1),
            checklistJson = "[\"Bìa nguyên vẹn\"]",
            accepted = false,
            rejectReason = "Bìa rách khác ảnh",
            confirmedAt = now.minusDays(14).plusHours(2)
        )
        insertTransferHistorySample(
            db = db,
            requestId = "TR-DEMO-EXPIRED",
            loanId = "L505",
            senderId = "20224001",
            receiverId = "20236110",
            status = TransferStatus.EXPIRED,
            createdAt = now.minusDays(10),
            expiresAt = now.minusDays(9),
            imageUrls = listOf(imgGt1),
            checklistJson = "[\"Bìa nguyên vẹn\"]"
        )
        insertTransferHistorySample(
            db = db,
            requestId = "TR-DEMO-CANCELLED",
            loanId = "L601",
            senderId = "20235002",
            receiverId = "20224001",
            status = TransferStatus.CANCELLED,
            createdAt = now.minusDays(8),
            expiresAt = now.minusDays(7),
            imageUrls = listOf(imgCsdl),
            checklistJson = "[\"Bìa nguyên vẹn\",\"Không rách / mất trang\"]"
        )
    }

    private fun insertStudent(
        db: SQLiteDatabase,
        id: String,
        name: String,
        status: CardStatus,
        loanCount: Int,
        maxLimit: Int,
        faculty: String
    ) {
        db.insert(
            "students",
            null,
            ContentValues().apply {
                put("student_id", id)
                put("full_name", name)
                put("card_status", status.name)
                put("active_loan_count", loanCount)
                put("max_loan_limit", maxLimit)
                put("qr_token", "HUST-QR:$id")
                put("faculty", faculty)
            }
        )
    }

    private fun insertBookCopy(
        db: SQLiteDatabase,
        copyId: String,
        title: String,
        author: String,
        courseCode: String,
        reservationStatus: ReservationStatus,
        coverSeed: Int
    ) {
        db.insert(
            "book_copies",
            null,
            ContentValues().apply {
                put("copy_id", copyId)
                put("title", title)
                put("author", author)
                put("course_code", courseCode)
                put("reservation_status", reservationStatus.name)
                put("cover_seed", coverSeed)
            }
        )
    }

    private fun insertLoan(
        db: SQLiteDatabase,
        loanId: String,
        copyId: String,
        holderId: String,
        dueDate: LocalDate,
        transferCount: Int,
        status: LoanStatus,
        borrowedAt: LocalDateTime
    ) {
        db.insert(
            "loans",
            null,
            ContentValues().apply {
                put("loan_id", loanId)
                put("copy_id", copyId)
                put("holder_id", holderId)
                put("due_date", dueDate.toString())
                put("transfer_count", transferCount)
                put("status", status.name)
                put("borrowed_at", borrowedAt.toString())
                put("initial_librarian_name", "Trần Thị C")
            }
        )
    }

    private fun insertTransferHistorySample(
        db: SQLiteDatabase,
        requestId: String,
        loanId: String,
        senderId: String,
        receiverId: String,
        status: TransferStatus,
        createdAt: LocalDateTime,
        expiresAt: LocalDateTime,
        imageUrls: List<String>,
        checklistJson: String,
        accepted: Boolean? = null,
        rejectReason: String? = null,
        confirmedAt: LocalDateTime? = null,
        recordId: String? = null
    ) {
        db.insert(
            "transfer_requests",
            null,
            ContentValues().apply {
                put("request_id", requestId)
                put("loan_id", loanId)
                put("sender_id", senderId)
                put("receiver_id", receiverId)
                put("status", status.name)
                put("created_at", createdAt.toString())
                put("expires_at", expiresAt.toString())
                put("version", if (status == TransferStatus.PENDING) 0 else 1)
                put("reject_reason", rejectReason)
            }
        )
        imageUrls.forEachIndexed { idx, img ->
            db.insert(
                "condition_evidences",
                null,
                ContentValues().apply {
                    put("evidence_id", "EV-${requestId.takeLast(6)}-${idx + 1}")
                    put("request_id", requestId)
                    put("image_url", img)
                    put("checklist_json", checklistJson)
                    put("captured_at", createdAt.toString())
                }
            )
        }
        if (accepted != null && confirmedAt != null) {
            db.insert(
                "transfer_confirmations",
                null,
                ContentValues().apply {
                    put("confirmation_id", "CNF-${requestId.takeLast(6)}")
                    put("request_id", requestId)
                    put("receiver_id", receiverId)
                    put("accepted", if (accepted) 1 else 0)
                    put("reject_reason", rejectReason)
                    put("consent_version", if (accepted) "v1.2" else null)
                    put("confirmed_at", confirmedAt.toString())
                }
            )
        }
        if (recordId != null && confirmedAt != null) {
            db.insert(
                "transfer_records",
                null,
                ContentValues().apply {
                    put("record_id", recordId)
                    put("request_id", requestId)
                    put("loan_id", loanId)
                    put("old_holder_id", senderId)
                    put("new_holder_id", receiverId)
                    put("effective_at", confirmedAt.toString())
                }
            )
        }
    }

    private fun insertOutboxRow(
        db: SQLiteDatabase,
        eventId: String,
        requestId: String,
        recipientId: String,
        eventType: TransferEventType,
        title: String,
        message: String,
        status: OutboxStatus,
        createdAt: LocalDateTime
    ) {
        db.insert(
            "notification_outbox",
            null,
            ContentValues().apply {
                put("event_id", eventId)
                put("request_id", requestId)
                put("recipient_id", recipientId)
                put("event_type", eventType.name)
                put("title", title)
                put("message", message)
                put("status", status.name)
                put("retry_count", 0)
                put("created_at", createdAt.toString())
            }
        )
    }

    companion object {
        private const val DB_NAME = "tqb_book_transfer.db"
        private const val DB_VERSION = 1
    }
}
