package hn.hust.library.transfer.infrastructure.notification

import android.content.ContentValues
import hn.hust.library.transfer.application.port.NotificationPort
import hn.hust.library.transfer.application.port.TimeProvider
import hn.hust.library.transfer.domain.model.OutboxNotification
import hn.hust.library.transfer.domain.model.OutboxStatus
import hn.hust.library.transfer.domain.model.TransferEventType
import hn.hust.library.transfer.infrastructure.integration.FaultSimulationFlags
import hn.hust.library.transfer.infrastructure.persistence.TqbDatabaseHelper
import java.time.LocalDateTime

class OutboxNotificationAdapter(
    private val dbHelper: TqbDatabaseHelper
) : NotificationPort {

    override fun enqueue(event: OutboxNotification) {
        dbHelper.writableDatabase.insert(
            "notification_outbox",
            null,
            ContentValues().apply {
                put("event_id", event.eventId)
                put("request_id", event.requestId)
                put("recipient_id", event.recipientId)
                put("event_type", event.eventType.name)
                put("title", event.title)
                put("message", event.message)
                put("status", event.status.name)
                put("retry_count", event.retryCount)
                put("next_retry_at", event.nextRetryAt?.toString())
                put("created_at", event.createdAt.toString())
            }
        )
    }

    override fun fetchPending(): List<OutboxNotification> {
        val list = mutableListOf<OutboxNotification>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT event_id, request_id, recipient_id, event_type, title, message, status, retry_count, next_retry_at, created_at FROM notification_outbox WHERE status IN ('PENDING', 'FAILED') ORDER BY created_at ASC",
            null
        ).use { c ->
            while (c.moveToNext()) list += mapRow(c)
        }
        return list
    }

    override fun fetchForRecipient(recipientId: String): List<OutboxNotification> {
        val list = mutableListOf<OutboxNotification>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT event_id, request_id, recipient_id, event_type, title, message, status, retry_count, next_retry_at, created_at FROM notification_outbox WHERE recipient_id = ? ORDER BY created_at DESC",
            arrayOf(recipientId)
        ).use { c ->
            while (c.moveToNext()) list += mapRow(c)
        }
        return list
    }

    override fun fetchAll(): List<OutboxNotification> {
        val list = mutableListOf<OutboxNotification>()
        dbHelper.readableDatabase.rawQuery(
            "SELECT event_id, request_id, recipient_id, event_type, title, message, status, retry_count, next_retry_at, created_at FROM notification_outbox ORDER BY created_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) list += mapRow(c)
        }
        return list
    }

    override fun markSent(eventId: String) {
        dbHelper.writableDatabase.update(
            "notification_outbox",
            ContentValues().apply {
                put("status", OutboxStatus.SENT.name)
                putNull("next_retry_at")
            },
            "event_id = ?",
            arrayOf(eventId)
        )
    }

    override fun scheduleRetry(eventId: String, nextRetryAt: LocalDateTime) {
        dbHelper.writableDatabase.execSQL(
            "UPDATE notification_outbox SET status = 'FAILED', retry_count = retry_count + 1, next_retry_at = ? WHERE event_id = ?",
            arrayOf(nextRetryAt.toString(), eventId)
        )
    }

    private fun mapRow(c: android.database.Cursor) = OutboxNotification(
        eventId = c.getString(0),
        requestId = c.getString(1),
        recipientId = c.getString(2),
        eventType = TransferEventType.valueOf(c.getString(3)),
        title = c.getString(4),
        message = c.getString(5),
        status = OutboxStatus.valueOf(c.getString(6)),
        retryCount = c.getInt(7),
        nextRetryAt = c.getString(8)?.let { LocalDateTime.parse(it) },
        createdAt = LocalDateTime.parse(c.getString(9))
    )
}

/**
 * Tiến trình nền xử lý hàng đợi Transactional Outbox (Bảng 4.4, 4.13, A8 / TC12).
 * Khi lỗi kênh Push/Email, chỉ scheduleRetry() mà tuyệt đối không rollback giao dịch chuyển quyền.
 */
class NotificationWorker(
    private val notificationPort: NotificationPort,
    private val faultFlags: FaultSimulationFlags,
    private val timeProvider: TimeProvider
) {
    fun processPending(): Int {
        val pending = notificationPort.fetchPending()
        var sentCount = 0
        for (event in pending) {
            if (faultFlags.simulateNotificationError) {
                notificationPort.scheduleRetry(event.eventId, timeProvider.now().plusMinutes(1))
            } else {
                notificationPort.markSent(event.eventId)
                sentCount++
            }
        }
        return sentCount
    }
}
