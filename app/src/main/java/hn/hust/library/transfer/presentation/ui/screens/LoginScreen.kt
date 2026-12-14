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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hn.hust.library.transfer.domain.model.CardStatus
import hn.hust.library.transfer.domain.model.Student
import hn.hust.library.transfer.presentation.ui.theme.CardBorder
import hn.hust.library.transfer.presentation.ui.theme.HustRed
import hn.hust.library.transfer.presentation.ui.theme.HustRedSoft
import hn.hust.library.transfer.presentation.ui.theme.LibrarianNavy
import hn.hust.library.transfer.presentation.ui.theme.StatusCompletedFg
import hn.hust.library.transfer.presentation.ui.theme.StatusRejectedFg
import hn.hust.library.transfer.presentation.ui.theme.SurfaceGray
import hn.hust.library.transfer.presentation.ui.theme.TextPrimary
import hn.hust.library.transfer.presentation.ui.theme.TextSecondary
import hn.hust.library.transfer.presentation.viewmodel.TqbViewModel

@Composable
fun LoginScreen(viewModel: TqbViewModel) {
    var mssvInput by remember { mutableStateOf("20224001") }
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceGray)
            .verticalScroll(scroll)
    ) {
        // Banner Đỏ Bách Khoa
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(HustRed)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 28.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.LocalLibrary,
                                contentDescription = null,
                                tint = HustRed,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "THƯ VIỆN TẠ QUANG BỬU",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = "TQB Book Transfer",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Phân hệ Chuyển quyền mượn sách trực tuyến · Đại học Bách Khoa Hà Nội",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 14.sp
                )
            }
        }

        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Đăng nhập SSO thủ công
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.School, contentDescription = null, tint = HustRed)
                        Spacer(Modifier.width(8.dp))
                        Text("Đăng nhập tài khoản HUST SSO", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tích hợp giả lập eHUST / iCTSV (AuthPort · NFR3)",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = mssvInput,
                        onValueChange = { mssvInput = it },
                        label = { Text("MSSV (vd: 20224001, 20235002)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { viewModel.loginAsStudent(mssvInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = HustRed),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Đăng nhập Sinh viên")
                    }
                }
            }

            // Chọn nhanh vai trò Demo
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Chọn nhanh tài khoản Demo", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "Chạm để chuyển nhanh giữa 3 vai trò theo Thiết kế (SV A chuyển → SV B nhận → Thủ thư đối soát):",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )

                    viewModel.allStudents.forEach { st ->
                        val roleTag = when (st.studentId) {
                            "20224001" -> "SV A · Người gửi mẫu (5 sách)"
                            "20235002" -> "SV B · Người nhận mẫu"
                            "20236110" -> "SV C · Bạn học / chuỗi luân chuyển"
                            "20224999" -> "Test QT04 · Thẻ bị khóa"
                            "20215678" -> "Test QT04 · Đủ 5/5 sách"
                            else -> st.faculty
                        }
                        DemoAccountRow(
                            title = "${st.fullName} (${st.studentId})",
                            subtitle = roleTag,
                            isLocked = st.cardStatus == CardStatus.LOCKED,
                            isLibrarian = false,
                            onClick = { viewModel.loginAsStudent(st.studentId) }
                        )
                    }

                    HorizontalDivider(color = CardBorder)

                    DemoAccountRow(
                        title = "Thủ thư: Trần Thị C (LIB-001)",
                        subtitle = "Cổng quản trị (UI-05 Tra cứu lịch sử · UI-06 Cấu hình quy tắc)",
                        isLocked = false,
                        isLibrarian = true,
                        onClick = { viewModel.loginAsLibrarian() }
                    )
                }
            }
        }
    }
}

@Composable
fun DemoAccountRow(
    title: String,
    subtitle: String,
    isLocked: Boolean,
    isLibrarian: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isLibrarian) Color(0xFFF1F5F9) else Color(0xFFFAFAFA),
        border = BorderStroke(1.dp, if (isLibrarian) LibrarianNavy.copy(alpha = 0.25f) else CardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isLibrarian -> LibrarianNavy
                            isLocked -> Color(0xFFFEE2E2)
                            else -> HustRedSoft
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isLibrarian -> Icons.Default.AdminPanelSettings
                        isLocked -> Icons.Default.Block
                        else -> Icons.Default.Person
                    },
                    contentDescription = null,
                    tint = when {
                        isLibrarian -> Color.White
                        isLocked -> StatusRejectedFg
                        else -> HustRed
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = TextPrimary)
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    color = if (isLocked) StatusRejectedFg else TextSecondary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun QuickAccountSwitcherDialog(
    viewModel: TqbViewModel,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chuyển nhanh vai trò Demo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Chuyển vai trò tức thời để kiểm thử luồng 2 sinh viên và cổng thủ thư trên cùng thiết bị:",
                    fontSize = 12.sp,
                    color = TextSecondary
                )
                viewModel.allStudents.forEach { st ->
                    val statusLabel = if (st.cardStatus == CardStatus.ACTIVE) {
                        "Thẻ hoạt động · ${st.activeLoanCount}/${st.maxLoanLimit} cuốn"
                    } else {
                        "Thẻ đang bị KHÓA"
                    }
                    DemoAccountRow(
                        title = "${st.fullName} (${st.studentId})",
                        subtitle = statusLabel,
                        isLocked = st.cardStatus == CardStatus.LOCKED,
                        isLibrarian = false,
                        onClick = { viewModel.loginAsStudent(st.studentId) }
                    )
                }
                DemoAccountRow(
                    title = "Thủ thư: Trần Thị C (LIB-001)",
                    subtitle = "Cổng quản trị UI-05 / UI-06",
                    isLocked = false,
                    isLibrarian = true,
                    onClick = { viewModel.loginAsLibrarian() }
                )
                HorizontalDivider(color = CardBorder)
                TextButton(
                    onClick = { viewModel.simulateExpiredSession() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Giả lập Token SSO hết hạn (401)", color = StatusRejectedFg)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.logout() }) {
                Text("Đăng xuất")
            }
        }
    )
}
