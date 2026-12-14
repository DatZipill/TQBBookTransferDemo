package hn.hust.library.transfer.presentation.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hn.hust.library.transfer.domain.model.BookCopy
import hn.hust.library.transfer.domain.model.CardStatus
import hn.hust.library.transfer.domain.model.Student
import hn.hust.library.transfer.domain.model.TransferStatus
import hn.hust.library.transfer.presentation.ui.theme.CardBorder
import hn.hust.library.transfer.presentation.ui.theme.HustRed
import hn.hust.library.transfer.presentation.ui.theme.StatusCancelledBg
import hn.hust.library.transfer.presentation.ui.theme.StatusCancelledFg
import hn.hust.library.transfer.presentation.ui.theme.StatusCompletedBg
import hn.hust.library.transfer.presentation.ui.theme.StatusCompletedFg
import hn.hust.library.transfer.presentation.ui.theme.StatusExpiredBg
import hn.hust.library.transfer.presentation.ui.theme.StatusExpiredFg
import hn.hust.library.transfer.presentation.ui.theme.StatusPendingBg
import hn.hust.library.transfer.presentation.ui.theme.StatusPendingFg
import hn.hust.library.transfer.presentation.ui.theme.StatusRejectedBg
import hn.hust.library.transfer.presentation.ui.theme.StatusRejectedFg
import hn.hust.library.transfer.presentation.ui.theme.TextSecondary
import java.io.File

private val coverPalette = listOf(
    Color(0xFF991B1B),
    Color(0xFF1E3A8A),
    Color(0xFF0F766E),
    Color(0xFF6D28D9),
    Color(0xFFB45309),
    Color(0xFF334155)
)

@Composable
fun BookCoverThumbnail(
    bookCopy: BookCopy,
    modifier: Modifier = Modifier
) {
    val bgColor = coverPalette[bookCopy.coverSeed.mod(coverPalette.size)]
    Box(
        modifier = modifier
            .size(width = 64.dp, height = 88.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, Color.Black.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
    ) {
        // Gáy sách bên trái
        Box(
            modifier = Modifier
                .width(8.dp)
                .height(88.dp)
                .background(Color.White.copy(alpha = 0.25f))
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 11.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = bookCopy.courseCode,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = bookCopy.title,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 12.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size(11.dp)
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "TQB",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun TransferStatusBadge(status: TransferStatus) {
    val (fg, bg) = when (status) {
        TransferStatus.PENDING -> StatusPendingFg to StatusPendingBg
        TransferStatus.COMPLETED -> StatusCompletedFg to StatusCompletedBg
        TransferStatus.REJECTED -> StatusRejectedFg to StatusRejectedBg
        TransferStatus.EXPIRED -> StatusExpiredFg to StatusExpiredBg
        TransferStatus.CANCELLED -> StatusCancelledFg to StatusCancelledBg
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.6f))
    ) {
        Text(
            text = status.name,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun EvidenceThumbnailCard(
    imagePath: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null
) {
    val bitmap = remember(imagePath) { loadBitmapSafely(imagePath) }
    Box(
        modifier = modifier
            .aspectRatio(4f / 3f)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFE2E8F0))
            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(label, fontSize = 12.sp, color = TextSecondary)
            }
        }
        // Label góc dưới
        Surface(
            color = Color.Black.copy(alpha = 0.6f),
            shape = RoundedCornerShape(topEnd = 8.dp),
            modifier = Modifier.align(Alignment.BottomStart)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ZoomIn,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(label, color = Color.White, fontSize = 11.sp)
            }
        }
        if (onRemove != null) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(bottomStart = 8.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clickable(onClick = onRemove)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Xóa ảnh",
                    tint = Color.White,
                    modifier = Modifier
                        .padding(4.dp)
                        .size(16.dp)
                )
            }
        }
    }
}

@Composable
fun ZoomableEvidenceDialog(
    imagePaths: List<String>,
    initialIndex: Int = 0,
    title: String = "Đối soát ảnh hiện trạng",
    onDismiss: () -> Unit
) {
    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, (imagePaths.size - 1).coerceAtLeast(0))) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF0F172A),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "Ảnh ${currentIndex + 1}/${imagePaths.size} · Chụm hoặc chạm đúp để phóng to",
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color.White)
                    }
                }

                val currentPath = imagePaths.getOrNull(currentIndex)
                val bitmap = remember(currentPath) { currentPath?.let { loadBitmapSafely(it) } }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(currentIndex) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = newScale
                                offset = if (newScale > 1f) offset + pan else Offset.Zero
                            }
                        }
                        .pointerInput(currentIndex) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.4f
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Ảnh hiện trạng phóng to",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                )
                        )
                    } else {
                        Text("Không tải được ảnh hiện trạng", color = Color.White)
                    }
                }

                if (imagePaths.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                    ) {
                        imagePaths.indices.forEach { idx ->
                            Button(
                                onClick = {
                                    currentIndex = idx
                                    scale = 1f
                                    offset = Offset.Zero
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (idx == currentIndex) HustRed else Color(0xFF334155)
                                )
                            ) {
                                Text("Ảnh ${idx + 1}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudentQrDialog(
    student: Student,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = HustRed)
                Spacer(Modifier.width(8.dp))
                Text("Mã QR định danh sinh viên")
            }
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(student.fullName, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("MSSV: ${student.studentId} · ${student.faculty}", fontSize = 12.sp, color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    color = Color.White
                ) {
                    DeterministicQrGraphic(
                        payload = student.qrToken,
                        modifier = Modifier
                            .padding(16.dp)
                            .size(168.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = student.qrToken,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HustRed
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Trạng thái thẻ: ${if (student.cardStatus == CardStatus.ACTIVE) "Hoạt động" else "Bị khóa"}",
                    fontSize = 12.sp,
                    color = if (student.cardStatus == CardStatus.ACTIVE) StatusCompletedFg else StatusRejectedFg,
                    textAlign = TextAlign.Center
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng")
            }
        }
    )
}

@Composable
fun DeterministicQrGraphic(
    payload: String,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val gridSize = 21
        val cell = size.width / gridSize
        val hash = payload.hashCode()

        fun drawFinder(startX: Int, startY: Int) {
            drawRect(
                color = Color.Black,
                topLeft = Offset(startX * cell, startY * cell),
                size = Size(7 * cell, 7 * cell)
            )
            drawRect(
                color = Color.White,
                topLeft = Offset((startX + 1) * cell, (startY + 1) * cell),
                size = Size(5 * cell, 5 * cell)
            )
            drawRect(
                color = Color.Black,
                topLeft = Offset((startX + 2) * cell, (startY + 2) * cell),
                size = Size(3 * cell, 3 * cell)
            )
        }

        drawFinder(0, 0)
        drawFinder(gridSize - 7, 0)
        drawFinder(0, gridSize - 7)

        for (y in 0 until gridSize) {
            for (x in 0 until gridSize) {
                val inTopLeft = x < 8 && y < 8
                val inTopRight = x >= gridSize - 8 && y < 8
                val inBottomLeft = x < 8 && y >= gridSize - 8
                if (inTopLeft || inTopRight || inBottomLeft) continue

                val bit = ((hash xor (x * 73856093) xor (y * 19349663)) ushr ((x + y) % 16)) and 1
                if (bit == 1) {
                    drawRect(
                        color = Color(0xFF0F172A),
                        topLeft = Offset(x * cell, y * cell),
                        size = Size(cell * 0.95f, cell * 0.95f)
                    )
                }
            }
        }
    }
}

fun loadBitmapSafely(path: String): Bitmap? {
    return try {
        val file = File(path)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
        BitmapFactory.decodeFile(file.absolutePath, opts)
    } catch (_: Exception) {
        null
    }
}
