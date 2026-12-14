package hn.hust.library.transfer.config

import android.content.Context
import hn.hust.library.transfer.application.eligibility.PolicyAdministration
import hn.hust.library.transfer.application.eligibility.TransferEligibilityService
import hn.hust.library.transfer.application.query.AuditQueryService
import hn.hust.library.transfer.application.query.LoanQueryService
import hn.hust.library.transfer.application.transfer.ExpirationScheduler
import hn.hust.library.transfer.application.transfer.TransferApplicationService
import hn.hust.library.transfer.infrastructure.integration.FaultSimulationFlags
import hn.hust.library.transfer.infrastructure.integration.SqliteCirculationAdapter
import hn.hust.library.transfer.infrastructure.integration.SqliteStudentLookup
import hn.hust.library.transfer.infrastructure.integration.SsoIdentityAdapter
import hn.hust.library.transfer.infrastructure.notification.NotificationWorker
import hn.hust.library.transfer.infrastructure.notification.OutboxNotificationAdapter
import hn.hust.library.transfer.infrastructure.persistence.SqliteTransferRepository
import hn.hust.library.transfer.infrastructure.persistence.TqbDatabaseHelper
import hn.hust.library.transfer.infrastructure.storage.LocalEvidenceStorage
import hn.hust.library.transfer.infrastructure.time.DemoTimeProvider
import hn.hust.library.transfer.presentation.controller.TransferController

/**
 * Dependency Injection container khớp tầng config trong Package Diagram (Hình 5.1).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val timeProvider = DemoTimeProvider()
    val faultFlags = FaultSimulationFlags()
    val evidenceStorage = LocalEvidenceStorage(appContext)
    val dbHelper = TqbDatabaseHelper(appContext, evidenceStorage)

    val transferRepository = SqliteTransferRepository(dbHelper)
    val circulationAdapter = SqliteCirculationAdapter(dbHelper, faultFlags)
    val studentLookup = SqliteStudentLookup(dbHelper)
    val authPort = SsoIdentityAdapter(studentLookup)
    val notificationPort = OutboxNotificationAdapter(dbHelper)
    val notificationWorker = NotificationWorker(notificationPort, faultFlags, timeProvider)

    val eligibilityService = TransferEligibilityService()
    val policyAdministration = PolicyAdministration(transferRepository, timeProvider)

    val transferService: TransferApplicationService = TransferApplicationService(
        eligibilityService = eligibilityService,
        transferRepository = transferRepository,
        circulationGateway = circulationAdapter,
        studentLookup = studentLookup,
        evidenceStorage = evidenceStorage,
        notificationPort = notificationPort,
        timeProvider = timeProvider,
        onAfterOutboxWritten = { notificationWorker.processPending() }
    )

    val expirationScheduler = ExpirationScheduler(
        transferRepository = transferRepository,
        transferApplicationService = transferService,
        timeProvider = timeProvider
    )

    val loanQueryService = LoanQueryService(
        circulationGateway = circulationAdapter,
        transferRepository = transferRepository,
        eligibilityService = eligibilityService,
        timeProvider = timeProvider
    )

    val auditQueryService = AuditQueryService(
        transferRepository = transferRepository,
        circulationGateway = circulationAdapter,
        studentLookup = studentLookup,
        transferApplicationService = transferService,
        timeProvider = timeProvider
    )

    val controller = TransferController(
        authPort = authPort,
        transferService = transferService,
        eligibilityService = eligibilityService,
        policyAdmin = policyAdministration,
        loanQueryService = loanQueryService,
        auditQueryService = auditQueryService,
        circulationGateway = circulationAdapter,
        transferRepository = transferRepository,
        studentLookup = studentLookup,
        timeProvider = timeProvider
    )
}
