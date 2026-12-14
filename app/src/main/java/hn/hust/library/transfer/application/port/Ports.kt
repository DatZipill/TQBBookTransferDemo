package hn.hust.library.transfer.application.port

import hn.hust.library.transfer.domain.model.BookCopy
import hn.hust.library.transfer.domain.model.Loan
import hn.hust.library.transfer.domain.model.OutboxNotification
import hn.hust.library.transfer.domain.model.PolicyAuditLog
import hn.hust.library.transfer.domain.model.Principal
import hn.hust.library.transfer.domain.model.Student
import hn.hust.library.transfer.domain.model.TransferPolicy
import hn.hust.library.transfer.domain.model.TransferRecord
import hn.hust.library.transfer.domain.model.TransferRequest
import hn.hust.library.transfer.domain.model.UserRole
import java.time.LocalDate
import java.time.LocalDateTime

data class SaveResult(
    val success: Boolean,
    val conflict: Boolean = false,
    val message: String = ""
)

data class UpdateResult(
    val success: Boolean,
    val conflict: Boolean = false,
    val unavailable: Boolean = false,
    val message: String = ""
)

data class EvidenceUploadItem(
    val sourceUriOrPath: String,
    val checklist: List<String>
)

/**
 * Port 1: Lưu trữ & truy vấn TransferRequest, Policy và TransferRecord.
 */
interface TransferRepository {
    fun saveNewTransfer(
        request: TransferRequest,
        outboxEvents: List<OutboxNotification>
    ): SaveResult

    fun saveTransition(
        request: TransferRequest,
        outboxEvents: List<OutboxNotification>
    ): SaveResult

    fun findById(requestId: String): TransferRequest?
    fun hasPendingForLoan(loanId: String): Boolean
    fun findAllPending(): List<TransferRequest>
    fun findForStudent(studentId: String): List<TransferRequest>
    fun findRecordsForCopyOrLoan(loanIds: List<String>): List<TransferRecord>
    fun findRequestsByLoanIds(loanIds: List<String>): List<TransferRequest>
    fun findPolicy(): TransferPolicy
    fun savePolicy(policy: TransferPolicy, auditLog: PolicyAuditLog)
    fun findPolicyLogs(): List<PolicyAuditLog>
}

/**
 * Port 2: Kết nối duy nhất tới CSDL lưu thông lõi (Core Circulation DB).
 */
interface CirculationGateway {
    fun findLoan(loanId: String): Loan?
    fun findBookCopy(copyId: String): BookCopy?
    fun findActiveLoansByHolder(studentId: String): List<Loan>
    fun findLoansByCopyId(copyId: String): List<Loan>
    fun searchCopies(query: String): List<BookCopy>
    fun atomicReassign(
        loanId: String,
        oldHolderId: String,
        newHolderId: String,
        newDueDate: LocalDate
    ): UpdateResult
}

/**
 * Port 3: Tra cứu thông tin sinh viên theo MSSV hoặc mã QR.
 */
interface StudentLookup {
    fun findStudent(studentId: String): Student?
    fun findStudentByQr(qrToken: String): Student?
    fun listAllStudents(): List<Student>
}

/**
 * Port 4: Lưu trữ ảnh hiện trạng sách tách biệt khỏi DB quan hệ (Evidence Object Store).
 */
interface EvidenceStorage {
    fun store(requestId: String, items: List<EvidenceUploadItem>, capturedAt: LocalDateTime): List<String>
}

/**
 * Port 5: Hàng đợi Transactional Outbox và xử lý thông báo.
 */
interface NotificationPort {
    fun enqueue(event: OutboxNotification)
    fun fetchPending(): List<OutboxNotification>
    fun fetchForRecipient(recipientId: String): List<OutboxNotification>
    fun fetchAll(): List<OutboxNotification>
    fun markSent(eventId: String)
    fun scheduleRetry(eventId: String, nextRetryAt: LocalDateTime)
}

/**
 * Port 6: Xác thực phiên HUST SSO và phân quyền vai trò Student / Librarian.
 */
interface AuthPort {
    fun authenticate(token: String): Principal?
    fun hasRole(principal: Principal, role: UserRole): Boolean
}

interface TimeProvider {
    fun now(): LocalDateTime
    fun today(): LocalDate = now().toLocalDate()
}
