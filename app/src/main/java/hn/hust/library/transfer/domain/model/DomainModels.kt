package hn.hust.library.transfer.domain.model

import java.time.LocalDate
import java.time.LocalDateTime

data class Principal(
    val userId: String,
    val fullName: String,
    val role: UserRole,
    val token: String
)

data class Student(
    val studentId: String,
    val fullName: String,
    val cardStatus: CardStatus,
    val activeLoanCount: Int,
    val maxLoanLimit: Int = 5,
    val qrToken: String = "HUST-QR:$studentId",
    val faculty: String = "Trường CNTT & TT (SOICT)"
)

data class BookCopy(
    val copyId: String,
    val title: String,
    val author: String,
    val courseCode: String,
    val reservationStatus: ReservationStatus,
    val coverSeed: Int = 0
)

data class Loan(
    val loanId: String,
    val copyId: String,
    val holderId: String,
    val dueDate: LocalDate,
    val transferCount: Int,
    val status: LoanStatus,
    val borrowedAt: LocalDateTime,
    val initialLibrarianName: String = "Trần Thị C"
) {
    /**
     * Bảo đảm bất biến khi đổi người giữ và cập nhật hạn trả/số lần chuyển (Bảng 4.13).
     */
    fun transferTo(receiverId: String, newDueDate: LocalDate): Loan {
        require(status == LoanStatus.ACTIVE) { "Khoản mượn không ở trạng thái ACTIVE." }
        require(receiverId.isNotBlank() && receiverId != holderId) { "Người nhận không hợp lệ." }
        return copy(
            holderId = receiverId,
            dueDate = newDueDate,
            transferCount = transferCount + 1
        )
    }
}

data class ConditionEvidence(
    val evidenceId: String,
    val requestId: String,
    val imageRef: String,
    val checklist: List<String>,
    val capturedAt: LocalDateTime
)

data class TransferConfirmation(
    val confirmationId: String,
    val requestId: String,
    val receiverId: String,
    val accepted: Boolean,
    val rejectReason: String?,
    val consentVersion: String?,
    val confirmedAt: LocalDateTime
)

data class TransferRecord(
    val recordId: String,
    val requestId: String,
    val loanId: String,
    val oldHolderId: String,
    val newHolderId: String,
    val effectiveAt: LocalDateTime
)

data class TransferPolicy(
    val policyId: Int = 1,
    val maxTransferCount: Int = 2,
    val timeoutMinutes: Int = 1440,
    val updatedBy: String? = null,
    val updatedAt: LocalDateTime? = null
) {
    fun allows(loan: Loan): Boolean = loan.transferCount < maxTransferCount
}

data class TransferRequest(
    val requestId: String,
    val loanId: String,
    val senderId: String,
    val receiverId: String,
    val status: TransferStatus,
    val createdAt: LocalDateTime,
    val expiresAt: LocalDateTime,
    val version: Int = 0,
    val evidences: List<ConditionEvidence> = emptyList(),
    val confirmation: TransferConfirmation? = null,
    val record: TransferRecord? = null,
    val rejectReason: String? = null
) {
    fun accept(
        confirmation: TransferConfirmation,
        recordId: String,
        now: LocalDateTime
    ): Pair<TransferRequest, TransferRecord> {
        check(status == TransferStatus.PENDING) { "Yêu cầu không ở trạng thái PENDING." }
        check(confirmation.accepted && confirmation.receiverId == receiverId) {
            "Xác nhận không hợp lệ từ người nhận."
        }
        check(!now.isAfter(expiresAt)) { "Yêu cầu đã quá thời hạn xác nhận." }

        val newRecord = TransferRecord(
            recordId = recordId,
            requestId = requestId,
            loanId = loanId,
            oldHolderId = senderId,
            newHolderId = receiverId,
            effectiveAt = now
        )
        val updated = copy(
            status = TransferStatus.COMPLETED,
            confirmation = confirmation,
            record = newRecord,
            version = version + 1
        )
        return updated to newRecord
    }

    fun reject(confirmation: TransferConfirmation): TransferRequest {
        check(status == TransferStatus.PENDING) { "Yêu cầu không ở trạng thái PENDING." }
        check(!confirmation.accepted && confirmation.receiverId == receiverId) {
            "Từ chối không hợp lệ từ người nhận."
        }
        return copy(
            status = TransferStatus.REJECTED,
            confirmation = confirmation,
            rejectReason = confirmation.rejectReason?.takeIf { it.isNotBlank() } ?: "Không nêu lý do",
            version = version + 1
        )
    }

    fun cancel(actorId: String): TransferRequest {
        check(status == TransferStatus.PENDING) { "Yêu cầu không ở trạng thái PENDING." }
        check(actorId == senderId) { "Chỉ người gửi mới có quyền hủy yêu cầu." }
        return copy(
            status = TransferStatus.CANCELLED,
            version = version + 1
        )
    }

    fun expire(now: LocalDateTime): TransferRequest {
        check(status == TransferStatus.PENDING) { "Yêu cầu không ở trạng thái PENDING." }
        check(now.isAfter(expiresAt)) { "Yêu cầu chưa quá thời hạn xác nhận." }
        return copy(
            status = TransferStatus.EXPIRED,
            version = version + 1
        )
    }
}

data class OutboxNotification(
    val eventId: String,
    val requestId: String,
    val recipientId: String,
    val eventType: TransferEventType,
    val title: String,
    val message: String,
    val status: OutboxStatus,
    val retryCount: Int = 0,
    val nextRetryAt: LocalDateTime? = null,
    val createdAt: LocalDateTime
)

data class PolicyAuditLog(
    val logId: String,
    val maxTransferCount: Int,
    val timeoutMinutes: Int,
    val updatedBy: String,
    val updatedAt: LocalDateTime
)
