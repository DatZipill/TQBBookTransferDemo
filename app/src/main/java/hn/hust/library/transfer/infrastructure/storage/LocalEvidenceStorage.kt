package hn.hust.library.transfer.infrastructure.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import hn.hust.library.transfer.application.port.EvidenceStorage
import hn.hust.library.transfer.application.port.EvidenceUploadItem
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Evidence Storage Adapter cục bộ (tương đương MinIO / S3 Evidence Object Store ở mức demo).
 * Lưu file ảnh bất biến trong thư mục riêng evidences/ và không cho phép ghi đè (NFR3).
 */
class LocalEvidenceStorage(private val context: Context) : EvidenceStorage {

    private val evidenceDir: File
        get() = File(context.filesDir, "evidences").apply { mkdirs() }

    override fun store(
        requestId: String,
        items: List<EvidenceUploadItem>,
        capturedAt: LocalDateTime
    ): List<String> {
        return items.mapIndexed { index, item ->
            val targetFile = File(evidenceDir, "${requestId}_ev${index + 1}.jpg")
            if (targetFile.exists()) {
                return@mapIndexed targetFile.absolutePath
            }
            copyOrGenerateImage(item.sourceUriOrPath, targetFile)
            targetFile.absolutePath
        }
    }

    /**
     * Tạo ảnh JPEG mẫu hiện trạng sách có đóng dấu thời gian phục vụ demo trên thiết bị/máy ảo không tiện chụp sách thật.
     */
    fun createSampleEvidencePhoto(
        bookTitle: String,
        copyId: String,
        angleLabel: String,
        capturedAt: LocalDateTime
    ): String {
        val sampleDir = File(context.cacheDir, "sample_evidences").apply { mkdirs() }
        val fileName = "sample_${System.currentTimeMillis()}_${angleLabel.hashCode().toUInt()}.jpg"
        val file = File(sampleDir, fileName)

        val width = 960
        val height = 720
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Nền bàn thư viện sáng
        canvas.drawColor(Color.parseColor("#ECEFF1"))

        val tablePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D7CCC8")
        }
        canvas.drawRect(0f, 520f, width.toFloat(), height.toFloat(), tablePaint)

        // Bóng cuốn sách
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(45, 0, 0, 0)
        }
        canvas.drawRoundRect(RectF(230f, 110f, 750f, 610f), 22f, 22f, shadowPaint)

        // Bìa sách (màu đỏ HUST hoặc xanh navy tùy góc chụp)
        val coverColor = if (angleLabel.contains("1") || angleLabel.contains("trước", true)) {
            Color.parseColor("#B71C1C")
        } else {
            Color.parseColor("#1E3A5F")
        }
        val coverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = coverColor }
        canvas.drawRoundRect(RectF(210f, 90f, 730f, 590f), 18f, 18f, coverPaint)

        // Gáy sách trắng
        val spinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFF8E1") }
        canvas.drawRect(210f, 90f, 245f, 590f, spinePaint)

        // Khung nhãn trên bìa sách
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(RectF(280f, 150f, 680f, 430f), 14f, 14f, cardPaint)

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = coverColor
            textSize = 30f
            isFakeBoldText = true
        }
        canvas.drawText("THƯ VIỆN TẠ QUANG BỬU", 302f, 205f, headerTextPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 36f
            isFakeBoldText = true
        }
        val displayTitle = if (bookTitle.length > 22) bookTitle.take(20) + "…" else bookTitle
        canvas.drawText(displayTitle, 302f, 280f, titlePaint)

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 26f
        }
        canvas.drawText("Mã bản: $copyId", 302f, 335f, metaPaint)
        canvas.drawText(angleLabel, 302f, 385f, metaPaint)

        // Tem barcode HUST ở góc dưới bìa
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
        canvas.drawRoundRect(RectF(280f, 465f, 680f, 545f), 10f, 10f, badgePaint)
        val tsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 23f
            isFakeBoldText = true
        }
        val ts = capturedAt.format(DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/yyyy"))
        canvas.drawText("Chụp lúc: $ts", 302f, 514f, tsPaint)

        // Watermark góc phải dưới
        val wmBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(180, 15, 23, 42) }
        canvas.drawRoundRect(RectF(560f, 640f, 935f, 695f), 12f, 12f, wmBg)
        val wmText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 22f
        }
        canvas.drawText("HUST · TQB Evidence", 600f, 675f, wmText)

        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        bitmap.recycle()
        return file.absolutePath
    }

    private fun copyOrGenerateImage(source: String, dest: File) {
        if (source.startsWith("content://")) {
            val uri = Uri.parse(source)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
                return
            }
        }
        val srcFile = File(source)
        if (srcFile.exists()) {
            srcFile.copyTo(dest, overwrite = false)
            return
        }
        val fallbackPath = createSampleEvidencePhoto(
            bookTitle = "Giáo trình HUST",
            copyId = dest.nameWithoutExtension,
            angleLabel = "Ảnh hiện trạng",
            capturedAt = LocalDateTime.now()
        )
        File(fallbackPath).copyTo(dest, overwrite = true)
    }
}
