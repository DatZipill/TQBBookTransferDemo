package hn.hust.library.transfer.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hn.hust.library.transfer.application.query.ActiveLoanItem
import hn.hust.library.transfer.application.query.TransferRequestDetail
import hn.hust.library.transfer.domain.model.CardStatus
import hn.hust.library.transfer.domain.model.OutboxNotification
import hn.hust.library.transfer.domain.model.OutboxStatus
import hn.hust.library.transfer.domain.model.TransferEventType
import hn.hust.library.transfer.domain.model.TransferStatus
import hn.hust.library.transfer.presentation.ui.components.BookCoverThumbnail
import hn.hust.library.transfer.presentation.ui.components.StudentQrDialog
import hn.hust.library.transfer.presentation.ui.components.TransferStatusBadge
import hn.hust.library.transfer.presentation.ui.theme.CardBorder
import hn.hust.library.transfer.presentation.ui.theme.HustRed
import hn.hust.library.transfer.presentation.ui.theme.HustRedSoft
import hn.hust.library.transfer.presentation.ui.theme.StatusCompletedBg
import hn.hust.library.transfer.presentation.ui.theme.StatusCompletedFg
import hn.hust.library.transfer.presentation.ui.theme.StatusPendingBg
import hn.hust.library.transfer.presentation.ui.theme.StatusPendingFg
import hn.hust.library.transfer.presentation.ui.theme.StatusRejectedBg
import hn.hust.library.transfer.presentation.ui.theme.StatusRejectedFg
import hn.hust.library.transfer.presentation.ui.theme.SurfaceGray
import hn.hust.library.transfer.presentation.ui.theme.TextPrimary
import hn.hust.library.transfer.presentation.ui.theme.TextSecondary
import hn.hust.library.transfer.presentation.viewmodel.StudentTab
import hn.hust.library.transfer.presentation.viewmodel.TqbViewModel
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val TIME_DATE_FMT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")

@Composable
fun StudentMainScreen(viewModel: TqbViewModel) {
    val student = viewModel.currentStudent
    var showQrDialog by remember { mutableStateOf(false) }

    val incomingPendingCount = viewModel.studentTransfers.count {
        it.request.status == TransferStatus.PENDING && it.request.receiverId == student?.studentId
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceGray)
    ) {
        // Header đỏ Bách Khoa
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(HustRed)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when (viewModel.studentTab) {
                            StudentTab.LOANS -> "Sách đang mượn"
                            StudentTab.TRANSFERS -> "Yêu cầu của tôi"
                            StudentTab.NOTIFICATIONS -> "Thông báo & Mô phỏng"
                        },
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (student != null) {
                        Text(
                            text = "${student.fullName} · ${student.studentId} · Đang mượn ${viewModel.activeLoans.size}/${student.maxLoanLimit}",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (student != null) {
                        IconButton(onClick = { showQrDialog = true }) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = "Mã QR cá nhân",
                                tint = Color.White
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.showAccountSwitcher = true }) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = "Đổi tài khoản",
                            tint = Color.White
                        )
                    }
                }
            }

            if (student?.cardStatus == CardStatus.LOCKED) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = Color(0xFF7F1D1D),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Cảnh báo: Thẻ thư viện của bạn đang bị KHÓA (không đủ điều kiện QT04).",
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Banner Push Notification khi có yêu cầu chờ nhận (điều hướng Push -> UI-03 ở Hình 4.17)
        val firstIncomingPending = viewModel.studentTransfers.firstOrNull {
            it.request.status == TransferStatus.PENDING && it.request.receiverId == student?.studentId
        }
        if (firstIncomingPending != null && viewModel.studentTab != StudentTab.NOTIFICATIONS) {
            Surface(
                color = StatusPendingBg,
                border = BorderStroke(1.dp, StatusPendingFg.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.openRequestDetail(firstIncomingPending.request.requestId) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = StatusPendingFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${firstIncomingPending.sender.fullName} gửi cho bạn '${firstIncomingPending.bookCopy.title}'. Chạm để xem & xác nhận (UI-03) →",
                        color = StatusPendingFg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Nội dung theo Tab
        Box(modifier = Modifier.weight(1f)) {
            when (viewModel.studentTab) {
                StudentTab.LOANS -> ActiveLoansTab(viewModel)
                StudentTab.TRANSFERS -> StudentTransfersTab(viewModel)
                StudentTab.NOTIFICATIONS -> NotificationsAndLabTab(viewModel)
            }
        }

        // Bottom Navigation Bar
        NavigationBar(
            containerColor = Color.White,
            modifier = Modifier.navigationBarsPadding()
        ) {
            NavigationBarItem(
                selected = viewModel.studentTab == StudentTab.LOANS,
                onClick = { viewModel.selectStudentTab(StudentTab.LOANS) },
                icon = { Icon(Icons.Default.AutoStories, contentDescription = null) },
                label = { Text("Sách mượn", fontSize = 11.sp) }
            )
            NavigationBarItem(
                selected = viewModel.studentTab == StudentTab.TRANSFERS,
                onClick = { viewModel.selectStudentTab(StudentTab.TRANSFERS) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (incomingPendingCount > 0) {
                                Badge { Text(incomingPendingCount.toString()) }
                            }
                        }
                    ) {
                        Icon(Icons.Default.History, contentDescription = null)
                    }
                },
                label = { Text("Yêu cầu", fontSize = 11.sp) }
            )
            NavigationBarItem(
                selected = viewModel.studentTab == StudentTab.NOTIFICATIONS,
                onClick = { viewModel.selectStudentTab(StudentTab.NOTIFICATIONS) },
                icon = {
                    BadgedBox(
                        badge = {
                            val total = viewModel.studentNotifications.size
                            if (total > 0) Badge { Text(total.toString()) }
                        }
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null)
                    }
                },
                label = { Text("Thông báo & Lab", fontSize = 11.sp) }
            )
        }
    }

    if (showQrDialog && student != null) {
        StudentQrDialog(student = student, onDismiss = { showQrDialog = false })
    }
}

/**
 * UI-01: Danh sách sách đang mượn (khớp Hình 4.18).
 */
@Composable
private fun ActiveLoansTab(viewModel: TqbViewModel) {
    val loans = viewModel.activeLoans
    if (loans.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Icon(Icons.Default.AutoStories, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(8.dp))
                Text("Bạn chưa có cuốn sách nào đang mượn", fontWeight = FontWeight.SemiBold)
                Text("Thử chuyển sang tài khoản SV A (20224001) để xem danh sách sách mẫu.", fontSize = 12.sp, color = TextSecondary)
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }

        items(loans, key = { it.loan.loanId }) { item ->
            ActiveLoanCard(
                item = item,
                onTransferClick = { viewModel.startTransferDraft(item) },
                onViewPendingClick = { reqId -> viewModel.openRequestDetail(reqId) }
            )
        }

        item {
            Text(
                text = "Chỉ bật nút 'Chuyển quyền' với sách hợp lệ (isTransferable: chưa quá hạn, chưa đạt giới hạn ${viewModel.currentPolicy.maxTransferCount} lần chuyển, không có đặt trước, không có yêu cầu PENDING).",
                fontSize = 11.sp,
                fontStyle = FontStyle.Italic,
                color = TextSecondary,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun ActiveLoanCard(
    item: ActiveLoanItem,
    onTransferClick: () -> Unit,
    onViewPendingClick: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            BookCoverThumbnail(bookCopy = item.bookCopy)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${item.bookCopy.title} – ${item.bookCopy.copyId}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = TextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Hạn trả: ${item.loan.dueDate.format(DATE_FMT)} · Đã chuyển ${item.loan.transferCount}/${item.policy.maxTransferCount}",
                    fontSize = 12.sp,
                    color = TextSecondary
                )

                if (item.isTransferable) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onTransferClick,
                        colors = ButtonDefaults.buttonColors(containerColor = HustRed),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Chuyển quyền")
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = StatusRejectedBg,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                text = "Không đủ điều kiện chuyển",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontStyle = FontStyle.Italic,
                                color = StatusRejectedFg
                            )
                            Text(
                                text = item.checkResult.summaryMessage,
                                fontSize = 11.sp,
                                color = StatusRejectedFg
                            )
                        }
                    }
                    if (item.pendingRequestId != null) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onViewPendingClick(item.pendingRequestId) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Xem yêu cầu đang chờ", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * UI-04: Theo dõi trạng thái & Lịch sử giao dịch (khớp Hình 4.18).
 */
@Composable
private fun StudentTransfersTab(viewModel: TqbViewModel) {
    val studentId = viewModel.currentStudent?.studentId ?: ""
    var roleFilter by remember { mutableStateOf("ALL") }
    var statusFilter by remember { mutableStateOf<TransferStatus?>(null) }
    var confirmCancelRequestId by remember { mutableStateOf<String?>(null) }

    val filtered = viewModel.studentTransfers.filter { detail ->
        val roleOk = when (roleFilter) {
            "SENDER" -> detail.request.senderId == studentId
            "RECEIVER" -> detail.request.receiverId == studentId
            else -> true
        }
        val statusOk = statusFilter == null || detail.request.status == statusFilter
        roleOk && statusOk
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Bộ lọc vai trò & trạng thái
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = roleFilter == "ALL",
                onClick = { roleFilter = "ALL" },
                label = { Text("Tất cả (${viewModel.studentTransfers.size})") }
            )
            FilterChip(
                selected = roleFilter == "SENDER",
                onClick = { roleFilter = "SENDER" },
                label = { Text("Tôi gửi (Sender)") }
            )
            FilterChip(
                selected = roleFilter == "RECEIVER",
                onClick = { roleFilter = "RECEIVER" },
                label = { Text("Nhận từ bạn (Receiver)") }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = statusFilter == null,
                onClick = { statusFilter = null },
                label = { Text("Mọi trạng thái", fontSize = 11.sp) }
            )
            TransferStatus.entries.forEach { st ->
                FilterChip(
                    selected = statusFilter == st,
                    onClick = { statusFilter = if (statusFilter == st) null else st },
                    label = { Text(st.name, fontSize = 11.sp) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            if (filtered.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Không có yêu cầu chuyển quyền nào khớp bộ lọc.",
                            color = TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            items(filtered, key = { it.request.requestId }) { detail ->
                TransferHistoryCard(
                    detail = detail,
                    currentStudentId = studentId,
                    now = viewModel.currentNow(),
                    onOpen = { viewModel.openRequestDetail(detail.request.requestId) },
                    onCancelClick = { confirmCancelRequestId = detail.request.requestId }
                )
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (confirmCancelRequestId != null) {
        AlertDialog(
            onDismissRequest = { confirmCancelRequestId = null },
            title = { Text("Xác nhận hủy yêu cầu") },
            text = {
                Text("Bạn có chắc muốn hủy yêu cầu chuyển quyền này? Quyền mượn sách vẫn thuộc về bạn (UC03).")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = confirmCancelRequestId!!
                        confirmCancelRequestId = null
                        viewModel.cancelTransfer(id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HustRed)
                ) {
                    Text("Đồng ý hủy")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancelRequestId = null }) { Text("Quay lại") }
            }
        )
    }
}

@Composable
private fun TransferHistoryCard(
    detail: TransferRequestDetail,
    currentStudentId: String,
    now: LocalDateTime,
    onOpen: () -> Unit,
    onCancelClick: () -> Unit
) {
    val req = detail.request
    val isSender = req.senderId == currentStudentId
    val isReceiver = req.receiverId == currentStudentId

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${detail.bookCopy.title} (${detail.bookCopy.copyId})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                TransferStatusBadge(req.status)
            }

            Text(
                text = if (isSender) {
                    "Gửi tới: ${detail.receiver.fullName} (${detail.receiver.studentId})"
                } else {
                    "Nhận từ: ${detail.sender.fullName} (${detail.sender.studentId})"
                },
                fontSize = 13.sp,
                color = TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val infoText = when (req.status) {
                    TransferStatus.PENDING -> {
                        val rem = Duration.between(now, req.expiresAt)
                        if (rem.isNegative || rem.isZero) {
                            "Đã quá thời hạn chờ (sẽ EXPIRED khi xử lý)"
                        } else {
                            val h = rem.toHours()
                            val m = rem.toMinutes() % 60
                            if (isSender) "Chờ ${detail.receiver.fullName} xác nhận · còn ${h}h ${m}p"
                            else "Chờ bạn xác nhận · còn ${h}h ${m}p"
                        }
                    }
                    TransferStatus.COMPLETED -> "Biên bản ${req.record?.recordId ?: "—"}"
                    TransferStatus.REJECTED -> "Lý do: ${req.rejectReason ?: "Từ chối"}"
                    TransferStatus.EXPIRED -> "Quá thời hạn chưa xác nhận"
                    TransferStatus.CANCELLED -> if (isSender) "Bạn đã hủy yêu cầu" else "Người gửi đã hủy yêu cầu"
                }

                Text(
                    text = infoText,
                    fontSize = 12.sp,
                    color = when (req.status) {
                        TransferStatus.COMPLETED -> StatusCompletedFg
                        TransferStatus.REJECTED -> StatusRejectedFg
                        TransferStatus.PENDING -> StatusPendingFg
                        else -> TextSecondary
                    },
                    modifier = Modifier.weight(1f)
                )

                // A.7: Chỉ Sender thấy nút Hủy khi PENDING
                if (req.status == TransferStatus.PENDING && isSender) {
                    TextButton(onClick = onCancelClick) {
                        Text("Hủy", color = HustRed, fontWeight = FontWeight.Bold)
                    }
                } else if (req.status == TransferStatus.PENDING && isReceiver) {
                    Button(
                        onClick = onOpen,
                        colors = ButtonDefaults.buttonColors(containerColor = HustRed),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Xác nhận", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/**
 * Tab 3: Thông báo Transactional Outbox + Phòng thí nghiệm Mô phỏng kiểm thử Chương 6 (TC06, TC08, TC11, TC12, TC13).
 */
@Composable
private fun NotificationsAndLabTab(viewModel: TqbViewModel) {
    val notifications = viewModel.studentNotifications
    val svB = viewModel.allStudents.firstOrNull { it.studentId == "20235002" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Spacer(Modifier.height(6.dp)) }

        item {
            Text(
                "Hộp thư Thông báo (eHUST / Transactional Outbox)",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        }

        if (notifications.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Chưa có thông báo nào cho tài khoản này.", color = TextSecondary, modifier = Modifier.padding(14.dp))
                }
            }
        } else {
            items(notifications, key = { it.eventId }) { ev ->
                NotificationItemCard(
                    event = ev,
                    onClick = { viewModel.openRequestDetail(ev.requestId) }
                )
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = CardBorder)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Science, contentDescription = null, tint = HustRed)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Phòng thí nghiệm Mô phỏng (Kịch bản TC06 – TC15)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
            Text(
                "Dùng các công tắc dưới đây để kiểm chứng xử lý ngoại lệ NFR2, Outbox retry, quá hạn 24h trực tiếp trên app:",
                fontSize = 12.sp,
                color = TextSecondary
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // TC11: Lỗi CSDL lõi
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("TC11 / NFR2: Lỗi CSDL lưu thông lõi (503)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("atomicReassign() lỗi → giữ PENDING, không đổi chủ", fontSize = 11.sp, color = TextSecondary)
                        }
                        Switch(
                            checked = viewModel.simulateCoreDbUnavailable,
                            onCheckedChange = { viewModel.setCoreDbFailure(it) }
                        )
                    }

                    HorizontalDivider(color = CardBorder)

                    // TC12: Lỗi Notification
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("TC12 / A8: Lỗi kênh Push/Email", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Giao dịch vẫn COMPLETED, sự kiện Outbox vào hàng đợi Retry", fontSize = 11.sp, color = TextSecondary)
                        }
                        Switch(
                            checked = viewModel.simulateNotificationError,
                            onCheckedChange = { viewModel.setNotificationFailure(it) }
                        )
                    }

                    OutlinedButton(
                        onClick = { viewModel.retryPendingOutboxNow() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Chạy NotificationWorker gửi lại Outbox")
                    }

                    HorizontalDivider(color = CardBorder)

                    // TC08: Tua nhanh thời gian
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "TC08 / A4: Tua nhanh đồng hồ (hiện tại +${viewModel.simulatedTimeOffsetHours} giờ)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.advanceSimulatedHours(25) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("+25 giờ", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { viewModel.runExpirationSchedulerNow() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Quét hết hạn", fontSize = 12.sp)
                            }
                        }
                        if (viewModel.simulatedTimeOffsetHours != 0L) {
                            TextButton(onClick = { viewModel.resetSimulatedTime() }) {
                                Text("Đặt lại đồng hồ về thời gian thực", fontSize = 12.sp)
                            }
                        }
                    }

                    HorizontalDivider(color = CardBorder)

                    // TC06: Khóa thẻ SV B đột xuất
                    if (svB != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("TC06: Khóa thẻ SV B (${svB.studentId}) đột xuất", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    "Trạng thái hiện tại: ${svB.cardStatus.name}",
                                    fontSize = 11.sp,
                                    color = if (svB.cardStatus == CardStatus.ACTIVE) StatusCompletedFg else StatusRejectedFg
                                )
                            }
                            OutlinedButton(onClick = { viewModel.toggleStudentCardLock(svB.studentId) }) {
                                Icon(
                                    if (svB.cardStatus == CardStatus.ACTIVE) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (svB.cardStatus == CardStatus.ACTIVE) "Khóa" else "Mở", fontSize = 12.sp)
                            }
                        }
                    }

                    HorizontalDivider(color = CardBorder)

                    Button(
                        onClick = { viewModel.resetDemoDatabase() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Đặt lại dữ liệu mẫu ban đầu")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun NotificationItemCard(
    event: OutboxNotification,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(event.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Surface(
                    color = when (event.status) {
                        OutboxStatus.SENT -> StatusCompletedBg
                        OutboxStatus.FAILED -> StatusRejectedBg
                        OutboxStatus.PENDING -> StatusPendingBg
                    },
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (event.status == OutboxStatus.FAILED) "RETRY (${event.retryCount})" else event.status.name,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (event.status) {
                            OutboxStatus.SENT -> StatusCompletedFg
                            OutboxStatus.FAILED -> StatusRejectedFg
                            OutboxStatus.PENDING -> StatusPendingFg
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(event.message, fontSize = 12.sp, color = TextSecondary)
            Text(
                text = "${event.eventType.name} · ${event.createdAt.format(TIME_DATE_FMT)} · Bấm để mở chi tiết",
                fontSize = 11.sp,
                color = HustRed
            )
        }
    }
}
