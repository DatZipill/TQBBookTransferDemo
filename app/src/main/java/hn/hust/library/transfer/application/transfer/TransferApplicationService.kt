package hn.hust.library.transfer.application.transfer

import hn.hust.library.transfer.application.eligibility.TransferEligibilityService
import hn.hust.library.transfer.application.port.CirculationGateway
import hn.hust.library.transfer.application.port.EvidenceStorage
import hn.hust.library.transfer.application.port.NotificationPort
import hn.hust.library.transfer.application.port.StudentLookup
import hn.hust.library.transfer.application.port.TimeProvider
import hn.hust.library.transfer.application.port.TransferRepository
import hn.hust.library.transfer.domain.model.ConditionEvidence
import hn.hust.library.transfer.domain.model.Loan
import hn.hust.library.transfer.domain.model.OutboxNotification
import hn.hust.library.transfer.domain.model.OutboxStatus
import hn.hust.library.transfer.domain.model.TransferConfirmation
import hn.hust.library.transfer.domain.model.TransferEventType
import hn.hust.library.transfer.domain.model.TransferRequest
import hn.hust.library.transfer.domain.model.TransferStatus
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Điều phối toàn bộ vòng đời chuyển quyền (Submit, Accept, Reject, Cancel, Expire).
 * Áp dụng đúng quy tắc giao dịch NFR2, Idempotency và Transactional Outbox (Bảng 4.13, 4.14, 4.15).
 */
class TransferApplicationService(
    private val eligibilityService: TransferEligibilityService,
    private val transferRepository: TransferRepository,
    private val circulationGateway: CirculationGateway,
    private val studentLookup: StudentLookup,
    private val evidenceStorage: EvidenceStorage,
    private val notificationPort: NotificationPort,
    private val timeProvider: TimeProvider,
    private val onAfterOutboxWritten: (() -> Unit)? = null
) {
    private val idempotencyCache = ConcurrentHashMap<String, TransferResult>()

    fun clearIdempotencyCache() {
        idempotencyCache.clear()
    }

    fun calculateProposedNewDueDate(loan: Loan, today: LocalDate): LocalDate {
        val minNewDue = today.plusDays(14)
        return if (loan.dueDate.isAfter(minNewDue)) loan.dueDate else minNewDue
    }

    fun submitTransfer(cmd: CreateTransferCommand, senderId: String): TransferResult {
        idempotencyCache[cmd.idempotencyKey]?.let { return it }

        if (cmd.receiverId.isBlank()) {
            return TransferResult.error(
                code = AppErrorCode.VALIDATION_ERROR,
                message = "Vui lòng nhập MSSV hoặc quét mã QR người nhận."
            )
        }
        if (cmd.receiverId.trim() == senderId) {
            return TransferResult.error(
                code = AppErrorCode.VALIDATION_ERROR,
                message = "Người nhận không hợp lệ: không thể chuyển quyền cho chính mình.",
                details = listOf("QT04")
            )
        }
        if (cmd.images.isEmpty() || cmd.images.size > 2) {
            return TransferResult.error(
                code = AppErrorCode.VALIDATION_ERROR,
                message = "Yêu cầu phải kèm tối thiểu 1 ảnh và tối đa 2 ảnh hiện trạng sách.",
                details = listOf("QT05")
            )
        }

        val loan = circulationGateway.findLoan(cmd.loanId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy khoản mượn ${cmd.loanId}."
            )
        val copy = circulationGateway.findBookCopy(loan.copyId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy bản sách ${loan.copyId}."
            )
        val sender = studentLookup.findStudent(senderId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy tài khoản người gửi $senderId."
            )
        val receiver = studentLookup.findStudent(cmd.receiverId.trim())
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy sinh viên nhận có MSSV '${cmd.receiverId.trim()}'."
            )

        if (transferRepository.hasPendingForLoan(loan.loanId)) {
            return TransferResult.error(
                code = AppErrorCode.PENDING_TRANSFER_EXISTS,
                message = "Cuốn sách '${copy.title}' đã có một yêu cầu chuyển đang ở trạng thái Chờ xác nhận."
            )
        }

        val policy = transferRepository.findPolicy()
        val receiverLoans = circulationGateway.findActiveLoansByHolder(receiver.studentId)
        val check = eligibilityService.checkEligibility(
            loan = loan,
            copy = copy,
            sender = sender,
            receiver = receiver,
            receiverActiveLoans = receiverLoans,
            policy = policy,
            hasOtherPendingTransfer = false,
            today = timeProvider.today()
        )
        if (!check.eligible) {
            return TransferResult.error(
                code = AppErrorCode.NOT_ELIGIBLE,
                message = check.summaryMessage,
                details = check.ruleCodes
            )
        }

        val now = timeProvider.now()
        val requestId = generateRequestId(now)
        val storedPaths = evidenceStorage.store(requestId, cmd.images, now)
        val evidences = storedPaths.mapIndexed { idx, path ->
            ConditionEvidence(
                evidenceId = "EV-${requestId.takeLast(6)}-${idx + 1}",
                requestId = requestId,
                imageRef = path,
                checklist = cmd.checklist,
                capturedAt = now
            )
        }

        val expiresAt = now.plusMinutes(policy.timeoutMinutes.toLong())
        val request = TransferRequest(
            requestId = requestId,
            loanId = loan.loanId,
            senderId = sender.studentId,
            receiverId = receiver.studentId,
            status = TransferStatus.PENDING,
            createdAt = now,
            expiresAt = expiresAt,
            version = 0,
            evidences = evidences
        )

        val outboxEvent = createOutboxEvent(
            requestId = requestId,
            recipientId = receiver.studentId,
            type = TransferEventType.TransferCreated,
            title = "Yêu cầu nhận sách mới: ${copy.title}",
            message = "${sender.fullName} (${sender.studentId}) muốn chuyển quyền mượn '${copy.title} (${copy.copyId})'. Vui lòng kiểm tra ảnh và xác nhận trước ${formatTime(expiresAt)}.",
            now = now
        )

        val saveResult = transferRepository.saveNewTransfer(request, listOf(outboxEvent))
        if (!saveResult.success) {
            val code = if (saveResult.conflict) AppErrorCode.PENDING_TRANSFER_EXISTS else AppErrorCode.CIRCULATION_CORE_UNAVAILABLE
            return TransferResult.error(code = code, message = saveResult.message)
        }

        onAfterOutboxWritten?.invoke()

        val ok = TransferResult.ok(
            message = "Đã gửi yêu cầu chuyển quyền tới ${receiver.fullName} (${receiver.studentId}). Chờ xác nhận trong ${policy.timeoutMinutes / 60} giờ.",
            requestId = requestId,
            status = TransferStatus.PENDING,
            expiresAt = expiresAt,
            idempotencyKey = cmd.idempotencyKey
        )
        idempotencyCache[cmd.idempotencyKey] = ok
        return ok
    }

    fun acceptTransfer(
        requestId: String,
        receiverId: String,
        consentAccepted: Boolean,
        consentVersion: String,
        idempotencyKey: String
    ): TransferResult {
        idempotencyCache[idempotencyKey]?.let { return it }

        if (!consentAccepted || consentVersion.isBlank()) {
            return TransferResult.error(
                code = AppErrorCode.VALIDATION_ERROR,
                message = "Bạn phải tích chọn cam kết trách nhiệm trước khi xác nhận nhận sách.",
                details = listOf("QT05"),
                requestId = requestId
            )
        }

        val existing = transferRepository.findById(requestId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy yêu cầu chuyển quyền $requestId."
            )

        if (existing.receiverId != receiverId) {
            return TransferResult.error(
                code = AppErrorCode.FORBIDDEN,
                message = "Chỉ người nhận được chỉ định mới có quyền xác nhận yêu cầu này.",
                requestId = requestId
            )
        }

        if (existing.status == TransferStatus.EXPIRED) {
            return TransferResult.error(
                code = AppErrorCode.TRANSFER_EXPIRED,
                message = "Yêu cầu chuyển quyền đã hết thời hạn xác nhận (EXPIRED).",
                requestId = requestId,
                status = TransferStatus.EXPIRED
            )
        }

        if (existing.status != TransferStatus.PENDING) {
            return TransferResult.error(
                code = AppErrorCode.TRANSFER_CONFLICT,
                message = "Yêu cầu đã chuyển sang trạng thái ${existing.status}, không thể xác nhận lại.",
                requestId = requestId,
                status = existing.status
            )
        }

        val now = timeProvider.now()
        // Lazy expire (A4 / TC08 / Bảng 4.21): nếu now > expiresAt thì đóng yêu cầu -> EXPIRED và trả 410
        if (now.isAfter(existing.expiresAt)) {
            val expiredReq = existing.expire(now)
            val copy = circulationGateway.findLoan(existing.loanId)?.let { circulationGateway.findBookCopy(it.copyId) }
            val title = copy?.title ?: existing.loanId
            val events = listOf(
                createOutboxEvent(
                    requestId = existing.requestId,
                    recipientId = existing.senderId,
                    type = TransferEventType.TransferExpired,
                    title = "Yêu cầu chuyển quyền đã quá hạn",
                    message = "Yêu cầu chuyển sách '$title' cho ${existing.receiverId} đã quá hạn xác nhận. Sách vẫn thuộc bạn.",
                    now = now
                ),
                createOutboxEvent(
                    requestId = existing.requestId,
                    recipientId = existing.receiverId,
                    type = TransferEventType.TransferExpired,
                    title = "Yêu cầu nhận sách đã quá hạn",
                    message = "Yêu cầu nhận sách '$title' đã quá thời hạn xác nhận.",
                    now = now
                )
            )
            transferRepository.saveTransition(expiredReq, events)
            onAfterOutboxWritten?.invoke()
            return TransferResult.error(
                code = AppErrorCode.TRANSFER_EXPIRED,
                message = "Yêu cầu đã quá thời hạn xác nhận (${formatTime(existing.expiresAt)}). Hệ thống đã đóng yêu cầu (EXPIRED).",
                requestId = requestId,
                status = TransferStatus.EXPIRED
            )
        }

        // Tái kiểm tra điều kiện QT01 - QT04 tại thời điểm xác nhận (A2 / TC06)
        val loan = circulationGateway.findLoan(existing.loanId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy khoản mượn gốc ${existing.loanId}.",
                requestId = requestId
            )
        val copy = circulationGateway.findBookCopy(loan.copyId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy bản sách ${loan.copyId}.",
                requestId = requestId
            )
        val sender = studentLookup.findStudent(existing.senderId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy thông tin người gửi ${existing.senderId}.",
                requestId = requestId
            )
        val receiver = studentLookup.findStudent(existing.receiverId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy thông tin người nhận ${existing.receiverId}.",
                requestId = requestId
            )

        val policy = transferRepository.findPolicy()
        val receiverLoans = circulationGateway.findActiveLoansByHolder(receiver.studentId)
        val recheck = eligibilityService.checkEligibility(
            loan = loan,
            copy = copy,
            sender = sender,
            receiver = receiver,
            receiverActiveLoans = receiverLoans,
            policy = policy,
            hasOtherPendingTransfer = false,
            today = now.toLocalDate()
        )
        if (!recheck.eligible) {
            // Bảng 6.3 & UC04 5a: giữ nguyên PENDING, không đổi người mượn, báo lý do
            return TransferResult.error(
                code = AppErrorCode.NOT_ELIGIBLE,
                message = "Tái kiểm tra khi xác nhận không đạt (yêu cầu giữ nguyên PENDING):\n${recheck.summaryMessage}",
                details = recheck.ruleCodes,
                requestId = requestId,
                status = TransferStatus.PENDING
            )
        }

        val newDueDate = calculateProposedNewDueDate(loan, now.toLocalDate())
        val confirmation = TransferConfirmation(
            confirmationId = "CNF-${UUID.randomUUID().toString().take(8).uppercase()}",
            requestId = existing.requestId,
            receiverId = receiver.studentId,
            accepted = true,
            rejectReason = null,
            consentVersion = consentVersion,
            confirmedAt = now
        )
        val recordId = generateRecordId(now)
        val (completedRequest, record) = existing.accept(confirmation, recordId, now)
        loan.transferTo(receiver.studentId, newDueDate)

        // NFR2: Thực hiện đổi người mượn nguyên tử tại CSDL lõi TRƯỚC; chỉ khi thành công mới lưu COMPLETED
        val coreUpdate = circulationGateway.atomicReassign(
            loanId = loan.loanId,
            oldHolderId = existing.senderId,
            newHolderId = existing.receiverId,
            newDueDate = newDueDate
        )
        if (coreUpdate.unavailable) {
            return TransferResult.error(
                code = AppErrorCode.CIRCULATION_CORE_UNAVAILABLE,
                message = "Hệ thống lưu thông lõi đang bận hoặc mất kết nối. Yêu cầu vẫn giữ ở trạng thái PENDING, quyền mượn chưa thay đổi.",
                requestId = requestId,
                status = TransferStatus.PENDING,
                idempotencyKey = idempotencyKey
            )
        }
        if (coreUpdate.conflict || !coreUpdate.success) {
            return TransferResult.error(
                code = AppErrorCode.TRANSFER_CONFLICT,
                message = coreUpdate.message.ifBlank { "Xung đột cập nhật đồng thời trên lượt mượn." },
                requestId = requestId,
                status = existing.status
            )
        }

        val outboxEvents = listOf(
            createOutboxEvent(
                requestId = existing.requestId,
                recipientId = existing.senderId,
                type = TransferEventType.TransferCompleted,
                title = "Chuyển quyền thành công: ${copy.title}",
                message = "${receiver.fullName} (${receiver.studentId}) đã xác nhận nhận sách '${copy.title}'. Biên bản ${record.recordId}. Trách nhiệm của bạn đã chấm dứt.",
                now = now
            ),
            createOutboxEvent(
                requestId = existing.requestId,
                recipientId = existing.receiverId,
                type = TransferEventType.TransferCompleted,
                title = "Nhận quyền mượn thành công: ${copy.title}",
                message = "Bạn chính thức đứng tên mượn '${copy.title} (${copy.copyId})'. Hạn trả mới: ${newDueDate.format(DATE_FMT)}. Biên bản ${record.recordId}.",
                now = now
            )
        )

        val saveResult = transferRepository.saveTransition(completedRequest, outboxEvents)
        if (!saveResult.success) {
            return TransferResult.error(
                code = if (saveResult.conflict) AppErrorCode.TRANSFER_CONFLICT else AppErrorCode.CIRCULATION_CORE_UNAVAILABLE,
                message = saveResult.message,
                requestId = requestId
            )
        }

        onAfterOutboxWritten?.invoke()

        val result = TransferResult.ok(
            message = "Chuyển quyền mượn thành công! Biên bản ${record.recordId} đã được lập và khóa chỉnh sửa.",
            requestId = completedRequest.requestId,
            recordId = record.recordId,
            status = TransferStatus.COMPLETED,
            idempotencyKey = idempotencyKey
        )
        idempotencyCache[idempotencyKey] = result
        return result
    }

    fun rejectTransfer(
        requestId: String,
        receiverId: String,
        reason: String,
        idempotencyKey: String
    ): TransferResult {
        idempotencyCache[idempotencyKey]?.let { return it }

        val existing = transferRepository.findById(requestId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy yêu cầu $requestId."
            )

        if (existing.receiverId != receiverId) {
            return TransferResult.error(
                code = AppErrorCode.FORBIDDEN,
                message = "Chỉ người nhận mới có quyền từ chối yêu cầu này.",
                requestId = requestId
            )
        }

        if (existing.status != TransferStatus.PENDING) {
            return TransferResult.error(
                code = AppErrorCode.TRANSFER_CONFLICT,
                message = "Yêu cầu đang ở trạng thái ${existing.status}, không thể từ chối.",
                requestId = requestId,
                status = existing.status
            )
        }

        val cleanReason = reason.trim()
        if (cleanReason.isEmpty()) {
            return TransferResult.error(
                code = AppErrorCode.VALIDATION_ERROR,
                message = "Vui lòng nhập lý do từ chối nhận sách.",
                requestId = requestId
            )
        }

        val now = timeProvider.now()
        val confirmation = TransferConfirmation(
            confirmationId = "CNF-${UUID.randomUUID().toString().take(8).uppercase()}",
            requestId = existing.requestId,
            receiverId = receiverId,
            accepted = false,
            rejectReason = cleanReason,
            consentVersion = null,
            confirmedAt = now
        )
        val rejected = existing.reject(confirmation)
        val copy = circulationGateway.findLoan(existing.loanId)?.let { circulationGateway.findBookCopy(it.copyId) }
        val title = copy?.title ?: existing.loanId

        val events = listOf(
            createOutboxEvent(
                requestId = existing.requestId,
                recipientId = existing.senderId,
                type = TransferEventType.TransferRejected,
                title = "Yêu cầu chuyển quyền bị từ chối",
                message = "Người nhận ${existing.receiverId} đã từ chối nhận sách '$title'. Lý do: $cleanReason. Sách vẫn thuộc trách nhiệm của bạn.",
                now = now
            ),
            createOutboxEvent(
                requestId = existing.requestId,
                recipientId = existing.receiverId,
                type = TransferEventType.TransferRejected,
                title = "Đã từ chối nhận sách",
                message = "Bạn đã từ chối nhận sách '$title' (Lý do: $cleanReason).",
                now = now
            )
        )

        val saveResult = transferRepository.saveTransition(rejected, events)
        if (!saveResult.success) {
            return TransferResult.error(
                code = AppErrorCode.TRANSFER_CONFLICT,
                message = saveResult.message,
                requestId = requestId
            )
        }

        onAfterOutboxWritten?.invoke()

        val ok = TransferResult.ok(
            message = "Đã từ chối yêu cầu chuyển quyền. Quyền mượn vẫn thuộc về người gửi.",
            requestId = rejected.requestId,
            status = TransferStatus.REJECTED,
            idempotencyKey = idempotencyKey
        )
        idempotencyCache[idempotencyKey] = ok
        return ok
    }

    fun cancelTransfer(
        requestId: String,
        senderId: String,
        idempotencyKey: String
    ): TransferResult {
        idempotencyCache[idempotencyKey]?.let { return it }

        val existing = transferRepository.findById(requestId)
            ?: return TransferResult.error(
                code = AppErrorCode.RESOURCE_NOT_FOUND,
                message = "Không tìm thấy yêu cầu $requestId."
            )

        if (existing.senderId != senderId) {
            return TransferResult.error(
                code = AppErrorCode.FORBIDDEN,
                message = "Chỉ người gửi mới có quyền hủy yêu cầu này.",
                requestId = requestId
            )
        }

        if (existing.status != TransferStatus.PENDING) {
            return TransferResult.error(
                code = AppErrorCode.TRANSFER_CONFLICT,
                message = "Chỉ có thể hủy yêu cầu đang ở trạng thái PENDING (hiện tại: ${existing.status}).",
                requestId = requestId,
                status = existing.status
            )
        }

        val now = timeProvider.now()
        val cancelled = existing.cancel(senderId)
        val copy = circulationGateway.findLoan(existing.loanId)?.let { circulationGateway.findBookCopy(it.copyId) }
        val title = copy?.title ?: existing.loanId

        val events = listOf(
            createOutboxEvent(
                requestId = existing.requestId,
                recipientId = existing.receiverId,
                type = TransferEventType.TransferCancelled,
                title = "Yêu cầu chuyển sách đã bị hủy",
                message = "Người gửi ${existing.senderId} đã hủy yêu cầu chuyển sách '$title'.",
                now = now
            ),
            createOutboxEvent(
                requestId = existing.requestId,
                recipientId = existing.senderId,
                type = TransferEventType.TransferCancelled,
                title = "Đã hủy yêu cầu chuyển quyền",
                message = "Bạn đã hủy yêu cầu chuyển sách '$title'. Sách vẫn đứng tên bạn.",
                now = now
            )
        )

        val saveResult = transferRepository.saveTransition(cancelled, events)
        if (!saveResult.success) {
            return TransferResult.error(
                code = AppErrorCode.TRANSFER_CONFLICT,
                message = saveResult.message,
                requestId = requestId
            )
        }

        onAfterOutboxWritten?.invoke()

        val ok = TransferResult.ok(
            message = "Đã hủy yêu cầu chuyển quyền. Khoản mượn vẫn thuộc trách nhiệm của bạn.",
            requestId = cancelled.requestId,
            status = TransferStatus.CANCELLED,
            idempotencyKey = idempotencyKey
        )
        idempotencyCache[idempotencyKey] = ok
        return ok
    }

    fun expireTransfer(requestId: String): TransferResult {
        val existing = transferRepository.findById(requestId)
            ?: return TransferResult.error(AppErrorCode.RESOURCE_NOT_FOUND, "Không tìm thấy yêu cầu $requestId.")

        if (existing.status != TransferStatus.PENDING) {
            return TransferResult.error(
                code = AppErrorCode.TRANSFER_CONFLICT,
                message = "Yêu cầu không còn ở trạng thái PENDING.",
                requestId = requestId,
                status = existing.status
            )
        }

        val now = timeProvider.now()
        if (!now.isAfter(existing.expiresAt)) {
            return TransferResult.error(
                code = AppErrorCode.VALIDATION_ERROR,
                message = "Yêu cầu chưa quá hạn xác nhận.",
                requestId = requestId,
                status = TransferStatus.PENDING
            )
        }

        val expired = existing.expire(now)
        val copy = circulationGateway.findLoan(existing.loanId)?.let { circulationGateway.findBookCopy(it.copyId) }
        val title = copy?.title ?: existing.loanId
        val events = listOf(
            createOutboxEvent(
                requestId = existing.requestId,
                recipientId = existing.senderId,
                type = TransferEventType.TransferExpired,
                title = "Yêu cầu chuyển quyền đã quá hạn",
                message = "Yêu cầu chuyển sách '$title' đã quá thời hạn xác nhận. Quyền mượn vẫn thuộc bạn.",
                now = now
            ),
            createOutboxEvent(
                requestId = existing.requestId,
                recipientId = existing.receiverId,
                type = TransferEventType.TransferExpired,
                title = "Yêu cầu nhận sách đã quá hạn",
                message = "Yêu cầu nhận sách '$title' đã hết hạn xác nhận.",
                now = now
            )
        )
        val saveResult = transferRepository.saveTransition(expired, events)
        if (!saveResult.success) {
            return TransferResult.error(AppErrorCode.TRANSFER_CONFLICT, saveResult.message, requestId = requestId)
        }
        onAfterOutboxWritten?.invoke()
        return TransferResult.ok(
            message = "Đã chuyển yêu cầu $requestId sang EXPIRED.",
            requestId = requestId,
            status = TransferStatus.EXPIRED
        )
    }

    private fun createOutboxEvent(
        requestId: String,
        recipientId: String,
        type: TransferEventType,
        title: String,
        message: String,
        now: LocalDateTime
    ) = OutboxNotification(
        eventId = "EVT-${UUID.randomUUID().toString().take(8).uppercase()}",
        requestId = requestId,
        recipientId = recipientId,
        eventType = type,
        title = title,
        message = message,
        status = OutboxStatus.PENDING,
        retryCount = 0,
        nextRetryAt = null,
        createdAt = now
    )

    private fun generateRequestId(now: LocalDateTime): String {
        val datePart = now.format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        return "TR-$datePart-${UUID.randomUUID().toString().take(4).uppercase()}"
    }

    private fun generateRecordId(now: LocalDateTime): String {
        val datePart = now.format(DateTimeFormatter.ofPattern("yyyyMMdd"))
        return "REC-$datePart-${UUID.randomUUID().toString().take(4).uppercase()}"
    }

    private fun formatTime(dt: LocalDateTime): String =
        dt.format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy"))

    companion object {
        private val DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    }
}

class ExpirationScheduler(
    private val transferRepository: TransferRepository,
    private val transferApplicationService: TransferApplicationService,
    private val timeProvider: TimeProvider
) {
    /**
     * Quét định kỳ các yêu cầu PENDING đã quá expiresAt và kích hoạt expireTransfer() (Bảng 4.4 & 4.5).
     */
    fun scanAndExpireOverdue(): Int {
        val now = timeProvider.now()
        val overdue = transferRepository.findAllPending().filter { now.isAfter(it.expiresAt) }
        var count = 0
        for (req in overdue) {
            val res = transferApplicationService.expireTransfer(req.requestId)
            if (res.success) count++
        }
        return count
    }
}
