package hn.hust.library.transfer.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hn.hust.library.transfer.domain.model.TransferStatus
import hn.hust.library.transfer.domain.model.UserRole
import hn.hust.library.transfer.presentation.ui.components.BookCoverThumbnail
import hn.hust.library.transfer.presentation.ui.components.EvidenceThumbnailCard
import hn.hust.library.transfer.presentation.ui.components.TransferStatusBadge
import hn.hust.library.transfer.presentation.ui.components.ZoomableEvidenceDialog
import hn.hust.library.transfer.presentation.ui.theme.CardBorder
import hn.hust.library.transfer.presentation.ui.theme.HustRed
import hn.hust.library.transfer.presentation.ui.theme.LibrarianNavy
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
import java.time.format.DateTimeFormatter

private val DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val TS_FMT = DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/yyyy")

/**
 * UI-03: Chi tiết & Xác nhận nhận sách (Receiver) hoặc Xem biên bản bất biến (Sender / Audit).
 */
@Composable
fun TransferDetailConfirmScreen(viewModel: TqbViewModel) {
    val detail = viewModel.selectedRequestDetail ?: return
    val principal = viewModel.currentPrincipal ?: return
    val req = detail.request
    val isReceiver = principal.role == UserRole.STUDENT && req.receiverId == principal.userId
    val isSender = principal.role == UserRole.STUDENT && req.senderId == principal.userId
    val isLibrarian = principal.role == UserRole.LIBRARIAN

    var consentChecked by remember(req.requestId) { mutableStateOf(false) }
    var showRejectDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var rejectReason by remember { mutableStateOf("") }
    var zoomIndex by remember { mutableStateOf<Int?>(null) }

    val imagePaths = req.evidences.map { it.imageRef }
    val checklist = req.evidences.firstOrNull()?.checklist ?: emptyList()
    val remaining = Duration.between(viewModel.currentNow(), req.expiresAt)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceGray)
    ) {
        // Header theo vai trò
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (isLibrarian) LibrarianNavy else HustRed)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (isLibrarian) {
                        viewModel.loginAsLibrarian()
                    } else {
                        viewModel.navigateToStudentHome(StudentTab.TRANSFERS)
                    }
                }
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = Color.White)
            }
            Text(
                text = when {
                    req.status == TransferStatus.PENDING && isReceiver -> "Xác nhận nhận sách"
                    req.status == TransferStatus.COMPLETED -> "Biên bản bàn giao điện tử"
                    else -> "Chi tiết yêu cầu chuyển quyền"
                },
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card thông tin tổng quan
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isReceiver) {
                                "${detail.sender.fullName} (${detail.sender.studentId}) chuyển cho bạn:"
                            } else {
                                "${detail.sender.fullName} (${detail.sender.studentId}) → ${detail.receiver.fullName} (${detail.receiver.studentId})"
                            },
                            fontSize = 13.sp,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        TransferStatusBadge(req.status)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BookCoverThumbnail(bookCopy = detail.bookCopy)
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "${detail.bookCopy.title} – ${detail.bookCopy.copyId}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "Hạn trả mới dự kiến: ${detail.proposedNewDueDate.format(DATE_FMT)}",
                                fontSize = 13.sp,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Mã yêu cầu: ${req.requestId}",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }

                    if (req.status == TransferStatus.PENDING) {
                        val countdownText = if (remaining.isNegative || remaining.isZero) {
                            "Đã quá hạn xác nhận lúc ${req.expiresAt.format(TS_FMT)}"
                        } else {
                            val h = remaining.toHours()
                            val m = remaining.toMinutes() % 60
                            "Còn $h giờ $m phút để xác nhận"
                        }
                        Surface(
                            color = if (remaining.isNegative) StatusRejectedBg else StatusPendingBg,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = if (remaining.isNegative) StatusRejectedFg else HustRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = countdownText,
                                    color = if (remaining.isNegative) StatusRejectedFg else HustRed,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // Ảnh hiện trạng (zoom được) + Checklist
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ảnh hiện trạng bàn giao (chạm để phóng to)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Bất biến", fontSize = 11.sp, color = TextSecondary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        imagePaths.forEachIndexed { idx, path ->
                            EvidenceThumbnailCard(
                                imagePath = path,
                                label = "Ảnh ${idx + 1}",
                                onClick = { zoomIndex = idx },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (checklist.isNotEmpty()) {
                        Text(
                            text = "Tình trạng ghi nhận: ${checklist.joinToString(" · ")}",
                            fontSize = 13.sp,
                            color = TextSecondary
                        )
                    }
                    req.evidences.firstOrNull()?.capturedAt?.let { ts ->
                        Text(
                            text = "Dấu thời gian ảnh (NFR3): ${ts.format(TS_FMT)}",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Biên bản bàn giao điện tử nếu COMPLETED (NFR3)
            if (req.status == TransferStatus.COMPLETED && req.record != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StatusCompletedBg),
                    border = BorderStroke(1.dp, StatusCompletedFg.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = StatusCompletedFg)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Biên bản bàn giao ${req.record.recordId}",
                                fontWeight = FontWeight.Bold,
                                color = StatusCompletedFg,
                                fontSize = 15.sp
                            )
                        }
                        HorizontalDivider(color = StatusCompletedFg.copy(alpha = 0.2f))
                        Text("Người bàn giao cũ: ${req.record.oldHolderId}", fontSize = 13.sp)
                        Text("Người nhận trách nhiệm mới: ${req.record.newHolderId}", fontSize = 13.sp)
                        Text("Cam kết điện tử: ${req.confirmation?.consentVersion ?: "v1.2"}", fontSize = 13.sp)
                        Text("Thời điểm hiệu lực: ${req.record.effectiveAt.format(TS_FMT)}", fontSize = 13.sp)
                        Text(
                            "Trạng thái khóa chỉnh sửa (Append-only · NFR3): Đã khóa vĩnh viễn.",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = StatusCompletedFg
                        )
                    }
                }
            }

            // Lý do từ chối nếu REJECTED
            if (req.status == TransferStatus.REJECTED) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = StatusRejectedBg),
                    border = BorderStroke(1.dp, StatusRejectedFg.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Yêu cầu đã bị từ chối", fontWeight = FontWeight.Bold, color = StatusRejectedFg)
                        Spacer(Modifier.height(4.dp))
                        Text("Lý do: ${req.rejectReason ?: "Không nêu lý do"}", fontSize = 13.sp, color = TextPrimary)
                        req.confirmation?.confirmedAt?.let {
                            Text("Thời điểm: ${it.format(TS_FMT)}", fontSize = 11.sp, color = TextSecondary)
                        }
                    }
                }
            }

            // Khu vực hành động cho Receiver khi PENDING (UC04)
            if (req.status == TransferStatus.PENDING && isReceiver) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable { consentChecked = !consentChecked }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = consentChecked,
                            onCheckedChange = { consentChecked = it },
                            colors = CheckboxDefaults.colors(checkedColor = HustRed)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Tôi đã nhận sách đúng tình trạng trên và chịu trách nhiệm trả đúng hạn (cam kết v1.2)",
                            fontSize = 13.sp,
                            color = TextPrimary
                        )
                    }
                }

                // UC04 Luồng thay thế 4b: nút Đồng ý vô hiệu hóa cho tới khi tích cam kết
                Button(
                    onClick = { viewModel.acceptSelectedTransfer(req.requestId, consentVersion = "v1.2") },
                    enabled = consentChecked,
                    colors = ButtonDefaults.buttonColors(containerColor = HustRed),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Xác nhận nhận sách", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { showRejectDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Từ chối (nhập lý do)", color = TextPrimary)
                }
            }

            // Nếu là Sender khi PENDING -> chỉ có nút Hủy yêu cầu (A.7: phân tách vai trò)
            if (req.status == TransferStatus.PENDING && isSender) {
                OutlinedButton(
                    onClick = { showCancelDialog = true },
                    border = BorderStroke(1.dp, HustRed),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Hủy yêu cầu chuyển quyền (UC03)", color = HustRed, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showRejectDialog) {
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text("Từ chối nhận chuyển quyền") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Vui lòng nhập lý do từ chối (ví dụ: sách hư hỏng khác với ảnh):", fontSize = 13.sp)
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        label = { Text("Lý do từ chối") },
                        placeholder = { Text("VD: Bìa rách khác ảnh") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssistChip(
                            onClick = { rejectReason = "Bìa rách khác ảnh" },
                            label = { Text("Bìa rách khác ảnh", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = { rejectReason = "Chưa nhận được sách" },
                            label = { Text("Chưa nhận sách", fontSize = 11.sp) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRejectDialog = false
                        viewModel.rejectSelectedTransfer(req.requestId, rejectReason)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HustRed)
                ) {
                    Text("Xác nhận từ chối")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialog = false }) { Text("Đóng") }
            }
        )
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Hủy yêu cầu chuyển quyền") },
            text = { Text("Bạn muốn hủy yêu cầu ${req.requestId}? Khoản mượn vẫn đứng tên bạn.") },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelDialog = false
                        viewModel.cancelTransfer(req.requestId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HustRed)
                ) {
                    Text("Hủy yêu cầu")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) { Text("Quay lại") }
            }
        )
    }

    if (zoomIndex != null && imagePaths.isNotEmpty()) {
        ZoomableEvidenceDialog(
            imagePaths = imagePaths,
            initialIndex = zoomIndex!!,
            onDismiss = { zoomIndex = null }
        )
    }
}
