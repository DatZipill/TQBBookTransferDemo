package hn.hust.library.transfer.application.query

import hn.hust.library.transfer.application.eligibility.CheckResult
import hn.hust.library.transfer.application.eligibility.TransferEligibilityService
import hn.hust.library.transfer.application.port.CirculationGateway
import hn.hust.library.transfer.application.port.StudentLookup
import hn.hust.library.transfer.application.port.TimeProvider
import hn.hust.library.transfer.application.port.TransferRepository
import hn.hust.library.transfer.application.transfer.TransferApplicationService
import hn.hust.library.transfer.domain.model.BookCopy
import hn.hust.library.transfer.domain.model.Loan
import hn.hust.library.transfer.domain.model.Student
import hn.hust.library.transfer.domain.model.TransferPolicy
import hn.hust.library.transfer.domain.model.TransferRecord
import hn.hust.library.transfer.domain.model.TransferRequest
import java.time.LocalDate
import java.time.LocalDateTime

data class ActiveLoanItem(
    val loan: Loan,
    val bookCopy: BookCopy,
    val policy: TransferPolicy,
    val checkResult: CheckResult,
    val pendingRequestId: String?
) {
    val isTransferable: Boolean get() = checkResult.eligible
}

data class TransferRequestDetail(
    val request: TransferRequest,
    val loan: Loan,
    val bookCopy: BookCopy,
    val sender: Student,
    val receiver: Student,
    val proposedNewDueDate: LocalDate
)

data class CustodyTimelineStep(
    val timestamp: LocalDateTime,
    val title: String,
    val subtitle: String,
    val record: TransferRecord? = null,
    val request: TransferRequest? = null,
    val isCurrentHolder: Boolean = false,
    val isFutureDueDate: Boolean = false
)

data class CopyCustodyHistory(
    val bookCopy: BookCopy,
    val currentLoan: Loan?,
    val currentHolder: Student?,
    val policy: TransferPolicy,
    val steps: List<CustodyTimelineStep>
)

/**
 * Tách riêng luồng đọc (Loan & Audit Query) khỏi luồng ghi giao dịch (Bảng 4.4, 4.13).
 */
class LoanQueryService(
    private val circulationGateway: CirculationGateway,
    private val transferRepository: TransferRepository,
    private val eligibilityService: TransferEligibilityService,
    private val timeProvider: TimeProvider
) {
    fun getActiveLoansForStudent(studentId: String): List<ActiveLoanItem> {
        val policy = transferRepository.findPolicy()
        val today = timeProvider.today()
        val pendingRequests = transferRepository.findForStudent(studentId)
            .filter { it.status == hn.hust.library.transfer.domain.model.TransferStatus.PENDING }
            .associateBy { it.loanId }

        return circulationGateway.findActiveLoansByHolder(studentId).mapNotNull { loan ->
            val copy = circulationGateway.findBookCopy(loan.copyId) ?: return@mapNotNull null
            val pending = pendingRequests[loan.loanId]
            val check = eligibilityService.checkLoanEligibility(
                loan = loan,
                copy = copy,
                policy = policy,
                hasPendingTransfer = pending != null,
                today = today
            )
            ActiveLoanItem(
                loan = loan,
                bookCopy = copy,
                policy = policy,
                checkResult = check,
                pendingRequestId = pending?.requestId
            )
        }
    }
}

class AuditQueryService(
    private val transferRepository: TransferRepository,
    private val circulationGateway: CirculationGateway,
    private val studentLookup: StudentLookup,
    private val transferApplicationService: TransferApplicationService,
    private val timeProvider: TimeProvider
) {
    fun getRequestsForStudent(studentId: String, roleFilter: String? = null): List<TransferRequestDetail> {
        val all = transferRepository.findForStudent(studentId)
        val filtered = when (roleFilter?.lowercase()) {
            "sender" -> all.filter { it.senderId == studentId }
            "receiver" -> all.filter { it.receiverId == studentId }
            else -> all
        }
        return filtered.mapNotNull { toDetail(it) }
    }

    fun getRequestDetail(requestId: String): TransferRequestDetail? {
        val req = transferRepository.findById(requestId) ?: return null
        return toDetail(req)
    }

    fun getAllPendingRequests(): List<TransferRequestDetail> =
        transferRepository.findAllPending().mapNotNull { toDetail(it) }

    fun searchCopies(query: String): List<BookCopy> = circulationGateway.searchCopies(query)

    /**
     * UC06: Tra cứu chuỗi luân chuyển (Chain of Custody) theo copyId hoặc MSSV.
     */
    fun getCustodyHistoryByCopyOrStudent(query: String): List<CopyCustodyHistory> {
        val clean = query.trim()
        if (clean.isEmpty()) {
            return circulationGateway.searchCopies("").mapNotNull { buildCopyHistory(it) }
        }
        val student = studentLookup.findStudent(clean)
        if (student != null) {
            val loans = circulationGateway.findActiveLoansByHolder(student.studentId)
            val studentReqLoanIds = transferRepository.findForStudent(student.studentId).map { it.loanId }.distinct()
            val allCopyIds = (loans.map { it.copyId } + studentReqLoanIds.mapNotNull {
                circulationGateway.findLoan(it)?.copyId
            }).distinct()
            return allCopyIds.mapNotNull { circulationGateway.findBookCopy(it) }
                .mapNotNull { buildCopyHistory(it) }
        }

        val matchingCopies = circulationGateway.searchCopies(clean)
        return matchingCopies.mapNotNull { buildCopyHistory(it) }
    }

    private fun buildCopyHistory(copy: BookCopy): CopyCustodyHistory? {
        val loans = circulationGateway.findLoansByCopyId(copy.copyId)
        val policy = transferRepository.findPolicy()
        val loanIds = loans.map { it.loanId }
        val requests = transferRepository.findRequestsByLoanIds(loanIds).associateBy { it.requestId }
        val records = transferRepository.findRecordsForCopyOrLoan(loanIds).sortedBy { it.effectiveAt }

        val currentLoan = loans.firstOrNull { it.status == hn.hust.library.transfer.domain.model.LoanStatus.ACTIVE }
            ?: loans.lastOrNull()
        val currentHolder = currentLoan?.let { studentLookup.findStudent(it.holderId) }

        val steps = mutableListOf<CustodyTimelineStep>()
        loans.sortedBy { it.borrowedAt }.forEach { loan ->
            val firstBorrowerId = records.firstOrNull { it.loanId == loan.loanId }?.oldHolderId ?: loan.holderId
            val firstBorrower = studentLookup.findStudent(firstBorrowerId)
            steps += CustodyTimelineStep(
                timestamp = loan.borrowedAt,
                title = "Mượn tại quầy",
                subtitle = "SV ${firstBorrowerId}${firstBorrower?.let { " (${it.fullName})" } ?: ""} · Thủ thư ${loan.initialLibrarianName}",
                isCurrentHolder = records.none { it.loanId == loan.loanId } && loan.status == hn.hust.library.transfer.domain.model.LoanStatus.ACTIVE
            )
        }

        records.forEach { rec ->
            val req = requests[rec.requestId]
            val consent = req?.confirmation?.consentVersion ?: "v1.2"
            steps += CustodyTimelineStep(
                timestamp = rec.effectiveAt,
                title = "Chuyển ${rec.oldHolderId} → ${rec.newHolderId}",
                subtitle = "${rec.recordId} · cam kết $consent",
                record = rec,
                request = req
            )
        }

        if (currentLoan != null) {
            steps += CustodyTimelineStep(
                timestamp = currentLoan.dueDate.atTime(23, 59),
                title = "Hạn trả hiện tại",
                subtitle = "Người giữ: ${currentLoan.holderId}${currentHolder?.let { " (${it.fullName})" } ?: ""}",
                isCurrentHolder = true,
                isFutureDueDate = true
            )
        }

        return CopyCustodyHistory(
            bookCopy = copy,
            currentLoan = currentLoan,
            currentHolder = currentHolder,
            policy = policy,
            steps = steps
        )
    }

    private fun toDetail(req: TransferRequest): TransferRequestDetail? {
        val loan = circulationGateway.findLoan(req.loanId) ?: return null
        val copy = circulationGateway.findBookCopy(loan.copyId) ?: return null
        val sender = studentLookup.findStudent(req.senderId) ?: return null
        val receiver = studentLookup.findStudent(req.receiverId) ?: return null
        val proposedDue = transferApplicationService.calculateProposedNewDueDate(loan, timeProvider.today())
        return TransferRequestDetail(
            request = req,
            loan = loan,
            bookCopy = copy,
            sender = sender,
            receiver = receiver,
            proposedNewDueDate = proposedDue
        )
    }
}
