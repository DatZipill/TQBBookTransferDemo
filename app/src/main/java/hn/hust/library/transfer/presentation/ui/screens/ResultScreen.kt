package hn.hust.library.transfer.presentation.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hn.hust.library.transfer.application.transfer.AppErrorCode
import hn.hust.library.transfer.presentation.ui.components.TransferStatusBadge
import hn.hust.library.transfer.presentation.ui.theme.CardBorder
import hn.hust.library.transfer.presentation.ui.theme.HustRed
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
import java.time.format.DateTimeFormatter

/**
 * UI-07: Màn hình Kết quả / Thông báo lỗi (Hình 4.17, Bảng 4.22, Phụ lục A.7).
 */
@Composable
fun ResultScreen(viewModel: TqbViewModel) {
    val result = viewModel.lastResult
    val isSuccess = result?.success == true
    val isWarning = !isSuccess && (result?.errorCode == AppErrorCode.CIRCULATION_CORE_UNAVAILABLE ||
        result?.errorCode == AppErrorCode.PENDING_TRANSFER_EXISTS)

    val accentFg = when {
        isSuccess -> StatusCompletedFg
        isWarning -> StatusPendingFg
        else -> StatusRejectedFg
    }
    val accentBg = when {
        isSuccess -> StatusCompletedBg
        isWarning -> StatusPendingBg
        else -> StatusRejectedBg
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceGray)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(HustRed)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                text = "Kết quả xử lý giao dịch (UI-07)",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(accentBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isSuccess -> Icons.Default.CheckCircle
                        isWarning -> Icons.Default.Warning
                        else -> Icons.Default.Error
                    },
                    contentDescription = null,
                    tint = accentFg,
                    modifier = Modifier.size(44.dp)
                )
            }

            Text(
                text = viewModel.lastResultHeadline.ifBlank {
                    if (isSuccess) "Thao tác thành công" else "Thao tác không thành công"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            if (result != null) {
                if (result.errorCode != null) {
                    Surface(
                        color = accentBg,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, accentFg.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "HTTP ${result.errorCode.httpStatus} · ${result.errorCode.name}",
                            color = accentFg,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, CardBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(result.message, fontSize = 14.sp, color = TextPrimary)

                        if (result.details.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Quy tắc / Chi tiết:", fontSize = 12.sp, color = TextSecondary)
                                Text(
                                    result.details.joinToString(", "),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentFg
                                )
                            }
                        }

                        result.status?.let { st ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Trạng thái yêu cầu: ", fontSize = 13.sp, color = TextSecondary)
                                TransferStatusBadge(st)
                            }
                        }

                        result.requestId?.let { id ->
                            ResultMetaRow("Mã yêu cầu", id)
                        }
                        result.recordId?.let { rec ->
                            ResultMetaRow("Mã biên bản bất biến", rec)
                        }
                        result.expiresAt?.let { exp ->
                            ResultMetaRow(
                                "Hạn xác nhận",
                                exp.format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy"))
                            )
                        }
                        result.idempotencyKey?.let { key ->
                            ResultMetaRow("Idempotency-Key", key.take(18) + "…")
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            // Các nút hành động theo đúng Phụ lục A.6 & A.7
            if (!isSuccess && (result?.errorCode == AppErrorCode.CIRCULATION_CORE_UNAVAILABLE ||
                    result?.errorCode == AppErrorCode.VALIDATION_ERROR)
            ) {
                Button(
                    onClick = { viewModel.retryFromResult() },
                    colors = ButtonDefaults.buttonColors(containerColor = HustRed),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (result.errorCode == AppErrorCode.CIRCULATION_CORE_UNAVAILABLE) {
                            "Thử lại (giữ nguyên Idempotency-Key)"
                        } else {
                            "Quay lại chỉnh sửa (UI-02)"
                        }
                    )
                }
            }

            Button(
                onClick = { viewModel.navigateFromResultToHistory() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSuccess) HustRed else Color(0xFF1E293B)
                ),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Xem Yêu cầu & Lịch sử (UI-04)")
            }

            OutlinedButton(
                onClick = { viewModel.navigateToStudentHome(StudentTab.LOANS) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Về Sách đang mượn (UI-01)")
            }
        }
    }
}

@Composable
private fun ResultMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = TextSecondary)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    }
}
