package hn.hust.library.transfer.application.transfer

import hn.hust.library.transfer.application.port.EvidenceUploadItem
import hn.hust.library.transfer.domain.model.TransferStatus
import java.time.LocalDateTime

/**
 * Ánh xạ mã lỗi chuẩn theo Bảng 4.21 và Phụ lục A.7.
 */
enum class AppErrorCode(val httpStatus: Int, val defaultTitle: String) {
    VALIDATION_ERROR(400, "Dữ liệu không hợp lệ"),
    UNAUTHORIZED(401, "Phiên đăng nhập hết hạn"),
    FORBIDDEN(403, "Không có quyền thực hiện"),
    RESOURCE_NOT_FOUND(404, "Không tìm thấy dữ liệu"),
    PENDING_TRANSFER_EXISTS(409, "Đã có yêu cầu đang chờ"),
    TRANSFER_CONFLICT(409, "Xung đột cập nhật đồng thời"),
    TRANSFER_EXPIRED(410, "Yêu cầu đã hết thời hạn"),
    NOT_ELIGIBLE(422, "Không đủ điều kiện chuyển quyền"),
    CIRCULATION_CORE_UNAVAILABLE(503, "Hệ thống thư viện đang bận")
}

data class CreateTransferCommand(
    val authToken: String,
    val idempotencyKey: String,
    val loanId: String,
    val receiverId: String,
    val checklist: List<String>,
    val images: List<EvidenceUploadItem>
)

data class TransferResult(
    val success: Boolean,
    val requestId: String? = null,
    val recordId: String? = null,
    val status: TransferStatus? = null,
    val expiresAt: LocalDateTime? = null,
    val errorCode: AppErrorCode? = null,
    val message: String,
    val details: List<String> = emptyList(),
    val idempotencyKey: String? = null
) {
    companion object {
        fun ok(
            message: String,
            requestId: String? = null,
            recordId: String? = null,
            status: TransferStatus? = null,
            expiresAt: LocalDateTime? = null,
            idempotencyKey: String? = null
        ) = TransferResult(
            success = true,
            requestId = requestId,
            recordId = recordId,
            status = status,
            expiresAt = expiresAt,
            message = message,
            idempotencyKey = idempotencyKey
        )

        fun error(
            code: AppErrorCode,
            message: String,
            details: List<String> = emptyList(),
            requestId: String? = null,
            status: TransferStatus? = null,
            idempotencyKey: String? = null
        ) = TransferResult(
            success = false,
            requestId = requestId,
            status = status,
            errorCode = code,
            message = message,
            details = details,
            idempotencyKey = idempotencyKey
        )
    }
}
