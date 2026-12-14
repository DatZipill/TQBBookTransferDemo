package hn.hust.library.transfer.application.eligibility

import hn.hust.library.transfer.application.port.TimeProvider
import hn.hust.library.transfer.application.port.TransferRepository
import hn.hust.library.transfer.domain.model.BookCopy
import hn.hust.library.transfer.domain.model.CardStatus
import hn.hust.library.transfer.domain.model.Loan
import hn.hust.library.transfer.domain.model.LoanStatus
import hn.hust.library.transfer.domain.model.PolicyAuditLog
import hn.hust.library.transfer.domain.model.ReservationStatus
import hn.hust.library.transfer.domain.model.Student
import hn.hust.library.transfer.domain.model.TransferPolicy
import java.time.LocalDate
import java.util.UUID

data class EligibilityViolation(
    val ruleCode: String,
    val message: String
)

data class CheckResult(
    val eligible: Boolean,
    val violations: List<EligibilityViolation> = emptyList(),
    val pendingExists: Boolean = false
) {
    val ruleCodes: List<String> get() = violations.map { it.ruleCode }.distinct()
    val summaryMessage: String
        get() = if (eligible) "Đủ điều kiện chuyển quyền"
        else violations.joinToString("\n") { "• [${it.ruleCode}] ${it.message}" }
}

/**
 * Tập trung kiểm tra quy tắc nghiệp vụ QT01 - QT04 (Bảng 4.13, Phụ lục A.3).
 */
class TransferEligibilityService {

    /**
     * Kiểm tra điều kiện sơ bộ hoặc đầy đủ của cuốn sách (QT01 - QT03) để hiển thị trên UI-01.
     */
    fun checkLoanEligibility(
        loan: Loan,
        copy: BookCopy,
        policy: TransferPolicy,
        hasPendingTransfer: Boolean,
        today: LocalDate
    ): CheckResult {
        val violations = mutableListOf<EligibilityViolation>()

        if (loan.status != LoanStatus.ACTIVE) {
            violations += EligibilityViolation("QT01", "Lượt mượn không còn hiệu lực.")
        }
        if (loan.dueDate.isBefore(today)) {
            violations += EligibilityViolation("QT01", "Sách đã quá hạn trả (${loan.dueDate}), phải mang về quầy xử lý.")
        }
        if (!policy.allows(loan)) {
            violations += EligibilityViolation(
                "QT02",
                "Đã chuyển ${loan.transferCount}/${policy.maxTransferCount} lần — vượt giới hạn, phải mang về quầy kiểm định."
            )
        }
        if (copy.reservationStatus == ReservationStatus.RESERVED) {
            violations += EligibilityViolation("QT03", "Sách đang có bạn đọc khác đặt trước, phải trả về thư viện.")
        }
        if (hasPendingTransfer) {
            violations += EligibilityViolation("QT01", "Cuốn sách đang có một yêu cầu chuyển ở trạng thái Chờ xác nhận.")
        }

        return CheckResult(
            eligible = violations.isEmpty(),
            violations = violations,
            pendingExists = hasPendingTransfer
        )
    }

    /**
     * Kiểm tra đầy đủ QT01 - QT04 giữa Sender, Loan, BookCopy và Receiver (Phụ lục A.3).
     */
    fun checkEligibility(
        loan: Loan,
        copy: BookCopy,
        sender: Student,
        receiver: Student,
        receiverActiveLoans: List<Loan>,
        policy: TransferPolicy,
        hasOtherPendingTransfer: Boolean,
        today: LocalDate
    ): CheckResult {
        val violations = mutableListOf<EligibilityViolation>()

        // QT01: điều kiện cuốn sách
        if (loan.holderId != sender.studentId || loan.status != LoanStatus.ACTIVE) {
            violations += EligibilityViolation("QT01", "Khoản mượn không thuộc người gửi hoặc đã trả.")
        }
        if (loan.dueDate.isBefore(today)) {
            violations += EligibilityViolation("QT01", "Sách đã quá hạn trả (${loan.dueDate}).")
        }

        // QT02: giới hạn số lần chuyển
        if (!policy.allows(loan)) {
            violations += EligibilityViolation(
                "QT02",
                "Đã đạt giới hạn chuyển trực tuyến (${loan.transferCount}/${policy.maxTransferCount} lần). Cần mang về quầy kiểm định."
            )
        }

        // QT03: không có đặt trước
        if (copy.reservationStatus == ReservationStatus.RESERVED) {
            violations += EligibilityViolation("QT03", "Sách đang có bạn đọc khác đặt trước.")
        }

        // QT04: điều kiện người nhận
        if (receiver.studentId == sender.studentId) {
            violations += EligibilityViolation("QT04", "Người nhận không được trùng với người gửi.")
        }
        if (receiver.cardStatus != CardStatus.ACTIVE) {
            violations += EligibilityViolation("QT04", "Thẻ thư viện của ${receiver.fullName} đang bị khóa.")
        }
        val receiverOverdue = receiverActiveLoans.any { it.status == LoanStatus.ACTIVE && it.dueDate.isBefore(today) }
        if (receiverOverdue) {
            violations += EligibilityViolation("QT04", "Người nhận đang có sách quá hạn chưa trả.")
        }
        if (receiver.activeLoanCount >= receiver.maxLoanLimit) {
            violations += EligibilityViolation(
                "QT04",
                "Người nhận đã đạt số cuốn mượn tối đa (${receiver.activeLoanCount}/${receiver.maxLoanLimit})."
            )
        }

        return CheckResult(
            eligible = violations.isEmpty() && !hasOtherPendingTransfer,
            violations = violations,
            pendingExists = hasOtherPendingTransfer
        )
    }
}

class PolicyAdministration(
    private val transferRepository: TransferRepository,
    private val timeProvider: TimeProvider
) {
    fun getCurrentPolicy(): TransferPolicy = transferRepository.findPolicy()

    fun getAuditLogs(): List<PolicyAuditLog> = transferRepository.findPolicyLogs()

    fun updatePolicy(
        maxTransferCount: Int,
        timeoutMinutes: Int,
        librarianName: String
    ): Result<TransferPolicy> {
        if (maxTransferCount < 1) {
            return Result.failure(IllegalArgumentException("Số lần chuyển tối đa phải >= 1."))
        }
        if (timeoutMinutes <= 0) {
            return Result.failure(IllegalArgumentException("Thời gian chờ xác nhận (phút) phải > 0."))
        }
        val now = timeProvider.now()
        val updated = TransferPolicy(
            policyId = 1,
            maxTransferCount = maxTransferCount,
            timeoutMinutes = timeoutMinutes,
            updatedBy = librarianName,
            updatedAt = now
        )
        val log = PolicyAuditLog(
            logId = "POL-${UUID.randomUUID().toString().take(8).uppercase()}",
            maxTransferCount = maxTransferCount,
            timeoutMinutes = timeoutMinutes,
            updatedBy = librarianName,
            updatedAt = now
        )
        transferRepository.savePolicy(updated, log)
        return Result.success(updated)
    }
}
