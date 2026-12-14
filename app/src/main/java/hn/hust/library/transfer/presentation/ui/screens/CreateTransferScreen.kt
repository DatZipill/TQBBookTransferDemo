package hn.hust.library.transfer.presentation.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import hn.hust.library.transfer.presentation.ui.components.BookCoverThumbnail
import hn.hust.library.transfer.presentation.ui.components.DeterministicQrGraphic
import hn.hust.library.transfer.presentation.ui.components.EvidenceThumbnailCard
import hn.hust.library.transfer.presentation.ui.components.ZoomableEvidenceDialog
import hn.hust.library.transfer.presentation.ui.theme.CardBorder
import hn.hust.library.transfer.presentation.ui.theme.HustRed
import hn.hust.library.transfer.presentation.ui.theme.StatusCompletedBg
import hn.hust.library.transfer.presentation.ui.theme.StatusCompletedFg
import hn.hust.library.transfer.presentation.ui.theme.StatusRejectedBg
import hn.hust.library.transfer.presentation.ui.theme.StatusRejectedFg
import hn.hust.library.transfer.presentation.ui.theme.SurfaceGray
import hn.hust.library.transfer.presentation.ui.theme.TextPrimary
import hn.hust.library.transfer.presentation.ui.theme.TextSecondary
import hn.hust.library.transfer.presentation.viewmodel.TqbViewModel
import java.io.File
import java.time.format.DateTimeFormatter

private val CHECKLIST_OPTIONS = listOf(
    "Bìa nguyên vẹn",
    "Không rách / mất trang",
    "Có ghi chú, vết bẩn",
    "Gáy sách chắc chắn"
)

/**
 * UI-02: Tạo yêu cầu chuyển sách (khớp Hình 4.18 & UC02).
 */
@Composable
fun CreateTransferScreen(viewModel: TqbViewModel) {
    val draft = viewModel.draftState ?: return
    val context = LocalContext.current
    val scroll = rememberScrollState()

    var pendingCameraPath by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var zoomIndex by remember { mutableStateOf<Int?>(null) }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val path = pendingCameraPath
        if (success && path != null && File(path).exists()) {
            viewModel.addPhotoPath(path)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = pendingCameraUri
            if (uri != null) takePictureLauncher.launch(uri)
        } else {
            // Fallback tự động tạo ảnh mẫu nếu người dùng từ chối quyền Camera hoặc chạy trên thiết bị không có camera
            viewModel.addDemoSamplePhoto()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.addPhotoPath(uri.toString())
        }
    }

    fun launchCameraCapture() {
        val camDir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(camDir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraPath = file.absolutePath
        pendingCameraUri = uri

        val hasCamera = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        if (!hasCamera) {
            viewModel.addDemoSamplePhoto()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceGray)
    ) {
        // TopAppBar đỏ Bách Khoa
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(HustRed)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.cancelDraftAndReturnHome() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Hủy soạn", tint = Color.White)
            }
            Text(
                text = "Chuyển quyền mượn",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Thông tin cuốn sách
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookCoverThumbnail(bookCopy = draft.loanItem.bookCopy)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "${draft.loanItem.bookCopy.title} – ${draft.loanItem.bookCopy.copyId}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Hạn trả hiện tại: ${draft.loanItem.loan.dueDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))}",
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                        Text(
                            text = "Số lần đã chuyển: ${draft.loanItem.loan.transferCount}/${draft.loanItem.policy.maxTransferCount}",
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Bước 1: Định danh người nhận (MSSV hoặc QR)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("MSSV người nhận", fontWeight = FontWeight.Bold, fontSize = 14.sp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = draft.receiverInput,
                            onValueChange = { viewModel.updateReceiverInput(it) },
                            placeholder = { Text("VD: 20235002") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { viewModel.lookupReceiver(draft.receiverInput, isQrToken = false) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Kiểm tra", modifier = Modifier.size(18.dp))
                        }
                        OutlinedButton(
                            onClick = { viewModel.openQrScanner() },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("QR", fontWeight = FontWeight.Bold)
                        }
                    }

                    // Gợi ý nhanh để demo & test các kịch bản TC03, TC04, TC05
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = { viewModel.lookupReceiver("20235002") },
                            label = { Text("20235002 (SV B)", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = { viewModel.lookupReceiver("20236110") },
                            label = { Text("20236110 (SV C)", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = { viewModel.lookupReceiver("20224999") },
                            label = { Text("20224999 (Khóa thẻ)", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = { viewModel.lookupReceiver("20215678") },
                            label = { Text("20215678 (5/5 sách)", fontSize = 11.sp) }
                        )
                    }

                    // Kết quả kiểm tra sơ bộ QT01 - QT04
                    draft.lookupOutcome?.let { outcome ->
                        val ok = outcome.success
                        Surface(
                            color = if (ok) StatusCompletedBg else StatusRejectedBg,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, (if (ok) StatusCompletedFg else StatusRejectedFg).copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Error,
                                    contentDescription = null,
                                    tint = if (ok) StatusCompletedFg else StatusRejectedFg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = outcome.message,
                                    color = if (ok) StatusCompletedFg else StatusRejectedFg,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Bước 2: Ảnh hiện trạng (1 - 2 ảnh) theo QT05, SR3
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
                        Text("Ảnh hiện trạng (1–2 ảnh)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("${draft.imagePaths.size}/2 ảnh", fontSize = 12.sp, color = TextSecondary)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        draft.imagePaths.forEachIndexed { idx, path ->
                            EvidenceThumbnailCard(
                                imagePath = path,
                                label = "Ảnh ${idx + 1}",
                                onClick = { zoomIndex = idx },
                                onRemove = { viewModel.removePhoto(path) },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (draft.imagePaths.size < 2) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(4f / 3f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFF8FAFC))
                                    .border(1.5.dp, Color(0xFF94A3B8), RoundedCornerShape(10.dp))
                                    .clickable { launchCameraCapture() },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.AddAPhoto, contentDescription = null, tint = HustRed)
                                    Spacer(Modifier.height(4.dp))
                                    Text("+ Chụp ảnh", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HustRed)
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.addDemoSamplePhoto() },
                            enabled = draft.imagePaths.size < 2,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ảnh mẫu (Demo)", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            enabled = draft.imagePaths.size < 2,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Thư viện ảnh", fontSize = 12.sp)
                        }
                    }
                }
            }

            // Bước 3: Checklist tình trạng
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Checklist tình trạng", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(Modifier.height(6.dp))
                    CHECKLIST_OPTIONS.forEach { opt ->
                        val checked = opt in draft.selectedChecklist
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.toggleChecklistItem(opt) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { viewModel.toggleChecklistItem(opt) },
                                colors = CheckboxDefaults.colors(checkedColor = HustRed)
                            )
                            Text(opt, fontSize = 13.sp, color = TextPrimary)
                        }
                    }
                }
            }

            // Nút hành động
            Button(
                onClick = { viewModel.submitDraftTransfer() },
                colors = ButtonDefaults.buttonColors(containerColor = HustRed),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Gửi yêu cầu chuyển quyền", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = { viewModel.cancelDraftAndReturnHome() },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Text("Hủy", color = TextPrimary)
            }
        }
    }

    if (zoomIndex != null) {
        ZoomableEvidenceDialog(
            imagePaths = draft.imagePaths,
            initialIndex = zoomIndex!!,
            onDismiss = { zoomIndex = null }
        )
    }
}

/**
 * UI-02a: Quét mã QR người nhận (Hỗ trợ Camera2 preview thật + thẻ QR mẫu sinh viên HUST để demo).
 */
@Composable
fun QrScannerScreen(viewModel: TqbViewModel) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var customQrInput by remember { mutableStateOf("") }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.closeQrScanner() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = Color.White)
            }
            Text(
                "Quét mã QR người nhận (UI-02a)",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        }

        // Khung Camera Preview
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            if (hasCameraPermission && context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
                SimpleCameraPreview(modifier = Modifier.fillMaxSize())
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Khung ngắm Camera QR (eHUST / iCTSV)",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 13.sp
                    )
                }
            }

            // Khung ngắm QR vuông màu đỏ/trắng ở giữa
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .border(2.5.dp, Color(0xFFEF4444), RoundedCornerShape(14.dp))
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Chạm thẻ QR sinh viên HUST để mô phỏng quét tức thì:",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )

            viewModel.allStudents
                .filter { it.studentId != viewModel.currentStudent?.studentId }
                .forEach { st ->
                    Surface(
                        color = Color(0xFF1E293B),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF334155)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.lookupReceiver(st.qrToken, isQrToken = true)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = Color.White, shape = RoundedCornerShape(6.dp)) {
                                DeterministicQrGraphic(
                                    payload = st.qrToken,
                                    modifier = Modifier
                                        .padding(4.dp)
                                        .size(38.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${st.fullName} (${st.studentId})", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(st.qrToken, color = Color(0xFF94A3B8), fontSize = 11.sp)
                            }
                            Text("Quét →", color = Color(0xFFFCA5A5), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

            Spacer(Modifier.height(4.dp))
            Text("Hoặc nhập chuỗi QR để test lỗi 404 (TC04):", color = Color(0xFFCBD5E1), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customQrInput,
                    onValueChange = { customQrInput = it },
                    placeholder = { Text("VD: QR-INVALID", color = Color(0xFF94A3B8)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                Button(
                    onClick = { viewModel.lookupReceiver(customQrInput.ifBlank { "QR-INVALID" }, isQrToken = true) },
                    colors = ButtonDefaults.buttonColors(containerColor = HustRed)
                ) {
                    Text("Tra cứu")
                }
            }
        }
    }
}

@Composable
private fun SimpleCameraPreview(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val cameraManager = remember { context.getSystemService(Context.CAMERA_SERVICE) as CameraManager }
    var activeDevice by remember { mutableStateOf<CameraDevice?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            activeDevice?.close()
            activeDevice = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
                        try {
                            val cameraId = cameraManager.cameraIdList.firstOrNull() ?: return
                            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                                return
                            }
                            cameraManager.openCamera(
                                cameraId,
                                object : CameraDevice.StateCallback() {
                                    override fun onOpened(camera: CameraDevice) {
                                        activeDevice = camera
                                        val surface = Surface(surfaceTexture)
                                        val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                                            addTarget(surface)
                                        }
                                        @Suppress("DEPRECATION")
                                        camera.createCaptureSession(
                                            listOf(surface),
                                            object : CameraCaptureSession.StateCallback() {
                                                override fun onConfigured(session: CameraCaptureSession) {
                                                    try {
                                                        session.setRepeatingRequest(builder.build(), null, Handler(Looper.getMainLooper()))
                                                    } catch (_: Exception) {
                                                    }
                                                }

                                                override fun onConfigureFailed(session: CameraCaptureSession) {}
                                            },
                                            Handler(Looper.getMainLooper())
                                        )
                                    }

                                    override fun onDisconnected(camera: CameraDevice) {
                                        camera.close()
                                    }

                                    override fun onError(camera: CameraDevice, error: Int) {
                                        camera.close()
                                    }
                                },
                                Handler(Looper.getMainLooper())
                            )
                        } catch (_: Exception) {
                        }
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {}
                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
                }
            }
        }
    )
}
