package hn.hust.library.transfer.infrastructure.persistence

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import hn.hust.library.transfer.application.port.SaveResult
import hn.hust.library.transfer.application.port.TransferRepository
import hn.hust.library.transfer.domain.model.ConditionEvidence
import hn.hust.library.transfer.domain.model.OutboxNotification
import hn.hust.library.transfer.domain.model.PolicyAuditLog
import hn.hust.library.transfer.domain.model.TransferConfirmation
import hn.hust.library.transfer.domain.model.TransferPolicy
import hn.hust.library.transfer.domain.model.TransferRecord
import hn.hust.library.transfer.domain.model.TransferRequest
import hn.hust.library.transfer.domain.model.TransferStatus
import org.json.JSONArray
import java.time.LocalDateTime

class SqliteTransferRepository(
    private val dbHelper: TqbDatabaseHelper
) : TransferRepository {

    override fun saveNewTransfer(
        request: TransferRequest,
        outboxEvents: List<OutboxNotification>
    ): SaveResult {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            if (hasPendingInternal(db, request.loanId)) {
                return SaveResult(
                    success = false,
                    conflict = true,
                    message = "Khoản mượn đã có một yêu cầu chuyển quyền ở trạng thái PENDING."
                )
            }
            val rowId = db.insert(
                "transfer_requests",
                null,
                ContentValues().apply {
                    put("request_id", request.requestId)
                    put("loan_id", request.loanId)
                    put("sender_id", request.senderId)
                    put("receiver_id", request.receiverId)
                    put("status", request.status.name)
                    put("created_at", request.createdAt.toString())
                    put("expires_at", request.expiresAt.toString())
                    put("version", request.version)
                    put("reject_reason", request.rejectReason)
                }
            )
            if (rowId == -1L) {
                return SaveResult(
                    success = false,
                    conflict = true,
                    message = "Xung đột ràng buộc duy nhất (ux_one_pending_per_loan)."
                )
            }

            request.evidences.forEach { ev ->
                db.insertOrThrow(
                    "condition_evidences",
                    null,
                    ContentValues().apply {
                        put("evidence_id", ev.evidenceId)
                        put("request_id", ev.requestId)
                        put("image_url", ev.imageRef)
                        put("checklist_json", JSONArray(ev.checklist).toString())
                        put("captured_at", ev.capturedAt.toString())
                    }
                )
            }

            insertOutboxBatch(db, outboxEvents)
            db.setTransactionSuccessful()
            return SaveResult(success = true)
        } catch (ex: Exception) {
            return SaveResult(success = false, conflict = true, message = ex.message ?: "Lỗi lưu yêu cầu")
        } finally {
            db.endTransaction()
        }
    }

    override fun saveTransition(
        request: TransferRequest,
        outboxEvents: List<OutboxNotification>
    ): SaveResult {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val expectedOldVersion = (request.version - 1).coerceAtLeast(0)
            val updatedRows = db.update(
                "transfer_requests",
                ContentValues().apply {
                    put("status", request.status.name)
                    put("version", request.version)
                    put("reject_reason", request.rejectReason)
                },
                "request_id = ? AND version = ?",
                arrayOf(request.requestId, expectedOldVersion.toString())
            )
            if (updatedRows == 0) {
                return SaveResult(
                    success = false,
                    conflict = true,
                    message = "Xung đột Optimistic Lock trên yêu cầu ${request.requestId}."
                )
            }

            request.confirmation?.let { cnf ->
                db.insertWithOnConflict(
                    "transfer_confirmations",
                    null,
                    ContentValues().apply {
                        put("confirmation_id", cnf.confirmationId)
                        put("request_id", cnf.requestId)
                        put("receiver_id", cnf.receiverId)
                        put("accepted", if (cnf.accepted) 1 else 0)
                        put("reject_reason", cnf.rejectReason)
                        put("consent_version", cnf.consentVersion)
                        put("confirmed_at", cnf.confirmedAt.toString())
                    },
                    SQLiteDatabase.CONFLICT_ABORT
                )
            }

            request.record?.let { rec ->
                db.insertWithOnConflict(
                    "transfer_records",
                    null,
                    ContentValues().apply {
                        put("record_id", rec.recordId)
                        put("request_id", rec.requestId)
                        put("loan_id", rec.loanId)
                        put("old_holder_id", rec.oldHolderId)
                        put("new_holder_id", rec.newHolderId)
                        put("effective_at", rec.effectiveAt.toString())
                    },
                    SQLiteDatabase.CONFLICT_ABORT
                )
            }

            insertOutboxBatch(db, outboxEvents)
            db.setTransactionSuccessful()
            return SaveResult(success = true)
        } catch (ex: Exception) {
            return SaveResult(success = false, conflict = true, message = ex.message ?: "Lỗi cập nhật giao dịch")
        } finally {
            db.endTransaction()
        }
    }

    override fun findById(requestId: String): TransferRequest? {
        val db = dbHelper.readableDatabase
        return queryRequests(db, "request_id = ?", arrayOf(requestId)).firstOrNull()
    }

    override fun hasPendingForLoan(loanId: String): Boolean =
        hasPendingInternal(dbHelper.readableDatabase, loanId)

    override fun findAllPending(): List<TransferRequest> =
        queryRequests(dbHelper.readableDatabase, "status = 'PENDING'", emptyArray())

    override fun findForStudent(studentId: String): List<TransferRequest> =
        queryRequests(
            dbHelper.readableDatabase,
            "sender_id = ? OR receiver_id = ?",
            arrayOf(studentId, studentId)
        )

    override fun findRecordsForCopyOrLoan(loanIds: List<String>): List<TransferRecord> {
        if (loanIds.isEmpty()) return emptyList()
        val db = dbHelper.readableDatabase
        val placeholders = loanIds.joinToString(",") { "?" }
        val result = mutableListOf<TransferRecord>()
        db.rawQuery(
            "SELECT record_id, request_id, loan_id, old_holder_id, new_holder_id, effective_at FROM transfer_records WHERE loan_id IN ($placeholders) ORDER BY effective_at ASC",
            loanIds.toTypedArray()
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += TransferRecord(
                    recordId = cursor.getString(0),
                    requestId = cursor.getString(1),
                    loanId = cursor.getString(2),
                    oldHolderId = cursor.getString(3),
                    newHolderId = cursor.getString(4),
                    effectiveAt = LocalDateTime.parse(cursor.getString(5))
                )
            }
        }
        return result
    }

    override fun findRequestsByLoanIds(loanIds: List<String>): List<TransferRequest> {
        if (loanIds.isEmpty()) return emptyList()
        val placeholders = loanIds.joinToString(",") { "?" }
        return queryRequests(
            dbHelper.readableDatabase,
            "loan_id IN ($placeholders)",
            loanIds.toTypedArray()
        )
    }

    override fun findPolicy(): TransferPolicy {
        val db = dbHelper.readableDatabase
        db.rawQuery(
            "SELECT policy_id, max_transfer_count, timeout_minutes, updated_by, updated_at FROM transfer_policies WHERE policy_id = 1",
            null
        ).use { c ->
            if (c.moveToFirst()) {
                return TransferPolicy(
                    policyId = c.getInt(0),
                    maxTransferCount = c.getInt(1),
                    timeoutMinutes = c.getInt(2),
                    updatedBy = c.getString(3),
                    updatedAt = c.getString(4)?.let { LocalDateTime.parse(it) }
                )
            }
        }
        return TransferPolicy()
    }

    override fun savePolicy(policy: TransferPolicy, auditLog: PolicyAuditLog) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.insertWithOnConflict(
                "transfer_policies",
                null,
                ContentValues().apply {
                    put("policy_id", policy.policyId)
                    put("max_transfer_count", policy.maxTransferCount)
                    put("timeout_minutes", policy.timeoutMinutes)
                    put("updated_by", policy.updatedBy)
                    put("updated_at", policy.updatedAt?.toString())
                },
                SQLiteDatabase.CONFLICT_REPLACE
            )
            db.insert(
                "policy_audit_logs",
                null,
                ContentValues().apply {
                    put("log_id", auditLog.logId)
                    put("max_transfer_count", auditLog.maxTransferCount)
                    put("timeout_minutes", auditLog.timeoutMinutes)
                    put("updated_by", auditLog.updatedBy)
                    put("updated_at", auditLog.updatedAt.toString())
                }
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun findPolicyLogs(): List<PolicyAuditLog> {
        val db = dbHelper.readableDatabase
        val logs = mutableListOf<PolicyAuditLog>()
        db.rawQuery(
            "SELECT log_id, max_transfer_count, timeout_minutes, updated_by, updated_at FROM policy_audit_logs ORDER BY updated_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                logs += PolicyAuditLog(
                    logId = c.getString(0),
                    maxTransferCount = c.getInt(1),
                    timeoutMinutes = c.getInt(2),
                    updatedBy = c.getString(3),
                    updatedAt = LocalDateTime.parse(c.getString(4))
                )
            }
        }
        return logs
    }

    private fun hasPendingInternal(db: SQLiteDatabase, loanId: String): Boolean {
        db.rawQuery(
            "SELECT COUNT(*) FROM transfer_requests WHERE loan_id = ? AND status = 'PENDING'",
            arrayOf(loanId)
        ).use { c ->
            return c.moveToFirst() && c.getInt(0) > 0
        }
    }

    private fun insertOutboxBatch(db: SQLiteDatabase, events: List<OutboxNotification>) {
        events.forEach { ev ->
            db.insert(
                "notification_outbox",
                null,
                ContentValues().apply {
                    put("event_id", ev.eventId)
                    put("request_id", ev.requestId)
                    put("recipient_id", ev.recipientId)
                    put("event_type", ev.eventType.name)
                    put("title", ev.title)
                    put("message", ev.message)
                    put("status", ev.status.name)
                    put("retry_count", ev.retryCount)
                    put("next_retry_at", ev.nextRetryAt?.toString())
                    put("created_at", ev.createdAt.toString())
                }
            )
        }
    }

    private fun queryRequests(
        db: SQLiteDatabase,
        where: String,
        args: Array<String>
    ): List<TransferRequest> {
        val requests = mutableListOf<TransferRequest>()
        db.rawQuery(
            "SELECT request_id, loan_id, sender_id, receiver_id, status, created_at, expires_at, version, reject_reason FROM transfer_requests WHERE $where ORDER BY created_at DESC",
            args
        ).use { c ->
            while (c.moveToNext()) {
                val requestId = c.getString(0)
                val evidences = queryEvidences(db, requestId)
                val confirmation = queryConfirmation(db, requestId)
                val record = queryRecord(db, requestId)
                requests += TransferRequest(
                    requestId = requestId,
                    loanId = c.getString(1),
                    senderId = c.getString(2),
                    receiverId = c.getString(3),
                    status = TransferStatus.valueOf(c.getString(4)),
                    createdAt = LocalDateTime.parse(c.getString(5)),
                    expiresAt = LocalDateTime.parse(c.getString(6)),
                    version = c.getInt(7),
                    evidences = evidences,
                    confirmation = confirmation,
                    record = record,
                    rejectReason = c.getString(8)
                )
            }
        }
        return requests
    }

    private fun queryEvidences(db: SQLiteDatabase, requestId: String): List<ConditionEvidence> {
        val list = mutableListOf<ConditionEvidence>()
        db.rawQuery(
            "SELECT evidence_id, request_id, image_url, checklist_json, captured_at FROM condition_evidences WHERE request_id = ? ORDER BY evidence_id ASC",
            arrayOf(requestId)
        ).use { c ->
            while (c.moveToNext()) {
                val arr = JSONArray(c.getString(3))
                val checklist = buildList {
                    for (i in 0 until arr.length()) add(arr.getString(i))
                }
                list += ConditionEvidence(
                    evidenceId = c.getString(0),
                    requestId = c.getString(1),
                    imageRef = c.getString(2),
                    checklist = checklist,
                    capturedAt = LocalDateTime.parse(c.getString(4))
                )
            }
        }
        return list
    }

    private fun queryConfirmation(db: SQLiteDatabase, requestId: String): TransferConfirmation? {
        db.rawQuery(
            "SELECT confirmation_id, request_id, receiver_id, accepted, reject_reason, consent_version, confirmed_at FROM transfer_confirmations WHERE request_id = ?",
            arrayOf(requestId)
        ).use { c ->
            if (c.moveToFirst()) {
                return TransferConfirmation(
                    confirmationId = c.getString(0),
                    requestId = c.getString(1),
                    receiverId = c.getString(2),
                    accepted = c.getInt(3) == 1,
                    rejectReason = c.getString(4),
                    consentVersion = c.getString(5),
                    confirmedAt = LocalDateTime.parse(c.getString(6))
                )
            }
        }
        return null
    }

    private fun queryRecord(db: SQLiteDatabase, requestId: String): TransferRecord? {
        db.rawQuery(
            "SELECT record_id, request_id, loan_id, old_holder_id, new_holder_id, effective_at FROM transfer_records WHERE request_id = ?",
            arrayOf(requestId)
        ).use { c ->
            if (c.moveToFirst()) {
                return TransferRecord(
                    recordId = c.getString(0),
                    requestId = c.getString(1),
                    loanId = c.getString(2),
                    oldHolderId = c.getString(3),
                    newHolderId = c.getString(4),
                    effectiveAt = LocalDateTime.parse(c.getString(5))
                )
            }
        }
        return null
    }
}
