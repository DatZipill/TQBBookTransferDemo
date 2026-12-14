package hn.hust.library.transfer.domain.model

/**
 * Các hằng số và kiểu liệt kê chuẩn theo Phụ lục A.1 và Hình 4.15.
 * Lưu ý: DRAFT chỉ tồn tại trên phiên UI soạn thảo, không lưu vào CSDL.
 */
enum class TransferStatus {
    PENDING,
    COMPLETED,
    REJECTED,
    EXPIRED,
    CANCELLED
}

enum class TransferEventType {
    TransferCreated,
    TransferCompleted,
    TransferRejected,
    TransferExpired,
    TransferCancelled
}

enum class UserRole {
    STUDENT,
    LIBRARIAN
}

enum class CardStatus {
    ACTIVE,
    LOCKED
}

enum class ReservationStatus {
    NONE,
    RESERVED
}

enum class LoanStatus {
    ACTIVE,
    RETURNED
}

enum class OutboxStatus {
    PENDING,
    SENT,
    FAILED
}
