package hn.hust.library.transfer.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hn.hust.library.transfer.application.query.CopyCustodyHistory
import hn.hust.library.transfer.application.query.CustodyTimelineStep
import hn.hust.library.transfer.presentation.ui.components.EvidenceThumbnailCard
import hn.hust.library.transfer.presentation.ui.components.TransferStatusBadge
import hn.hust.library.transfer.presentation.ui.components.ZoomableEvidenceDialog
import hn.hust.library.transfer.presentation.ui.theme.CardBorder
import hn.hust.library.transfer.presentation.ui.theme.HustRed
import hn.hust.library.transfer.presentation.ui.theme.LibrarianNavy
import hn.hust.library.transfer.presentation.ui.theme.SurfaceGray
import hn.hust.library.transfer.presentation.ui.theme.TextPrimary
import hn.hust.library.transfer.presentation.ui.theme.TextSecondary
import hn.hust.library.transfer.presentation.viewmodel.LibrarianTab
import hn.hust.library.transfer.presentation.viewmodel.TqbViewModel
import java.time.format.DateTimeFormatter

private val DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val TS_FMT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")

/**
 * Cổng quản trị Thủ thư (UI-05 Tra cứu chuỗi luân chuyển & đối soát ảnh, UI-06 Cấu hình quy tắc).
 * Giao diện Navy + Đỏ HUST khớp Wireframe Hình 4.19.
 */
@Composable
fun LibrarianPortalScreen(viewModel: TqbViewModel) {
    val principal = viewModel.currentPrincipal

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceGray)
    ) {
        // Header Navy khớp Hình 4.19
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LibrarianNavy)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Thư viện Tạ Quang Bửu",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Quản trị chuyển quyền · Thủ thư: ${principal?.fullName ?: "Trần Thị C"}",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                }
            }
            IconButton(onClick = { viewModel.showAccountSwitcher = true }) {
                Icon(Icons.Default.AccountCircle, contentDescription = "Đổi tài khoản", tint = Color.White)
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (viewModel.librarianTab) {
                LibrarianTab.HISTORY -> LibrarianCustodyLookupTab(viewModel)
                LibrarianTab.PENDING -> LibrarianPendingTab(viewModel)
                LibrarianTab.POLICY -> LibrarianPolicyConfigTab(viewModel)
            }
        }

        NavigationBar(
            containerColor = Color.White,
            modifier = Modifier.navigationBarsPadding()
        ) {
            NavigationBarItem(
                selected = viewModel.librarianTab == LibrarianTab.HISTORY,
                onClick = { viewModel.selectLibrarianTab(LibrarianTab.HISTORY) },
                icon = { Icon(Icons.Default.History, contentDescription = null) },
                label = { Text("Chuỗi luân chuyển", fontSize = 11.sp) }
            )
            NavigationBarItem(
                selected = viewModel.librarianTab == LibrarianTab.PENDING,
                onClick = { viewModel.selectLibrarianTab(LibrarianTab.PENDING) },
                icon = { Icon(Icons.Default.PendingActions, contentDescription = null) },
                label = { Text("Đang chờ (${viewModel.librarianPendingRequests.size})", fontSize = 11.sp) }
            )
            NavigationBarItem(
                selected = viewModel.librarianTab == LibrarianTab.POLICY,
                onClick = { viewModel.selectLibrarianTab(LibrarianTab.POLICY) },
                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                label = { Text("Cấu hình QT", fontSize = 11.sp) }
            )
        }
    }
}

/**
 * UI-05: Tra cứu chuỗi luân chuyển & Đối soát ảnh.
 */
@Composable
private fun LibrarianCustodyLookupTab(viewModel: TqbViewModel) {
    var queryInput by remember(viewModel.custodySearchQuery) { mutableStateOf(viewModel.custodySearchQuery) }
    var zoomImages by remember { mutableStateOf<List<String>?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, CardBorder),
            shape = RoundedCornerShape(0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mã bản sách (copyId) hoặc MSSV", fontSize = 12.sp, color = TextSecondary)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = queryInput,
                        onValueChange = { queryInput = it },
                        placeholder = { Text("VD: GT.0123-01, IT.3011-04, 20224001") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { viewModel.updateCustodySearchQuery(queryInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = HustRed),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Tra cứu")
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(onClick = { viewModel.updateCustodySearchQuery("GT.0123-01") }, label = { Text("GT.0123-01 (2/2)", fontSize = 11.sp) })
                    AssistChip(onClick = { viewModel.updateCustodySearchQuery("IT.3011-04") }, label = { Text("IT.3011-04 (1/2)", fontSize = 11.sp) })
                    AssistChip(onClick = { viewModel.updateCustodySearchQuery("20224001") }, label = { Text("MSSV 20224001", fontSize = 11.sp) })
                    AssistChip(onClick = { viewModel.updateCustodySearchQuery("") }, label = { Text("Tất cả bản sách", fontSize = 11.sp) })
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            if (viewModel.custodyHistories.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, CardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Không tìm thấy bản sách hoặc lượt mượn khớp từ khóa.",
                            color = TextSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(viewModel.custodyHistories, key = { it.bookCopy.copyId }) { history ->
                CustodyHistoryCard(
                    history = history,
                    onInspectImages = { paths -> zoomImages = paths },
                    onOpenAuditDetail = { reqId -> viewModel.openRequestDetail(reqId) }
                )
            }
            item { Spacer(Modifier.height(14.dp)) }
        }
    }

    if (zoomImages != null) {
        ZoomableEvidenceDialog(
            imagePaths = zoomImages!!,
            title = "Đối soát ảnh hiện trạng (Thủ thư)",
            onDismiss = { zoomImages = null }
        )
    }
}

@Composable
private fun CustodyHistoryCard(
    history: CopyCustodyHistory,
    onInspectImages: (List<String>) -> Unit,
    onOpenAuditDetail: (String) -> Unit
) {
    val loan = history.currentLoan
    val transferCount = loan?.transferCount ?: 0
    val maxCount = history.policy.maxTransferCount
    val needCounterInspection = transferCount >= maxCount

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, CardBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "${history.bookCopy.title} – bản ${history.bookCopy.copyId}" +
                    (if (loan != null) " · Lượt mượn ${loan.loanId} · Đã chuyển $transferCount/$maxCount" else "") +
                    (if (needCounterInspection) " (phải kiểm định tại quầy)" else ""),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = TextPrimary
            )

            history.steps.forEachIndexed { idx, step ->
                TimelineStepRow(
                    step = step,
                    isLast = idx == history.steps.lastIndex,
                    onInspectImages = onInspectImages,
                    onOpenAuditDetail = onOpenAuditDetail
                )
            }
        }
    }
}

@Composable
private fun TimelineStepRow(
    step: CustodyTimelineStep,
    isLast: Boolean,
    onInspectImages: (List<String>) -> Unit,
    onOpenAuditDetail: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // Cột dấu tròn timeline
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .then(
                        if (step.isFutureDueDate) {
                            Modifier
                                .background(Color.White)
                                .border(2.5.dp, HustRed, CircleShape)
                        } else {
                            Modifier.background(HustRed)
                        }
                    )
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(Color(0xFFCBD5E1))
                )
            }
        }

        Spacer(Modifier.width(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 2.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "${step.timestamp.format(DATE_FMT)} · ${step.title}",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = TextPrimary
            )
            Text(step.subtitle, fontSize = 12.sp, color = TextSecondary)

            val evidences = step.request?.evidences.orEmpty()
            if (evidences.isNotEmpty()) {
                val paths = evidences.map { it.imageRef }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    paths.forEachIndexed { idx, path ->
                        EvidenceThumbnailCard(
                            imagePath = path,
                            label = "Ảnh ${idx + 1}",
                            onClick = { onInspectImages(paths) },
                            modifier = Modifier.width(92.dp)
                        )
                    }
                    TextButton(onClick = {
                        val reqId = step.request?.requestId
                        if (reqId != null) onOpenAuditDetail(reqId) else onInspectImages(paths)
                    }) {
                        Text("Đối soát ảnh →", color = HustRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/**
 * Tab Yêu cầu đang chờ toàn hệ thống + Expiration Scheduler (khớp menu trái Hình 4.19).
 */
@Composable
private fun LibrarianPendingTab(viewModel: TqbViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Yêu cầu PENDING toàn thư viện", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            OutlinedButton(onClick = { viewModel.runExpirationSchedulerNow() }) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Quét hết hạn", fontSize = 12.sp)
            }
        }

        if (viewModel.librarianPendingRequests.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, CardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Hiện không có yêu cầu chuyển quyền nào đang chờ xác nhận.", color = TextSecondary, modifier = Modifier.padding(16.dp))
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(viewModel.librarianPendingRequests, key = { it.request.requestId }) { detail ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, CardBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.openRequestDetail(detail.request.requestId) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${detail.bookCopy.title} (${detail.bookCopy.copyId})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                TransferStatusBadge(detail.request.status)
                            }
                            Text(
                                "${detail.sender.studentId} (${detail.sender.fullName}) → ${detail.receiver.studentId} (${detail.receiver.fullName})",
                                fontSize = 12.sp,
                                color = TextSecondary
                            )
                            Text(
                                "Hết hạn lúc: ${detail.request.expiresAt.format(TS_FMT)}",
                                fontSize = 11.sp,
                                color = HustRed
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * UI-06: Cấu hình quy tắc chuyển quyền (khớp Hình 4.19 & UC07 / CO6).
 */
@Composable
private fun LibrarianPolicyConfigTab(viewModel: TqbViewModel) {
    val policy = viewModel.currentPolicy
    var maxCountStr by remember(policy.maxTransferCount) { mutableStateOf(policy.maxTransferCount.toString()) }
    var timeoutStr by remember(policy.timeoutMinutes) { mutableStateOf(policy.timeoutMinutes.toString()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, CardBorder),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("UI-06 · Cấu hình quy tắc chuyển quyền", fontWeight = FontWeight.Bold, fontSize = 16.sp)

                OutlinedTextField(
                    value = maxCountStr,
                    onValueChange = {
                        maxCountStr = it.filter { ch -> ch.isDigit() }
                        validationError = null
                    },
                    label = { Text("Số lần chuyển tối đa / lượt mượn") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = timeoutStr,
                    onValueChange = {
                        timeoutStr = it.filter { ch -> ch.isDigit() }
                        validationError = null
                    },
                    label = { Text("Thời gian chờ xác nhận (phút)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Quy tắc mới chỉ áp dụng cho các yêu cầu tạo sau thời điểm lưu (CO6). Mặc định: 2 lần, 1440 phút (24 giờ).",
                    fontSize = 12.sp,
                    fontStyle = FontStyle.Italic,
                    color = TextSecondary
                )

                if (validationError != null) {
                    Text(validationError!!, color = HustRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = {
                        val maxCount = maxCountStr.toIntOrNull()
                        val timeout = timeoutStr.toIntOrNull()
                        if (maxCount == null || maxCount < 1) {
                            validationError = "Số lần chuyển tối đa phải là số nguyên >= 1."
                        } else if (timeout == null || timeout <= 0) {
                            validationError = "Thời gian chờ xác nhận (phút) phải > 0."
                        } else {
                            viewModel.updatePolicy(maxCount, timeout)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HustRed),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Lưu thay đổi", fontWeight = FontWeight.Bold)
                }

                policy.updatedAt?.let { at ->
                    Text(
                        text = "Sửa lần cuối: ${at.format(TS_FMT)} bởi ${policy.updatedBy ?: "Trần Thị C"}",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
            }
        }

        // Nhật ký thay đổi quy tắc
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, CardBorder),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nhật ký thay đổi quy tắc", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                viewModel.policyLogs.forEachIndexed { idx, log ->
                    if (idx > 0) HorizontalDivider(color = CardBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                "Max: ${log.maxTransferCount} lần · Timeout: ${log.timeoutMinutes} phút",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text("Bởi ${log.updatedBy} · ${log.updatedAt.format(TS_FMT)}", fontSize = 11.sp, color = TextSecondary)
                        }
                        Text(log.logId, fontSize = 11.sp, color = TextSecondary)
                    }
                }
            }
        }
    }
}
