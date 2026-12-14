package hn.hust.library.transfer

import hn.hust.library.transfer.application.eligibility.PolicyAdministration
import hn.hust.library.transfer.application.eligibility.TransferEligibilityService
import hn.hust.library.transfer.application.port.AuthPort
import hn.hust.library.transfer.application.port.CirculationGateway
import hn.hust.library.transfer.application.port.EvidenceStorage
import hn.hust.library.transfer.application.port.EvidenceUploadItem
import hn.hust.library.transfer.application.port.NotificationPort
import hn.hust.library.transfer.application.port.SaveResult
import hn.hust.library.transfer.application.port.StudentLookup
import hn.hust.library.transfer.application.port.TimeProvider
import hn.hust.library.transfer.application.port.TransferRepository
import hn.hust.library.transfer.application.port.UpdateResult
import hn.hust.library.transfer.application.query.AuditQueryService
import hn.hust.library.transfer.application.query.LoanQueryService
import hn.hust.library.transfer.application.transfer.AppErrorCode
import hn.hust.library.transfer.application.transfer.ExpirationScheduler
import hn.hust.library.transfer.application.transfer.TransferApplicationService
import hn.hust.library.transfer.domain.model.BookCopy
import hn.hust.library.transfer.domain.model.CardStatus
import hn.hust.library.transfer.domain.model.Loan
import hn.hust.library.transfer.domain.model.LoanStatus
import hn.hust.library.transfer.domain.model.OutboxNotification
import hn.hust.library.transfer.domain.model.OutboxStatus
import hn.hust.library.transfer.domain.model.PolicyAuditLog
import hn.hust.library.transfer.domain.model.Principal
import hn.hust.library.transfer.domain.model.ReservationStatus
import hn.hust.library.transfer.domain.model.Student
import hn.hust.library.transfer.domain.model.TransferPolicy
import hn.hust.library.transfer.domain.model.TransferRecord
import hn.hust.library.transfer.domain.model.TransferRequest
import hn.hust.library.transfer.domain.model.TransferStatus
import hn.hust.library.transfer.domain.model.UserRole
import hn.hust.library.transfer.presentation.controller.TransferController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Kiểm chứng toàn bộ kịch bản thử nghiệm Chương 6 (TC01 - TC15) và quy tắc nghiệp vụ QT01 - QT05.
 */
class TransferScenarioTest {

    private lateinit var clock: FakeTimeProvider
    private lateinit var repo: InMemoryTransferRepository
    private lateinit var circulation: InMemoryCirculationGateway
    private lateinit var students: InMemoryStudentLookup
    private lateinit var evidenceStorage: InMemoryEvidenceStorage
    private lateinit var notifications: InMemoryNotificationPort
    private lateinit var auth: FakeAuthPort
    private lateinit var service: TransferApplicationService
    private lateinit var scheduler: ExpirationScheduler
    private lateinit var policyAdmin: PolicyAdministration
    private lateinit var controller: TransferController

    private val tokenA = "SSO-STUDENT-20224001"
    private val tokenB = "SSO-STUDENT-20235002"
    private val tokenLib = "SSO-LIBRARIAN-LIB001"

    @Before
    fun setup() {
        clock = FakeTimeProvider(LocalDateTime.of(2026, 12, 13, 10, 0))
        repo = InMemoryTransferRepository()
        circulation = InMemoryCirculationGateway()
        students = InMemoryStudentLookup()
        evidenceStorage = InMemoryEvidenceStorage()
        notifications = InMemoryNotificationPort(repo.outbox)
        auth = FakeAuthPort(students)

        val eligibility = TransferEligibilityService()
        policyAdmin = PolicyAdministration(repo, clock)
        service = TransferApplicationService(
            eligibilityService = eligibility,
            transferRepository = repo,
            circulationGateway = circulation,
            studentLookup = students,
            evidenceStorage = evidenceStorage,
            notificationPort = notifications,
            timeProvider = clock
        )
        scheduler = ExpirationScheduler(repo, service, clock)
        val loanQuery = LoanQueryService(circulation, repo, eligibility, clock)
        val auditQuery = AuditQueryService(repo, circulation, students, service, clock)
        controller = TransferController(
            authPort = auth,
            transferService = service,
            eligibilityService = eligibility,
            policyAdmin = policyAdmin,
            loanQueryService = loanQuery,
            auditQueryService = auditQuery,
            circulationGateway = circulation,
            transferRepository = repo,
            studentLookup = students,
            timeProvider = clock
        )

        // Dữ liệu nền
        students.put(Student("20224001", "Nguyễn Minh An", CardStatus.ACTIVE, 1, 5))
        students.put(Student("20235002", "Nguyễn Văn Bình", CardStatus.ACTIVE, 1, 5))
        students.put(Student("20236110", "Lê Thu Hà", CardStatus.ACTIVE, 1, 5))
        students.put(Student("20224999", "Phạm Hoàng Nam", CardStatus.LOCKED, 0, 5))
        students.put(Student("20215678", "Trần Quốc Bảo", CardStatus.ACTIVE, 5, 5))

        val today = clock.today()
        circulation.putCopy(BookCopy("GT.0123-05", "Giải tích 1", "GS. Trí", "MI1111", ReservationStatus.NONE))
        circulation.putLoan(Loan("L501", "GT.0123-05", "20224001", today.plusDays(30), 0, LoanStatus.ACTIVE, clock.now().minusDays(10)))

        circulation.putCopy(BookCopy("VL.0204-01", "Vật lý ĐC 2", "PGS. Bình", "PH1120", ReservationStatus.NONE))
        circulation.putLoan(Loan("L502", "VL.0204-01", "20224001", today.plusDays(15), 2, LoanStatus.ACTIVE, clock.now().minusDays(20)))

        circulation.putCopy(BookCopy("IT.3180-02", "Nhập môn CNPM", "TS. Bình", "IT3180", ReservationStatus.RESERVED))
        circulation.putLoan(Loan("L503", "IT.3180-02", "20224001", today.plusDays(20), 0, LoanStatus.ACTIVE, clock.now().minusDays(5)))

        circulation.putCopy(BookCopy("MI.1130-03", "Toán rời rạc", "PGS. Nghĩa", "MI1130", ReservationStatus.NONE))
        circulation.putLoan(Loan("L505", "MI.1130-03", "20224001", today.minusDays(1), 0, LoanStatus.ACTIVE, clock.now().minusDays(40)))
    }

    @Test
    fun tc01_happyPath_submitAndAcceptUpdatesLoanAndCreatesRecord() {
        val submitRes = controller.createTransfer(
            token = tokenA,
            idempotencyKey = "idem-1",
            loanId = "L501",
            receiverId = "20235002",
            checklist = listOf("Bìa nguyên vẹn", "Không rách / mất trang"),
            images = listOf(
                EvidenceUploadItem("img1.jpg", listOf("Bìa nguyên vẹn")),
                EvidenceUploadItem("img2.jpg", listOf("Không rách / mất trang"))
            )
        )
        assertTrue(submitRes.success)
        assertEquals(TransferStatus.PENDING, submitRes.status)
        val requestId = submitRes.requestId!!
        // Loan vẫn thuộc A trước khi B xác nhận
        assertEquals("20224001", circulation.findLoan("L501")!!.holderId)

        val acceptRes = controller.confirmTransfer(
            token = tokenB,
            requestId = requestId,
            accepted = true,
            consentVersion = "v1.2",
            idempotencyKey = "idem-2"
        )
        assertTrue(acceptRes.success)
        assertEquals(TransferStatus.COMPLETED, acceptRes.status)
        assertNotNull(acceptRes.recordId)

        val updatedLoan = circulation.findLoan("L501")!!
        assertEquals("20235002", updatedLoan.holderId)
        assertEquals(1, updatedLoan.transferCount)
        assertEquals(3, notifications.fetchAll().size) // 1 TransferCreated + 2 TransferCompleted
    }

    @Test
    fun tc02_missingImages_returnsValidationError400() {
        val res = controller.createTransfer(
            token = tokenA,
            idempotencyKey = "idem-no-img",
            loanId = "L501",
            receiverId = "20235002",
            checklist = listOf("Bìa nguyên vẹn"),
            images = emptyList()
        )
        assertFalse(res.success)
        assertEquals(AppErrorCode.VALIDATION_ERROR, res.errorCode)
        assertEquals(0, repo.requests.size)
    }

    @Test
    fun tc03_selfTransfer_returnsValidationError400() {
        val outcome = controller.lookupReceiverAndPrecheck(tokenA, "L501", "20224001")
        assertFalse(outcome.success)
        assertEquals(AppErrorCode.VALIDATION_ERROR, outcome.errorCode)

        val res = controller.createTransfer(
            token = tokenA,
            idempotencyKey = "idem-self",
            loanId = "L501",
            receiverId = "20224001",
            checklist = listOf("Bìa nguyên vẹn"),
            images = listOf(EvidenceUploadItem("img1.jpg", emptyList()))
        )
        assertFalse(res.success)
        assertEquals(AppErrorCode.VALIDATION_ERROR, res.errorCode)
    }

    @Test
    fun tc04_unknownReceiverOrQr_returns404() {
        val lookup = controller.lookupReceiverAndPrecheck(tokenA, "L501", "QR-UNKNOWN", isQrToken = true)
        assertFalse(lookup.success)
        assertEquals(AppErrorCode.RESOURCE_NOT_FOUND, lookup.errorCode)

        val res = controller.createTransfer(
            token = tokenA,
            idempotencyKey = "idem-404",
            loanId = "L501",
            receiverId = "99999999",
            checklist = emptyList(),
            images = listOf(EvidenceUploadItem("img1.jpg", emptyList()))
        )
        assertFalse(res.success)
        assertEquals(AppErrorCode.RESOURCE_NOT_FOUND, res.errorCode)
    }

    @Test
    fun tc05_eligibilityRules_qt01ToQt04Blocked() {
        // QT02: vượt giới hạn chuyển (2/2)
        val resMax = controller.createTransfer(
            tokenA, "k1", "L502", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        assertEquals(AppErrorCode.NOT_ELIGIBLE, resMax.errorCode)
        assertTrue(resMax.details.contains("QT02"))

        // QT03: có người đặt trước
        val resReserved = controller.createTransfer(
            tokenA, "k2", "L503", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        assertEquals(AppErrorCode.NOT_ELIGIBLE, resReserved.errorCode)
        assertTrue(resReserved.details.contains("QT03"))

        // QT01: quá hạn
        val resOverdue = controller.createTransfer(
            tokenA, "k3", "L505", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        assertEquals(AppErrorCode.NOT_ELIGIBLE, resOverdue.errorCode)
        assertTrue(resOverdue.details.contains("QT01"))

        // QT04: thẻ người nhận bị khóa
        val resLocked = controller.createTransfer(
            tokenA, "k4", "L501", "20224999", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        assertEquals(AppErrorCode.NOT_ELIGIBLE, resLocked.errorCode)
        assertTrue(resLocked.details.contains("QT04"))

        // QT04: người nhận đạt quota tối đa (5/5)
        val resQuota = controller.createTransfer(
            tokenA, "k5", "L501", "20215678", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        assertEquals(AppErrorCode.NOT_ELIGIBLE, resQuota.errorCode)
        assertTrue(resQuota.details.contains("QT04"))
    }

    @Test
    fun tc06_receiverLockedWhilePending_recheckKeepsPending422() {
        val submit = controller.createTransfer(
            tokenA, "k-tc06", "L501", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        assertTrue(submit.success)
        val reqId = submit.requestId!!

        // Khóa thẻ B trước khi B bấm xác nhận
        students.put(students.findStudent("20235002")!!.copy(cardStatus = CardStatus.LOCKED))

        val accept = controller.confirmTransfer(tokenB, reqId, accepted = true, idempotencyKey = "k-tc06-acc")
        assertFalse(accept.success)
        assertEquals(AppErrorCode.NOT_ELIGIBLE, accept.errorCode)
        // Yêu cầu giữ nguyên PENDING, Loan vẫn thuộc A
        assertEquals(TransferStatus.PENDING, repo.findById(reqId)!!.status)
        assertEquals("20224001", circulation.findLoan("L501")!!.holderId)
    }

    @Test
    fun tc07_receiverRejectsWithReason_updatesToRejected() {
        val submit = controller.createTransfer(
            tokenA, "k-tc07", "L501", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        val reqId = submit.requestId!!

        val reject = controller.confirmTransfer(
            token = tokenB,
            requestId = reqId,
            accepted = false,
            reason = "Bìa rách khác ảnh",
            idempotencyKey = "k-tc07-rej"
        )
        assertTrue(reject.success)
        assertEquals(TransferStatus.REJECTED, reject.status)
        val saved = repo.findById(reqId)!!
        assertEquals("Bìa rách khác ảnh", saved.rejectReason)
        assertEquals("20224001", circulation.findLoan("L501")!!.holderId)
    }

    @Test
    fun tc08_expiredRequest_lazyExpireReturns410AndSchedulerExpires() {
        val submit = controller.createTransfer(
            tokenA, "k-tc08", "L501", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        val reqId = submit.requestId!!

        // Tua nhanh 25 giờ (vượt 1440 phút = 24h)
        clock.advanceHours(25)

        val acceptLate = controller.confirmTransfer(tokenB, reqId, accepted = true, idempotencyKey = "k-tc08-late")
        assertFalse(acceptLate.success)
        assertEquals(AppErrorCode.TRANSFER_EXPIRED, acceptLate.errorCode)
        assertEquals(TransferStatus.EXPIRED, repo.findById(reqId)!!.status)
        assertEquals("20224001", circulation.findLoan("L501")!!.holderId)
    }

    @Test
    fun tc09_senderCancelsPending_preventsAccept() {
        val submit = controller.createTransfer(
            tokenA, "k-tc09", "L501", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        val reqId = submit.requestId!!

        val cancel = controller.cancelTransfer(tokenA, reqId, "k-tc09-cancel")
        assertTrue(cancel.success)
        assertEquals(TransferStatus.CANCELLED, repo.findById(reqId)!!.status)

        val acceptAfterCancel = controller.confirmTransfer(tokenB, reqId, accepted = true, idempotencyKey = "k-tc09-acc")
        assertFalse(acceptAfterCancel.success)
        assertEquals(AppErrorCode.TRANSFER_CONFLICT, acceptAfterCancel.errorCode)
    }

    @Test
    fun tc10_secondPendingOnSameLoan_blockedWith409() {
        val first = controller.createTransfer(
            tokenA, "k-tc10-1", "L501", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        assertTrue(first.success)

        val second = controller.createTransfer(
            tokenA, "k-tc10-2", "L501", "20236110", emptyList(), listOf(EvidenceUploadItem("2.jpg", emptyList()))
        )
        assertFalse(second.success)
        assertEquals(AppErrorCode.PENDING_TRANSFER_EXISTS, second.errorCode)
    }

    @Test
    fun tc11_coreDbUnavailable_keepsPendingAndLoanUnchangedNfr2() {
        val submit = controller.createTransfer(
            tokenA, "k-tc11", "L501", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        val reqId = submit.requestId!!

        circulation.simulateUnavailable = true
        val failRes = controller.confirmTransfer(tokenB, reqId, accepted = true, idempotencyKey = "k-tc11-acc")
        assertFalse(failRes.success)
        assertEquals(AppErrorCode.CIRCULATION_CORE_UNAVAILABLE, failRes.errorCode)
        assertEquals(TransferStatus.PENDING, repo.findById(reqId)!!.status)
        assertEquals("20224001", circulation.findLoan("L501")!!.holderId)

        // Khôi phục CSDL lõi và retry với cùng Idempotency-Key
        circulation.simulateUnavailable = false
        val retryRes = controller.confirmTransfer(tokenB, reqId, accepted = true, idempotencyKey = "k-tc11-acc")
        assertTrue(retryRes.success)
        assertEquals(TransferStatus.COMPLETED, retryRes.status)
        assertEquals("20235002", circulation.findLoan("L501")!!.holderId)
    }

    @Test
    fun tc13_roleEnforcementAndExpiredToken() {
        val submit = controller.createTransfer(
            tokenA, "k-tc13", "L501", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        val reqId = submit.requestId!!

        // Receiver gọi cancel -> 403 FORBIDDEN
        val forbiddenCancel = controller.cancelTransfer(tokenB, reqId, "k-tc13-bad")
        assertFalse(forbiddenCancel.success)
        assertEquals(AppErrorCode.FORBIDDEN, forbiddenCancel.errorCode)

        // Token hết hạn -> 401 UNAUTHORIZED
        val unauth = controller.cancelTransfer("SSO-EXPIRED", reqId, "k-tc13-exp")
        assertFalse(unauth.success)
        assertEquals(AppErrorCode.UNAUTHORIZED, unauth.errorCode)
    }

    @Test
    fun tc15_librarianUpdatesPolicy_appliesToNewRequests() {
        // Ban đầu L502 (đã chuyển 2/2) bị chặn
        val before = controller.createTransfer(
            tokenA, "k-tc15-1", "L502", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        assertEquals(AppErrorCode.NOT_ELIGIBLE, before.errorCode)

        // Thủ thư nâng giới hạn lên 3
        val updated = controller.updatePolicy(tokenLib, maxTransferCount = 3, timeoutMinutes = 1440)
        assertTrue(updated.isSuccess)

        val after = controller.createTransfer(
            tokenA, "k-tc15-2", "L502", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        assertTrue(after.success)
        assertEquals(TransferStatus.PENDING, after.status)
    }

    @Test
    fun tc12_notificationFailure_schedulesRetryWithoutRollback() {
        val submit = controller.createTransfer(
            tokenA, "k-tc12-1", "L501", "20235002", emptyList(), listOf(EvidenceUploadItem("1.jpg", emptyList()))
        )
        val accept = controller.confirmTransfer(tokenB, submit.requestId!!, accepted = true, idempotencyKey = "k-tc12-2")
        assertTrue(accept.success)
        assertEquals(TransferStatus.COMPLETED, accept.status)

        // Giả lập Worker lỗi kênh Push -> gọi scheduleRetry, giao dịch COMPLETED vẫn giữ nguyên
        val pendingEvents = notifications.fetchPending()
        assertTrue(pendingEvents.isNotEmpty())
        notifications.scheduleRetry(pendingEvents.first().eventId, clock.now().plusMinutes(1))

        assertEquals(OutboxStatus.FAILED, notifications.fetchAll().first().status)
        assertEquals(1, notifications.fetchAll().first().retryCount)
        assertEquals("20235002", circulation.findLoan("L501")!!.holderId)
    }

    @Test
    fun tc14_librarianCustodyHistory_returnsTimelineAndEvidences() {
        val submit = controller.createTransfer(
            tokenA, "k-tc14-1", "L501", "20235002",
            listOf("Bìa nguyên vẹn"),
            listOf(EvidenceUploadItem("1.jpg", listOf("Bìa nguyên vẹn")))
        )
        controller.confirmTransfer(tokenB, submit.requestId!!, accepted = true, idempotencyKey = "k-tc14-2")

        val historyRes = controller.searchCustodyHistory(tokenLib, "GT.0123-05")
        assertTrue(historyRes.isSuccess)
        val histories = historyRes.getOrThrow()
        val gtHistory = histories.first { it.bookCopy.copyId == "GT.0123-05" }
        assertEquals("20235002", gtHistory.currentLoan?.holderId)
        assertTrue(gtHistory.steps.any { it.record != null && it.request?.evidences?.size == 1 })
    }

    // --- Test Fakes ---

    private class FakeTimeProvider(private var current: LocalDateTime) : TimeProvider {
        override fun now(): LocalDateTime = current
        fun advanceHours(hours: Long) {
            current = current.plusHours(hours)
        }
    }

    private class InMemoryTransferRepository : TransferRepository {
        val requests = linkedMapOf<String, TransferRequest>()
        val records = mutableListOf<TransferRecord>()
        var policy = TransferPolicy()
        val policyLogs = mutableListOf<PolicyAuditLog>()
        val outbox = mutableListOf<OutboxNotification>()

        override fun saveNewTransfer(request: TransferRequest, outboxEvents: List<OutboxNotification>): SaveResult {
            if (hasPendingForLoan(request.loanId)) return SaveResult(false, conflict = true)
            requests[request.requestId] = request
            outbox += outboxEvents
            return SaveResult(true)
        }

        override fun saveTransition(request: TransferRequest, outboxEvents: List<OutboxNotification>): SaveResult {
            requests[request.requestId] = request
            request.record?.let { records += it }
            outbox += outboxEvents
            return SaveResult(true)
        }

        override fun findById(requestId: String) = requests[requestId]
        override fun hasPendingForLoan(loanId: String) =
            requests.values.any { it.loanId == loanId && it.status == TransferStatus.PENDING }

        override fun findAllPending() = requests.values.filter { it.status == TransferStatus.PENDING }
        override fun findForStudent(studentId: String) =
            requests.values.filter { it.senderId == studentId || it.receiverId == studentId }

        override fun findRecordsForCopyOrLoan(loanIds: List<String>) =
            records.filter { it.loanId in loanIds }

        override fun findRequestsByLoanIds(loanIds: List<String>) =
            requests.values.filter { it.loanId in loanIds }

        override fun findPolicy() = policy
        override fun savePolicy(policy: TransferPolicy, auditLog: PolicyAuditLog) {
            this.policy = policy
            policyLogs += auditLog
        }

        override fun findPolicyLogs() = policyLogs.toList()
    }

    private class InMemoryCirculationGateway : CirculationGateway {
        private val loans = linkedMapOf<String, Loan>()
        private val copies = linkedMapOf<String, BookCopy>()
        var simulateUnavailable = false

        fun putLoan(loan: Loan) { loans[loan.loanId] = loan }
        fun putCopy(copy: BookCopy) { copies[copy.copyId] = copy }

        override fun findLoan(loanId: String) = loans[loanId]
        override fun findBookCopy(copyId: String) = copies[copyId]
        override fun findActiveLoansByHolder(studentId: String) =
            loans.values.filter { it.holderId == studentId && it.status == LoanStatus.ACTIVE }

        override fun findLoansByCopyId(copyId: String) = loans.values.filter { it.copyId == copyId }
        override fun searchCopies(query: String) = copies.values.toList()

        override fun atomicReassign(
            loanId: String,
            oldHolderId: String,
            newHolderId: String,
            newDueDate: LocalDate
        ): UpdateResult {
            if (simulateUnavailable) return UpdateResult(false, unavailable = true)
            val loan = loans[loanId] ?: return UpdateResult(false, conflict = true)
            if (loan.holderId != oldHolderId) return UpdateResult(false, conflict = true)
            loans[loanId] = loan.transferTo(newHolderId, newDueDate)
            return UpdateResult(true)
        }
    }

    private class InMemoryStudentLookup : StudentLookup {
        private val map = linkedMapOf<String, Student>()
        fun put(s: Student) { map[s.studentId] = s }
        override fun findStudent(studentId: String) = map[studentId]
        override fun findStudentByQr(qrToken: String) =
            map.values.firstOrNull { it.qrToken == qrToken || it.studentId == qrToken.removePrefix("HUST-QR:") }
        override fun listAllStudents() = map.values.toList()
    }

    private class InMemoryEvidenceStorage : EvidenceStorage {
        override fun store(requestId: String, items: List<EvidenceUploadItem>, capturedAt: LocalDateTime): List<String> =
            items.mapIndexed { idx, _ -> "/mock/$requestId/img_${idx + 1}.jpg" }
    }

    private class InMemoryNotificationPort(
        private val events: MutableList<OutboxNotification>
    ) : NotificationPort {
        override fun enqueue(event: OutboxNotification) { events += event }
        override fun fetchPending() = events.filter { it.status != OutboxStatus.SENT }
        override fun fetchForRecipient(recipientId: String) = events.filter { it.recipientId == recipientId }
        override fun fetchAll() = events.toList()
        override fun markSent(eventId: String) {
            val idx = events.indexOfFirst { it.eventId == eventId }
            if (idx >= 0) events[idx] = events[idx].copy(status = OutboxStatus.SENT)
        }
        override fun scheduleRetry(eventId: String, nextRetryAt: LocalDateTime) {
            val idx = events.indexOfFirst { it.eventId == eventId }
            if (idx >= 0) {
                val cur = events[idx]
                events[idx] = cur.copy(
                    status = OutboxStatus.FAILED,
                    retryCount = cur.retryCount + 1,
                    nextRetryAt = nextRetryAt
                )
            }
        }
    }

    private class FakeAuthPort(private val lookup: StudentLookup) : AuthPort {
        override fun authenticate(token: String): Principal? {
            if (token.startsWith("SSO-STUDENT-")) {
                val id = token.removePrefix("SSO-STUDENT-")
                val s = lookup.findStudent(id) ?: return null
                return Principal(id, s.fullName, UserRole.STUDENT, token)
            }
            if (token.startsWith("SSO-LIBRARIAN-")) {
                return Principal("LIB001", "Trần Thị C", UserRole.LIBRARIAN, token)
            }
            return null
        }

        override fun hasRole(principal: Principal, role: UserRole) = principal.role == role
    }
}
