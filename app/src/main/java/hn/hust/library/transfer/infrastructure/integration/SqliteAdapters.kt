package hn.hust.library.transfer.infrastructure.integration

import android.content.ContentValues
import android.database.Cursor
import hn.hust.library.transfer.application.port.AuthPort
import hn.hust.library.transfer.application.port.CirculationGateway
import hn.hust.library.transfer.application.port.StudentLookup
import hn.hust.library.transfer.application.port.UpdateResult
import hn.hust.library.transfer.domain.model.BookCopy
import hn.hust.library.transfer.domain.model.CardStatus
import hn.hust.library.transfer.domain.model.Loan
import hn.hust.library.transfer.domain.model.LoanStatus
import hn.hust.library.transfer.domain.model.Principal
import hn.hust.library.transfer.domain.model.ReservationStatus
import hn.hust.library.transfer.domain.model.Student
import hn.hust.library.transfer.domain.model.UserRole
import hn.hust.library.transfer.infrastructure.persistence.TqbDatabaseHelper
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Mô phỏng chế độ sự cố hệ thống lõi & kênh ngoài phục vụ demo kịch bản Chương 6 (TC11, TC12, TC13).
 */
class FaultSimulationFlags {
    @Volatile
    var simulateCoreDbUnavailable: Boolean = false

    @Volatile
    var simulateNotificationError: Boolean = false
}

class SqliteCirculationAdapter(
    private val dbHelper: TqbDatabaseHelper,
    private val faultFlags: FaultSimulationFlags
) : CirculationGateway {

    override fun findLoan(loanId: String): Loan? {
        val db = dbHelper.readableDatabase
        db.rawQuery(
            "SELECT loan_id, copy_id, holder_id, due_date, transfer_count, status, borrowed_at, initial_librarian_name FROM loans WHERE loan_id = ?",
            arrayOf(loanId)
        ).use { c ->
            return if (c.moveToFirst()) mapLoan(c) else null
        }
    }

    override fun findBookCopy(copyId: String): BookCopy? {
        val db = dbHelper.readableDatabase
        db.rawQuery(
            "SELECT copy_id, title, author, course_code, reservation_status, cover_seed FROM book_copies WHERE copy_id = ?",
            arrayOf(copyId)
        ).use { c ->
            return if (c.moveToFirst()) mapBookCopy(c) else null
        }
    }

    override fun findActiveLoansByHolder(studentId: String): List<Loan> {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<Loan>()
        db.rawQuery(
            "SELECT loan_id, copy_id, holder_id, due_date, transfer_count, status, borrowed_at, initial_librarian_name FROM loans WHERE holder_id = ? AND status = 'ACTIVE' ORDER BY due_date ASC",
            arrayOf(studentId)
        ).use { c ->
            while (c.moveToNext()) list += mapLoan(c)
        }
        return list
    }

    override fun findLoansByCopyId(copyId: String): List<Loan> {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<Loan>()
        db.rawQuery(
            "SELECT loan_id, copy_id, holder_id, due_date, transfer_count, status, borrowed_at, initial_librarian_name FROM loans WHERE copy_id = ? ORDER BY borrowed_at ASC",
            arrayOf(copyId)
        ).use { c ->
            while (c.moveToNext()) list += mapLoan(c)
        }
        return list
    }

    override fun searchCopies(query: String): List<BookCopy> {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<BookCopy>()
        val clean = query.trim()
        val sql = if (clean.isEmpty()) {
            "SELECT copy_id, title, author, course_code, reservation_status, cover_seed FROM book_copies ORDER BY copy_id ASC"
        } else {
            "SELECT copy_id, title, author, course_code, reservation_status, cover_seed FROM book_copies WHERE LOWER(copy_id) LIKE ? OR LOWER(title) LIKE ? OR LOWER(course_code) LIKE ? ORDER BY copy_id ASC"
        }
        val args = if (clean.isEmpty()) null else {
            val pattern = "%${clean.lowercase()}%"
            arrayOf(pattern, pattern, pattern)
        }
        db.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) list += mapBookCopy(c)
        }
        return list
    }

    /**
     * Thực hiện Compare-and-Set nguyên tử tại CSDL lưu thông lõi:
     * đổi holder_id, cập nhật due_date, tăng transfer_count và cập nhật active_loan_count của 2 sinh viên.
     */
    override fun atomicReassign(
        loanId: String,
        oldHolderId: String,
        newHolderId: String,
        newDueDate: LocalDate
    ): UpdateResult {
        if (faultFlags.simulateCoreDbUnavailable) {
            return UpdateResult(
                success = false,
                unavailable = true,
                message = "Mô phỏng sự cố NFR2 (TC11): Không kết nối được Core Circulation DB."
            )
        }

        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val currentLoan = findLoan(loanId)
                ?: return UpdateResult(success = false, conflict = true, message = "Không tìm thấy khoản mượn.")
            if (currentLoan.holderId != oldHolderId || currentLoan.status != LoanStatus.ACTIVE) {
                return UpdateResult(
                    success = false,
                    conflict = true,
                    message = "Người giữ sách hiện tại không khớp (Compare-and-Set thất bại)."
                )
            }

            val updated = db.update(
                "loans",
                ContentValues().apply {
                    put("holder_id", newHolderId)
                    put("due_date", newDueDate.toString())
                    put("transfer_count", currentLoan.transferCount + 1)
                },
                "loan_id = ? AND holder_id = ? AND status = 'ACTIVE'",
                arrayOf(loanId, oldHolderId)
            )
            if (updated == 0) {
                return UpdateResult(
                    success = false,
                    conflict = true,
                    message = "Khoản mượn vừa bị thay đổi bởi giao dịch đồng thời khác."
                )
            }

            db.execSQL(
                "UPDATE students SET active_loan_count = MAX(0, active_loan_count - 1) WHERE student_id = ?",
                arrayOf(oldHolderId)
            )
            db.execSQL(
                "UPDATE students SET active_loan_count = active_loan_count + 1 WHERE student_id = ?",
                arrayOf(newHolderId)
            )

            db.setTransactionSuccessful()
            return UpdateResult(success = true)
        } finally {
            db.endTransaction()
        }
    }

    private fun mapLoan(c: Cursor) = Loan(
        loanId = c.getString(0),
        copyId = c.getString(1),
        holderId = c.getString(2),
        dueDate = LocalDate.parse(c.getString(3)),
        transferCount = c.getInt(4),
        status = LoanStatus.valueOf(c.getString(5)),
        borrowedAt = LocalDateTime.parse(c.getString(6)),
        initialLibrarianName = c.getString(7)
    )

    private fun mapBookCopy(c: Cursor) = BookCopy(
        copyId = c.getString(0),
        title = c.getString(1),
        author = c.getString(2),
        courseCode = c.getString(3),
        reservationStatus = ReservationStatus.valueOf(c.getString(4)),
        coverSeed = c.getInt(5)
    )
}

class SqliteStudentLookup(
    private val dbHelper: TqbDatabaseHelper
) : StudentLookup {

    override fun findStudent(studentId: String): Student? {
        val db = dbHelper.readableDatabase
        db.rawQuery(
            "SELECT student_id, full_name, card_status, active_loan_count, max_loan_limit, qr_token, faculty FROM students WHERE student_id = ?",
            arrayOf(studentId.trim())
        ).use { c ->
            return if (c.moveToFirst()) mapStudent(c) else null
        }
    }

    override fun findStudentByQr(qrToken: String): Student? {
        val clean = qrToken.trim()
        val db = dbHelper.readableDatabase
        db.rawQuery(
            "SELECT student_id, full_name, card_status, active_loan_count, max_loan_limit, qr_token, faculty FROM students WHERE qr_token = ? OR student_id = ?",
            arrayOf(clean, clean.removePrefix("HUST-QR:"))
        ).use { c ->
            return if (c.moveToFirst()) mapStudent(c) else null
        }
    }

    override fun listAllStudents(): List<Student> {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<Student>()
        db.rawQuery(
            "SELECT student_id, full_name, card_status, active_loan_count, max_loan_limit, qr_token, faculty FROM students ORDER BY student_id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) list += mapStudent(c)
        }
        return list
    }

    fun setCardStatus(studentId: String, status: CardStatus) {
        dbHelper.writableDatabase.update(
            "students",
            ContentValues().apply { put("card_status", status.name) },
            "student_id = ?",
            arrayOf(studentId)
        )
    }

    private fun mapStudent(c: Cursor) = Student(
        studentId = c.getString(0),
        fullName = c.getString(1),
        cardStatus = CardStatus.valueOf(c.getString(2)),
        activeLoanCount = c.getInt(3),
        maxLoanLimit = c.getInt(4),
        qrToken = c.getString(5),
        faculty = c.getString(6)
    )
}

class SsoIdentityAdapter(
    private val studentLookup: StudentLookup
) : AuthPort {

    companion object {
        const val LIBRARIAN_ID = "LIB-001"
        const val LIBRARIAN_NAME = "Trần Thị C"
        const val EXPIRED_TOKEN = "SSO-EXPIRED"

        fun tokenForStudent(studentId: String) = "SSO-STUDENT-$studentId"
        fun tokenForLibrarian(staffId: String = LIBRARIAN_ID) = "SSO-LIBRARIAN-$staffId"
    }

    override fun authenticate(token: String): Principal? {
        if (token.isBlank() || token == EXPIRED_TOKEN) return null
        if (token.startsWith("SSO-STUDENT-")) {
            val mssv = token.removePrefix("SSO-STUDENT-")
            val student = studentLookup.findStudent(mssv) ?: return null
            return Principal(
                userId = student.studentId,
                fullName = student.fullName,
                role = UserRole.STUDENT,
                token = token
            )
        }
        if (token.startsWith("SSO-LIBRARIAN-")) {
            val staffId = token.removePrefix("SSO-LIBRARIAN-")
            return Principal(
                userId = staffId,
                fullName = LIBRARIAN_NAME,
                role = UserRole.LIBRARIAN,
                token = token
            )
        }
        return null
    }

    override fun hasRole(principal: Principal, role: UserRole): Boolean =
        principal.role == role
}
