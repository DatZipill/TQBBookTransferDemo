package hn.hust.library.transfer.presentation.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hn.hust.library.transfer.application.port.EvidenceUploadItem
import hn.hust.library.transfer.application.query.ActiveLoanItem
import hn.hust.library.transfer.application.query.CopyCustodyHistory
import hn.hust.library.transfer.application.query.TransferRequestDetail
import hn.hust.library.transfer.application.transfer.AppErrorCode
import hn.hust.library.transfer.application.transfer.TransferResult
import hn.hust.library.transfer.config.AppContainer
import hn.hust.library.transfer.domain.model.CardStatus
import hn.hust.library.transfer.domain.model.OutboxNotification
import hn.hust.library.transfer.domain.model.PolicyAuditLog
import hn.hust.library.transfer.domain.model.Principal
import hn.hust.library.transfer.domain.model.Student
import hn.hust.library.transfer.domain.model.TransferPolicy
import hn.hust.library.transfer.domain.model.TransferStatus
import hn.hust.library.transfer.domain.model.UserRole
import hn.hust.library.transfer.infrastructure.integration.SsoIdentityAdapter
import hn.hust.library.transfer.presentation.controller.StudentLookupOutcome
import java.time.LocalDateTime
import java.util.UUID

sealed class AppRoute {
    data object Login : AppRoute()
    data object StudentHome : AppRoute()
    data object CreateTransfer : AppRoute()
    data object QrScanner : AppRoute()
    data class TransferConfirm(val requestId: String) : AppRoute()
    data object Result : AppRoute()
    data object LibrarianPortal : AppRoute()
}

enum class StudentTab(val label: String) {
    LOANS("Sách đang mượn"),
    TRANSFERS("Yêu cầu & Lịch sử"),
    NOTIFICATIONS("Thông báo & Lab")
}

enum class LibrarianTab(val label: String) {
    HISTORY("Chuỗi luân chuyển"),
    PENDING("Yêu cầu đang chờ"),
    POLICY("Cấu hình quy tắc")
}

data class DraftTransferState(
    val loanItem: ActiveLoanItem,
    val receiverInput: String = "",
    val lookupOutcome: StudentLookupOutcome? = null,
    val imagePaths: List<String> = emptyList(),
    val selectedChecklist: Set<String> = setOf("Bìa nguyên vẹn", "Không rách / mất trang"),
    val idempotencyKey: String = UUID.randomUUID().toString()
)

data class RetryContext(
    val isAcceptRetry: Boolean = false,
    val requestId: String? = null,
    val consentVersion: String = "v1.2",
    val idempotencyKey: String? = null
)

class TqbViewModel(private val container: AppContainer) {

    var route by mutableStateOf<AppRoute>(AppRoute.Login)
        private set

    var studentTab by mutableStateOf(StudentTab.LOANS)
        private set

    var librarianTab by mutableStateOf(LibrarianTab.HISTORY)
        private set

    var currentPrincipal by mutableStateOf<Principal?>(null)
        private set

    var currentStudent by mutableStateOf<Student?>(null)
        private set

    var allStudents by mutableStateOf<List<Student>>(emptyList())
        private set

    var activeLoans by mutableStateOf<List<ActiveLoanItem>>(emptyList())
        private set

    var studentTransfers by mutableStateOf<List<TransferRequestDetail>>(emptyList())
        private set

    var studentNotifications by mutableStateOf<List<OutboxNotification>>(emptyList())
        private set

    var allOutboxNotifications by mutableStateOf<List<OutboxNotification>>(emptyList())
        private set

    var draftState by mutableStateOf<DraftTransferState?>(null)
        private set

    var selectedRequestDetail by mutableStateOf<TransferRequestDetail?>(null)
        private set

    var lastResult by mutableStateOf<TransferResult?>(null)
        private set

    var lastResultHeadline by mutableStateOf("")
        private set

    var retryContext by mutableStateOf<RetryContext?>(null)
        private set

    var custodySearchQuery by mutableStateOf("GT.0123-01")
        private set

    var custodyHistories by mutableStateOf<List<CopyCustodyHistory>>(emptyList())
        private set

    var librarianPendingRequests by mutableStateOf<List<TransferRequestDetail>>(emptyList())
        private set

    var currentPolicy by mutableStateOf(TransferPolicy())
        private set

    var policyLogs by mutableStateOf<List<PolicyAuditLog>>(emptyList())
        private set

    var simulateCoreDbUnavailable by mutableStateOf(false)
        private set

    var simulateNotificationError by mutableStateOf(false)
        private set

    var simulatedTimeOffsetHours by mutableStateOf(0L)
        private set

    var bannerMessage by mutableStateOf<String?>(null)
        private set

    var showAccountSwitcher by mutableStateOf(false)

    init {
        refreshCatalogData()
    }

    fun refreshCatalogData() {
        allStudents = container.studentLookup.listAllStudents()
        currentPolicy = container.transferRepository.findPolicy()
        policyLogs = container.transferRepository.findPolicyLogs()
        allOutboxNotifications = container.notificationPort.fetchAll()
    }

    fun currentNow(): LocalDateTime = container.timeProvider.now()

    fun dismissBanner() {
        bannerMessage = null
    }

    fun selectStudentTab(tab: StudentTab) {
        studentTab = tab
        refreshCurrentUserData()
    }

    fun selectLibrarianTab(tab: LibrarianTab) {
        librarianTab = tab
        refreshLibrarianData()
    }

    fun loginAsStudent(studentId: String) {
        val token = SsoIdentityAdapter.tokenForStudent(studentId)
        loginWithToken(token)
    }

    fun loginAsLibrarian() {
        val token = SsoIdentityAdapter.tokenForLibrarian()
        loginWithToken(token)
    }

    fun loginWithToken(token: String) {
        val principal = container.authPort.authenticate(token.trim())
        if (principal == null) {
            bannerMessage = "401 UNAUTHORIZED: Token HUST SSO không hợp lệ hoặc đã hết hạn."
            return
        }
        currentPrincipal = principal
        draftState = null
        lastResult = null
        if (principal.role == UserRole.STUDENT) {
            currentStudent = container.studentLookup.findStudent(principal.userId)
            route = AppRoute.StudentHome
            studentTab = StudentTab.LOANS
            refreshCurrentUserData()
        } else {
            currentStudent = null
            route = AppRoute.LibrarianPortal
            librarianTab = LibrarianTab.HISTORY
            refreshLibrarianData()
        }
        showAccountSwitcher = false
    }

    fun simulateExpiredSession() {
        currentPrincipal = Principal(
            userId = currentPrincipal?.userId ?: "20224001",
            fullName = currentPrincipal?.fullName ?: "Nguyễn Minh An",
            role = UserRole.STUDENT,
            token = SsoIdentityAdapter.EXPIRED_TOKEN
        )
        showAccountSwitcher = false
        val res = container.controller.getActiveLoans(SsoIdentityAdapter.EXPIRED_TOKEN)
        if (res.isFailure) {
            currentPrincipal = null
            currentStudent = null
            route = AppRoute.Login
            bannerMessage = "401 UNAUTHORIZED: Phiên đăng nhập SSO đã hết hạn — đã chuyển về màn hình đăng nhập (TC13 / A.7)."
        }
    }

    fun logout() {
        currentPrincipal = null
        currentStudent = null
        draftState = null
        route = AppRoute.Login
        showAccountSwitcher = false
    }

    fun refreshCurrentUserData() {
        refreshCatalogData()
        val principal = currentPrincipal ?: return
        if (principal.role == UserRole.STUDENT) {
            currentStudent = container.studentLookup.findStudent(principal.userId)
            val loansRes = container.controller.getActiveLoans(principal.token)
            loansRes.onSuccess { activeLoans = it }
            val transfersRes = container.controller.getStudentTransfers(principal.token)
            transfersRes.onSuccess { studentTransfers = it }
            studentNotifications = container.notificationPort.fetchForRecipient(principal.userId)
        } else {
            refreshLibrarianData()
        }
    }

    fun refreshLibrarianData() {
        refreshCatalogData()
        val principal = currentPrincipal ?: return
        if (principal.role != UserRole.LIBRARIAN) return
        container.controller.searchCustodyHistory(principal.token, custodySearchQuery)
            .onSuccess { custodyHistories = it }
        container.controller.getAllPendingForLibrarian(principal.token)
            .onSuccess { librarianPendingRequests = it }
        container.controller.getPolicy(principal.token)
            .onSuccess { currentPolicy = it }
        container.controller.getPolicyLogs(principal.token)
            .onSuccess { policyLogs = it }
    }

    // --- UI-01 -> UI-02 (DRAFT session) ---

    fun startTransferDraft(loanItem: ActiveLoanItem) {
        draftState = DraftTransferState(loanItem = loanItem)
        route = AppRoute.CreateTransfer
    }

    fun cancelDraftAndReturnHome() {
        draftState = null
        route = AppRoute.StudentHome
        refreshCurrentUserData()
    }

    fun updateReceiverInput(input: String) {
        val draft = draftState ?: return
        draftState = draft.copy(receiverInput = input, lookupOutcome = null)
    }

    fun lookupReceiver(input: String = draftState?.receiverInput ?: "", isQrToken: Boolean = false) {
        val principal = currentPrincipal ?: return
        val draft = draftState ?: return
        val outcome = container.controller.lookupReceiverAndPrecheck(
            token = principal.token,
            loanId = draft.loanItem.loan.loanId,
            studentIdOrQr = input,
            isQrToken = isQrToken
        )
        val updatedReceiverId = outcome.student?.studentId ?: input.removePrefix("HUST-QR:").trim()
        draftState = draft.copy(
            receiverInput = updatedReceiverId,
            lookupOutcome = outcome
        )
        if (route == AppRoute.QrScanner && outcome.student != null) {
            route = AppRoute.CreateTransfer
        } else if (route == AppRoute.QrScanner && !outcome.success) {
            route = AppRoute.CreateTransfer
        }
    }

    fun openQrScanner() {
        route = AppRoute.QrScanner
    }

    fun closeQrScanner() {
        route = AppRoute.CreateTransfer
    }

    fun addPhotoPath(path: String) {
        val draft = draftState ?: return
        if (draft.imagePaths.size >= 2) {
            bannerMessage = "Tối đa 2 ảnh hiện trạng cho mỗi yêu cầu (QT05)."
            return
        }
        draftState = draft.copy(imagePaths = draft.imagePaths + path)
    }

    fun addDemoSamplePhoto() {
        val draft = draftState ?: return
        if (draft.imagePaths.size >= 2) {
            bannerMessage = "Đã đủ tối đa 2 ảnh hiện trạng (QT05)."
            return
        }
        val angle = if (draft.imagePaths.isEmpty()) "Ảnh 1: Bìa trước" else "Ảnh 2: Gáy & trang trong"
        val path = container.evidenceStorage.createSampleEvidencePhoto(
            bookTitle = draft.loanItem.bookCopy.title,
            copyId = draft.loanItem.bookCopy.copyId,
            angleLabel = angle,
            capturedAt = currentNow()
        )
        addPhotoPath(path)
    }

    fun removePhoto(path: String) {
        val draft = draftState ?: return
        draftState = draft.copy(imagePaths = draft.imagePaths.filterNot { it == path })
    }

    fun toggleChecklistItem(item: String) {
        val draft = draftState ?: return
        val next = draft.selectedChecklist.toMutableSet()
        if (!next.add(item)) next.remove(item)
        draftState = draft.copy(selectedChecklist = next)
    }

    fun submitDraftTransfer() {
        val principal = currentPrincipal ?: return
        val draft = draftState ?: return
        val items = draft.imagePaths.map { path ->
            EvidenceUploadItem(
                sourceUriOrPath = path,
                checklist = draft.selectedChecklist.toList()
            )
        }
        val result = container.controller.createTransfer(
            token = principal.token,
            idempotencyKey = draft.idempotencyKey,
            loanId = draft.loanItem.loan.loanId,
            receiverId = draft.receiverInput.trim(),
            checklist = draft.selectedChecklist.toList(),
            images = items
        )

        if (!result.success && result.errorCode == AppErrorCode.UNAUTHORIZED) {
            logout()
            bannerMessage = "401 UNAUTHORIZED: Vui lòng đăng nhập lại SSO."
            return
        }

        // Theo Phụ lục A.7: 400 VALIDATION_ERROR giữ tại UI-02 nếu muốn hoặc chuyển UI-07 cho dễ kiểm chứng kết quả!
        lastResult = result
        lastResultHeadline = if (result.success) "Đã gửi yêu cầu chuyển quyền" else "Không thể gửi yêu cầu"
        retryContext = RetryContext(isAcceptRetry = false)
        if (result.success) {
            draftState = null
        }
        refreshCurrentUserData()
        route = AppRoute.Result
    }

    // --- UI-03 (Chi tiết & Xác nhận) ---

    fun openRequestDetail(requestId: String) {
        val principal = currentPrincipal ?: return
        val detailRes = container.controller.getTransferDetail(principal.token, requestId)
        detailRes.onFailure { err ->
            if (err.message == "UNAUTHORIZED") {
                logout()
                bannerMessage = "401 UNAUTHORIZED: Token hết hạn."
            } else {
                bannerMessage = "403 FORBIDDEN: Bạn không có quyền xem yêu cầu này."
            }
            return
        }
        val detail = detailRes.getOrNull()
        if (detail == null) {
            bannerMessage = "404 RESOURCE_NOT_FOUND: Không tìm thấy yêu cầu $requestId."
            return
        }
        selectedRequestDetail = detail
        route = AppRoute.TransferConfirm(requestId)
    }

    fun acceptSelectedTransfer(
        requestId: String,
        consentVersion: String = "v1.2",
        reuseIdempotencyKey: String? = null
    ) {
        val principal = currentPrincipal ?: return
        val key = reuseIdempotencyKey ?: UUID.randomUUID().toString()
        val result = container.controller.confirmTransfer(
            token = principal.token,
            requestId = requestId,
            accepted = true,
            consentVersion = consentVersion,
            idempotencyKey = key
        )
        lastResult = result
        lastResultHeadline = if (result.success) "Chuyển quyền thành công" else "Xác nhận chưa thành công"
        retryContext = RetryContext(
            isAcceptRetry = true,
            requestId = requestId,
            consentVersion = consentVersion,
            idempotencyKey = key
        )
        refreshCurrentUserData()
        selectedRequestDetail = container.controller.getTransferDetail(principal.token, requestId).getOrNull()
        route = AppRoute.Result
    }

    fun rejectSelectedTransfer(requestId: String, reason: String) {
        val principal = currentPrincipal ?: return
        val result = container.controller.confirmTransfer(
            token = principal.token,
            requestId = requestId,
            accepted = false,
            reason = reason,
            idempotencyKey = UUID.randomUUID().toString()
        )
        lastResult = result
        lastResultHeadline = if (result.success) "Đã từ chối nhận sách" else "Không thể từ chối"
        retryContext = null
        refreshCurrentUserData()
        selectedRequestDetail = container.controller.getTransferDetail(principal.token, requestId).getOrNull()
        route = AppRoute.Result
    }

    fun cancelTransfer(requestId: String) {
        val principal = currentPrincipal ?: return
        val result = container.controller.cancelTransfer(
            token = principal.token,
            requestId = requestId,
            idempotencyKey = UUID.randomUUID().toString()
        )
        lastResult = result
        lastResultHeadline = if (result.success) "Đã hủy yêu cầu chuyển quyền" else "Không thể hủy yêu cầu"
        retryContext = null
        refreshCurrentUserData()
        selectedRequestDetail = container.controller.getTransferDetail(principal.token, requestId).getOrNull()
        route = AppRoute.Result
    }

    fun retryFromResult() {
        val ctx = retryContext
        if (ctx != null && ctx.isAcceptRetry && ctx.requestId != null) {
            acceptSelectedTransfer(
                requestId = ctx.requestId,
                consentVersion = ctx.consentVersion,
                reuseIdempotencyKey = ctx.idempotencyKey
            )
            return
        }
        if (draftState != null) {
            route = AppRoute.CreateTransfer
        } else {
            route = AppRoute.StudentHome
        }
    }

    fun navigateFromResultToHistory() {
        lastResult = null
        studentTab = StudentTab.TRANSFERS
        route = AppRoute.StudentHome
        refreshCurrentUserData()
    }

    fun navigateToStudentHome(tab: StudentTab = StudentTab.LOANS) {
        studentTab = tab
        route = AppRoute.StudentHome
        refreshCurrentUserData()
    }

    // --- Librarian Portal Actions (UI-05, UI-06) ---

    fun updateCustodySearchQuery(query: String) {
        custodySearchQuery = query
        refreshLibrarianData()
    }

    fun updatePolicy(maxTransferCount: Int, timeoutMinutes: Int) {
        val principal = currentPrincipal ?: return
        val res = container.controller.updatePolicy(principal.token, maxTransferCount, timeoutMinutes)
        res.onSuccess {
            currentPolicy = it
            policyLogs = container.transferRepository.findPolicyLogs()
            bannerMessage = "Đã lưu quy tắc mới: tối đa ${it.maxTransferCount} lần, hạn chờ ${it.timeoutMinutes} phút."
        }.onFailure {
            bannerMessage = it.message ?: "Không thể cập nhật quy tắc."
        }
    }

    fun runExpirationSchedulerNow() {
        val expiredCount = container.expirationScheduler.scanAndExpireOverdue()
        refreshCurrentUserData()
        refreshLibrarianData()
        bannerMessage = "Expiration Scheduler đã quét và chuyển $expiredCount yêu cầu quá hạn sang EXPIRED."
    }

    // --- Demo Simulation Lab Controls (Kiểm thử TC06, TC08, TC11, TC12) ---

    fun setCoreDbFailure(enabled: Boolean) {
        simulateCoreDbUnavailable = enabled
        container.faultFlags.simulateCoreDbUnavailable = enabled
        bannerMessage = if (enabled) {
            "Đã bật mô phỏng lỗi CSDL lưu thông lõi (503) — thử xác nhận nhận sách để kiểm chứng NFR2 / TC11."
        } else {
            "Đã khôi phục kết nối CSDL lưu thông lõi."
        }
    }

    fun setNotificationFailure(enabled: Boolean) {
        simulateNotificationError = enabled
        container.faultFlags.simulateNotificationError = enabled
        bannerMessage = if (enabled) {
            "Đã bật mô phỏng lỗi kênh Push/Email — sự kiện sẽ nằm ở hàng đợi Retry Outbox (TC12 / A8)."
        } else {
            "Đã khôi phục kênh Push/Email."
        }
    }

    fun retryPendingOutboxNow() {
        val sent = container.notificationWorker.processPending()
        refreshCurrentUserData()
        bannerMessage = if (simulateNotificationError) {
            "Kênh Push vẫn đang lỗi — NotificationWorker đã tăng retry_count và lên lịch gửi lại."
        } else {
            "NotificationWorker đã xử lý gửi lại thành công $sent thông báo từ Outbox."
        }
    }

    fun toggleStudentCardLock(studentId: String) {
        val st = container.studentLookup.findStudent(studentId) ?: return
        val nextStatus = if (st.cardStatus == CardStatus.ACTIVE) CardStatus.LOCKED else CardStatus.ACTIVE
        container.studentLookup.setCardStatus(studentId, nextStatus)
        refreshCurrentUserData()
        bannerMessage = "Thẻ SV ${st.fullName} ($studentId) chuyển sang ${nextStatus.name}."
    }

    fun advanceSimulatedHours(hours: Long) {
        container.timeProvider.advanceMinutes(hours * 60)
        simulatedTimeOffsetHours = container.timeProvider.getOffsetMinutes() / 60
        refreshCurrentUserData()
        bannerMessage = "Đã tua nhanh đồng hồ hệ thống +$hours giờ (tổng dịch chuyển: +${simulatedTimeOffsetHours}h)."
    }

    fun resetSimulatedTime() {
        container.timeProvider.resetOffset()
        simulatedTimeOffsetHours = 0
        refreshCurrentUserData()
        bannerMessage = "Đã đặt lại đồng hồ hệ thống về thời gian thực."
    }

    fun resetDemoDatabase() {
        container.dbHelper.resetToDemoSeed()
        container.timeProvider.resetOffset()
        container.transferService.clearIdempotencyCache()
        simulatedTimeOffsetHours = 0
        setCoreDbFailure(false)
        setNotificationFailure(false)
        draftState = null
        lastResult = null
        selectedRequestDetail = null
        refreshCurrentUserData()
        refreshLibrarianData()
        bannerMessage = "Đã khôi phục toàn bộ dữ liệu mẫu Thư viện Tạ Quang Bửu."
    }
}
