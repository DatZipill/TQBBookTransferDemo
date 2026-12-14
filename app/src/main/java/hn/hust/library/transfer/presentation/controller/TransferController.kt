package hn.hust.library.transfer.presentation.controller

import hn.hust.library.transfer.application.eligibility.CheckResult
import hn.hust.library.transfer.application.eligibility.PolicyAdministration
import hn.hust.library.transfer.application.eligibility.TransferEligibilityService
import hn.hust.library.transfer.application.port.AuthPort
import hn.hust.library.transfer.application.port.CirculationGateway
import hn.hust.library.transfer.application.port.EvidenceUploadItem
import hn.hust.library.transfer.application.port.StudentLookup
import hn.hust.library.transfer.application.port.TimeProvider
import hn.hust.library.transfer.application.port.TransferRepository
import hn.hust.library.transfer.application.query.ActiveLoanItem
import hn.hust.library.transfer.application.query.AuditQueryService
import hn.hust.library.transfer.application.query.CopyCustodyHistory
import hn.hust.library.transfer.application.query.LoanQueryService
import hn.hust.library.transfer.application.query.TransferRequestDetail
import hn.hust.library.transfer.application.transfer.AppErrorCode
import hn.hust.library.transfer.application.transfer.CreateTransferCommand
import hn.hust.library.transfer.application.transfer.TransferApplicationService
import hn.hust.library.transfer.application.transfer.TransferResult
import hn.hust.library.transfer.domain.model.PolicyAuditLog
import hn.hust.library.transfer.domain.model.Principal
import hn.hust.library.transfer.domain.model.Student
import hn.hust.library.transfer.domain.model.TransferPolicy
import hn.hust.library.transfer.domain.model.UserRole

data class StudentLookupOutcome(
    val success: Boolean,
    val student: Student? = null,
    val preliminaryCheck: CheckResult? = null,
    val pendingExists: Boolean = false,
    val errorCode: AppErrorCode? = null,
    val message: String = ""
)

/**
 * GRASP Controller thống nhất cho cả Student Transfer Portal và Librarian Admin Portal (Bảng 4.4, 4.13).
 * Thực hiện xác thực phiên (AuthPort), phân quyền vai trò (Student / Librarian), kiểm tra đầu vào cơ bản.
 */
class TransferController(
    private val authPort: AuthPort,
    private val transferService: TransferApplicationService,
    private val eligibilityService: TransferEligibilityService,
    private val policyAdmin: PolicyAdministration,
    private val loanQueryService: LoanQueryService,
    private val auditQueryService: AuditQueryService,
    private val circulationGateway: CirculationGateway,
    private val transferRepository: TransferRepository,
    private val studentLookup: StudentLookup,
    private val timeProvider: TimeProvider
) {

    fun getActiveLoans(token: String): Result<List<ActiveLoanItem>> {
        val principal = authenticateRole(token, UserRole.STUDENT).getOrElse {
            return Result.failure(it)
        }
        return Result.success(loanQueryService.getActiveLoansForStudent(principal.userId))
    }

    /**
     * F02 + Kiểm tra sơ bộ QT01-QT04 ngay khi nhập MSSV hoặc quét mã QR (UC02 bước 4-5).
     */
    fun lookupReceiverAndPrecheck(
        token: String,
        loanId: String,
        studentIdOrQr: String,
        isQrToken: Boolean = false
    ): StudentLookupOutcome {
        val principal = authenticateRole(token, UserRole.STUDENT).getOrElse {
            val code = if (it is SecurityException && it.message == "UNAUTHORIZED") {
                AppErrorCode.UNAUTHORIZED
            } else AppErrorCode.FORBIDDEN
            return StudentLookupOutcome(success = false, errorCode = code, message = it.message ?: "Lỗi xác thực")
        }

        val input = studentIdOrQr.trim()
        if (input.isEmpty()) {
            return StudentLookupOutcome(
                success = false,
                errorCode = AppErrorCode.VALIDATION_ERROR,
                message = "Vui lòng nhập MSSV hoặc quét mã QR người nhận."
            )
        }

        val receiver = if (isQrToken) studentLookup.findStudentByQr(input) else studentLookup.findStudent(input)
        if (receiver == null) {
            return StudentLookupOutcome(
                success = false,
                errorCode = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy người nhận với ${if (isQrToken) "mã QR" else "MSSV"} '$input'."
            )
        }

        if (receiver.studentId == principal.userId) {
            return StudentLookupOutcome(
                success = false,
                student = receiver,
                errorCode = AppErrorCode.VALIDATION_ERROR,
                message = "Người nhận không hợp lệ: MSSV trùng với chính tài khoản đang đăng nhập."
            )
        }

        val loan = circulationGateway.findLoan(loanId)
            ?: return StudentLookupOutcome(
                success = false,
                errorCode = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy khoản mượn $loanId."
            )
        val copy = circulationGateway.findBookCopy(loan.copyId)
            ?: return StudentLookupOutcome(
                success = false,
                errorCode = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy bản sách ${loan.copyId}."
            )
        val sender = studentLookup.findStudent(principal.userId)
            ?: return StudentLookupOutcome(
                success = false,
                errorCode = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy tài khoản người gửi."
            )

        val pendingExists = transferRepository.hasPendingForLoan(loan.loanId)
        val policy = transferRepository.findPolicy()
        val receiverLoans = circulationGateway.findActiveLoansByHolder(receiver.studentId)
        val check = eligibilityService.checkEligibility(
            loan = loan,
            copy = copy,
            sender = sender,
            receiver = receiver,
            receiverActiveLoans = receiverLoans,
            policy = policy,
            hasOtherPendingTransfer = pendingExists,
            today = timeProvider.today()
        )
        return StudentLookupOutcome(
            success = check.eligible,
            student = receiver,
            preliminaryCheck = check,
            pendingExists = pendingExists,
            errorCode = when {
                pendingExists -> AppErrorCode.PENDING_TRANSFER_EXISTS
                !check.eligible -> AppErrorCode.NOT_ELIGIBLE
                else -> null
            },
            message = if (check.eligible) {
                "${receiver.fullName} (${receiver.studentId}) – thẻ hoạt động · Đủ điều kiện nhận"
            } else if (pendingExists) {
                "Cuốn sách đang có yêu cầu Chờ xác nhận. Vui lòng theo dõi hoặc hủy yêu cầu cũ."
            } else {
                check.summaryMessage
            }
        )
    }

    fun createTransfer(
        token: String,
        idempotencyKey: String,
        loanId: String,
        receiverId: String,
        checklist: List<String>,
        images: List<EvidenceUploadItem>
    ): TransferResult {
        val principal = authenticateRole(token, UserRole.STUDENT).getOrElse {
            return authErrorResult(it)
        }
        val cmd = CreateTransferCommand(
            authToken = token,
            idempotencyKey = idempotencyKey,
            loanId = loanId,
            receiverId = receiverId,
            checklist = checklist,
            images = images
        )
        return transferService.submitTransfer(cmd, senderId = principal.userId)
    }

    fun confirmTransfer(
        token: String,
        requestId: String,
        accepted: Boolean,
        consentVersion: String = "v1.2",
        reason: String = "",
        idempotencyKey: String
    ): TransferResult {
        val principal = authenticateRole(token, UserRole.STUDENT).getOrElse {
            return authErrorResult(it)
        }
        return if (accepted) {
            transferService.acceptTransfer(
                requestId = requestId,
                receiverId = principal.userId,
                consentAccepted = true,
                consentVersion = consentVersion,
                idempotencyKey = idempotencyKey
            )
        } else {
            transferService.rejectTransfer(
                requestId = requestId,
                receiverId = principal.userId,
                reason = reason,
                idempotencyKey = idempotencyKey
            )
        }
    }

    fun cancelTransfer(
        token: String,
        requestId: String,
        idempotencyKey: String
    ): TransferResult {
        val principal = authenticateRole(token, UserRole.STUDENT).getOrElse {
            return authErrorResult(it)
        }
        return transferService.cancelTransfer(
            requestId = requestId,
            senderId = principal.userId,
            idempotencyKey = idempotencyKey
        )
    }

    fun getStudentTransfers(token: String, roleFilter: String? = null): Result<List<TransferRequestDetail>> {
        val principal = authenticateRole(token, UserRole.STUDENT).getOrElse {
            return Result.failure(it)
        }
        return Result.success(auditQueryService.getRequestsForStudent(principal.userId, roleFilter))
    }

    fun getTransferDetail(token: String, requestId: String): Result<TransferRequestDetail?> {
        val principal = authPort.authenticate(token)
            ?: return Result.failure(SecurityException("UNAUTHORIZED"))
        val detail = auditQueryService.getRequestDetail(requestId)
            ?: return Result.success(null)
        if (principal.role == UserRole.STUDENT &&
            detail.request.senderId != principal.userId &&
            detail.request.receiverId != principal.userId
        ) {
            return Result.failure(SecurityException("FORBIDDEN"))
        }
        return Result.success(detail)
    }

    // --- Librarian Portal Endpoints (UC06, UC07) ---

    fun searchCustodyHistory(token: String, query: String): Result<List<CopyCustodyHistory>> {
        authenticateRole(token, UserRole.LIBRARIAN).getOrElse {
            return Result.failure(it)
        }
        return Result.success(auditQueryService.getCustodyHistoryByCopyOrStudent(query))
    }

    fun getAllPendingForLibrarian(token: String): Result<List<TransferRequestDetail>> {
        authenticateRole(token, UserRole.LIBRARIAN).getOrElse {
            return Result.failure(it)
        }
        return Result.success(auditQueryService.getAllPendingRequests())
    }

    fun getPolicy(token: String): Result<TransferPolicy> {
        authPort.authenticate(token) ?: return Result.failure(SecurityException("UNAUTHORIZED"))
        return Result.success(policyAdmin.getCurrentPolicy())
    }

    fun getPolicyLogs(token: String): Result<List<PolicyAuditLog>> {
        authenticateRole(token, UserRole.LIBRARIAN).getOrElse {
            return Result.failure(it)
        }
        return Result.success(policyAdmin.getAuditLogs())
    }

    fun updatePolicy(token: String, maxTransferCount: Int, timeoutMinutes: Int): Result<TransferPolicy> {
        val principal = authenticateRole(token, UserRole.LIBRARIAN).getOrElse {
            return Result.failure(it)
        }
        return policyAdmin.updatePolicy(
            maxTransferCount = maxTransferCount,
            timeoutMinutes = timeoutMinutes,
            librarianName = principal.fullName
        )
    }

    private fun authenticateRole(token: String, requiredRole: UserRole): Result<Principal> {
        val principal = authPort.authenticate(token)
            ?: return Result.failure(SecurityException("UNAUTHORIZED"))
        if (!authPort.hasRole(principal, requiredRole)) {
            return Result.failure(SecurityException("FORBIDDEN"))
        }
        return Result.success(principal)
    }

    private fun authErrorResult(err: Throwable): TransferResult {
        return if (err.message == "UNAUTHORIZED") {
            TransferResult.error(AppErrorCode.UNAUTHORIZED, "Phiên đăng nhập HUST SSO không hợp lệ hoặc đã hết hạn.")
        } else {
            TransferResult.error(AppErrorCode.FORBIDDEN, "Tài khoản không có quyền thực hiện thao tác này.")
        }
    }
}
