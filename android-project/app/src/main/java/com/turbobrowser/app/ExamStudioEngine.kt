package com.turbobrowser.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

enum class ExamImageFormat(val label: String, val ext: String, val mime: String, val compressFormat: Bitmap.CompressFormat) {
    JPG("JPG", "jpg", "image/jpeg", Bitmap.CompressFormat.JPEG),
    JPEG("JPEG", "jpeg", "image/jpeg", Bitmap.CompressFormat.JPEG),
    PNG("PNG", "png", "image/png", Bitmap.CompressFormat.PNG),
    WEBP(
        "WEBP",
        "webp",
        "image/webp",
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
    )
}

data class ExamPreset(
    val id: String,
    val title: String,
    val category: String, // "Photo", "Sign", "Doc"
    val widthPx: Int,
    val heightPx: Int,
    val minKb: Int,
    val maxKb: Int,
    val format: ExamImageFormat,
    val tip: String
)

data class CompressedOutput(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val format: ExamImageFormat,
    val qualityUsed: Int,
    val savedFileName: String? = null
)

object ExamStudioEngine {

    val presets: List<ExamPreset> = listOf(
        ExamPreset("ssc-photo", "SSC CGL / CHSL / GD / MTS", "Photo", 200, 230, 20, 50, ExamImageFormat.JPG, "Passport photo · Clear white/light background"),
        ExamPreset("ssc-sign", "SSC Signature", "Sign", 140, 60, 10, 20, ExamImageFormat.JPG, "Black/blue ink on pure white paper"),
        ExamPreset("upsc-photo", "UPSC CSE / NDA / CDS", "Photo", 350, 350, 20, 300, ExamImageFormat.JPG, "Square photo · Optional Name + Date strip"),
        ExamPreset("upsc-sign", "UPSC Signature", "Sign", 350, 150, 20, 300, ExamImageFormat.JPG, "Clear horizontal signature"),
        ExamPreset("rrb-photo", "Railway RRB / NTPC / Group D", "Photo", 200, 230, 30, 70, ExamImageFormat.JPG, "Passport photo · Plain light background"),
        ExamPreset("rrb-sign", "Railway RRB Signature", "Sign", 140, 60, 30, 70, ExamImageFormat.JPG, "Running handwriting (no ALL CAPS)"),
        ExamPreset("ibps-photo", "IBPS / SBI Bank PO & Clerk", "Photo", 200, 230, 20, 50, ExamImageFormat.JPG, "Color photo · 4.5 × 3.5 cm ratio"),
        ExamPreset("ibps-sign", "IBPS / SBI Signature", "Sign", 140, 60, 10, 20, ExamImageFormat.JPG, "Black ink recommended"),
        ExamPreset("neet-photo", "NEET UG / JEE Main Photo", "Photo", 200, 250, 10, 200, ExamImageFormat.JPG, "80% face visible with ears · white bg"),
        ExamPreset("neet-sign", "NEET / JEE Signature", "Sign", 140, 60, 4, 30, ExamImageFormat.JPG, "Full signature on white background"),
        ExamPreset("police-photo", "UP Police / State PSC Photo", "Photo", 200, 230, 20, 50, ExamImageFormat.JPG, "Passport photo · Name + DOP strip ready"),
        ExamPreset("pan-photo", "PAN / Passport / Aadhaar", "Photo", 300, 300, 20, 50, ExamImageFormat.JPG, "Clean official square portrait"),
        ExamPreset("cert-doc", "Marksheet / Certificate Scan", "Doc", 0, 0, 100, 300, ExamImageFormat.JPG, "Keeps full aspect ratio · readable text")
    )

    /**
     * Converts grey/yellowish paper shadows in a photographed signature into pure white
     * background with bold dark ink strokes for crisp govt exam acceptance.
     */
    fun enhanceSignatureToWhiteBg(source: Bitmap, inkColor: Int = Color.BLACK): Bitmap {
        val maxW = 1200
        val scaled = if (source.width > maxW) {
            val h = (source.height * (maxW.toFloat() / source.width)).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, maxW, h, true)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        var sumLum = 0L
        for (px in pixels) {
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            sumLum += (0.299 * r + 0.587 * g + 0.114 * b).toInt()
        }
        val avgLum = (sumLum / pixels.size.coerceAtLeast(1)).toInt()
        val threshold = (avgLum - 34).coerceIn(85, 175)

        val inkR = Color.red(inkColor)
        val inkG = Color.green(inkColor)
        val inkB = Color.blue(inkColor)

        val outPixels = IntArray(pixels.size)
        for (i in pixels.indices) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val lum = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            if (lum < threshold) {
                val strength = ((threshold - lum).toFloat() / threshold.toFloat()).coerceIn(0.35f, 1f)
                val outR = (255 - (255 - inkR) * strength).toInt().coerceIn(0, 255)
                val outG = (255 - (255 - inkG) * strength).toInt().coerceIn(0, 255)
                val outB = (255 - (255 - inkB) * strength).toInt().coerceIn(0, 255)
                outPixels[i] = Color.rgb(outR, outG, outB)
            } else {
                outPixels[i] = Color.WHITE
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Adds an official white strip at the bottom of a passport photo containing Name & Date of Photo (DOP),
     * required by SSC / Railway / Police / State PSC forms.
     */
    fun addNameAndDateStrip(source: Bitmap, nameText: String, dateText: String): Bitmap {
        val cleanName = nameText.trim().uppercase()
        val cleanDate = dateText.trim()
        if (cleanName.isBlank() && cleanDate.isBlank()) return source

        val w = source.width
        val h = source.height
        val stripH = (h * 0.22f).toInt().coerceAtLeast(44)
        val out = Bitmap.createBitmap(w, h + stripH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val lines = mutableListOf<String>()
        if (cleanName.isNotBlank()) lines.add(cleanName)
        if (cleanDate.isNotBlank()) lines.add("DOP: $cleanDate")

        val baseSize = if (lines.size == 2) stripH * 0.34f else stripH * 0.44f
        textPaint.textSize = baseSize.coerceIn(10f, 46f)

        val maxWidth = w * 0.92f
        val longest = lines.maxByOrNull { it.length }.orEmpty()
        while (textPaint.measureText(longest) > maxWidth && textPaint.textSize > 8f) {
            textPaint.textSize -= 1f
        }

        val startY = h + stripH / 2f
        if (lines.size == 1) {
            canvas.drawText(lines[0], w / 2f, startY + textPaint.textSize * 0.33f, textPaint)
        } else {
            canvas.drawText(lines[0], w / 2f, h + stripH * 0.42f, textPaint)
            canvas.drawText(lines[1], w / 2f, h + stripH * 0.82f, textPaint)
        }
        return out
    }

    /**
     * Resizes bitmap cleanly onto a white canvas (never stretches text or cuts edges for signatures/docs).
     */
    fun resizeExact(source: Bitmap, targetW: Int, targetH: Int, cropCenter: Boolean = false): Bitmap {
        if (targetW <= 0 || targetH <= 0) return source
        val out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val srcRatio = source.width.toFloat() / source.height.toFloat().coerceAtLeast(1f)
        val dstRatio = targetW.toFloat() / targetH.toFloat().coerceAtLeast(1f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        if (cropCenter) {
            val srcRect = if (srcRatio > dstRatio) {
                val cropW = (source.height * dstRatio).toInt()
                val left = ((source.width - cropW) / 2).coerceAtLeast(0)
                Rect(left, 0, left + cropW, source.height)
            } else {
                val cropH = (source.width / dstRatio).toInt()
                val top = ((source.height - cropH) / 2).coerceAtLeast(0)
                Rect(0, top, source.width, top + cropH)
            }
            canvas.drawBitmap(source, srcRect, Rect(0, 0, targetW, targetH), paint)
        } else {
            val drawW: Int
            val drawH: Int
            if (srcRatio > dstRatio) {
                drawW = targetW
                drawH = (targetW / srcRatio).toInt().coerceAtLeast(1)
            } else {
                drawH = targetH
                drawW = (targetH * srcRatio).toInt().coerceAtLeast(1)
            }
            val left = (targetW - drawW) / 2
            val top = (targetH - drawH) / 2
            canvas.drawBitmap(source, null, Rect(left, top, left + drawW, top + drawH), paint)
        }
        return out
    }

    /**
     * Mathematically compresses any bitmap to fit <= targetBytes in JPG / JPEG / PNG / WEBP.
     * Uses binary search over quality first, then gently scales down dimensions only if required.
     */
    fun compressToTargetBytes(
        input: Bitmap,
        targetBytes: Long,
        format: ExamImageFormat,
        exactW: Int = 0,
        exactH: Int = 0,
        cropCenterForPhoto: Boolean = false
    ): CompressedOutput {
        var working = if (exactW > 0 && exactH > 0) {
            resizeExact(input, exactW, exactH, cropCenter = cropCenterForPhoto)
        } else {
            input
        }

        // Convert to opaque white-backed bitmap for JPEG so transparent PNGs never turn black
        if (format == ExamImageFormat.JPG || format == ExamImageFormat.JPEG) {
            val opaque = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(opaque)
            c.drawColor(Color.WHITE)
            c.drawBitmap(working, 0f, 0f, null)
            working = opaque
        }

        val safeTarget = targetBytes.coerceAtLeast(4 * 1024L)
        var bestBytes = encode(working, format, 92)
        var bestQuality = 92

        if (bestBytes.size <= safeTarget) {
            // Try highest possible quality still <= target
            return CompressedOutput(bestBytes, working.width, working.height, format, bestQuality)
        }

        // PNG is lossless; only scaling reduces size
        if (format == ExamImageFormat.PNG) {
            var scale = 0.85f
            while (scale >= 0.15f) {
                val nw = (working.width * scale).toInt().coerceAtLeast(60)
                val nh = (working.height * scale).toInt().coerceAtLeast(30)
                val resized = Bitmap.createScaledBitmap(working, nw, nh, true)
                val bytes = encode(resized, format, 100)
                bestBytes = bytes
                working = resized
                if (bytes.size <= safeTarget) {
                    return CompressedOutput(bytes, working.width, working.height, format, 100)
                }
                scale -= 0.12f
            }
            return CompressedOutput(bestBytes, working.width, working.height, format, 100)
        }

        // Binary search quality for JPG / JPEG / WEBP
        for (attempt in 0..5) {
            var lo = 8
            var hi = 96
            var matchedBytes: ByteArray? = null
            var matchedQ = 8
            while (lo <= hi) {
                val mid = (lo + hi) / 2
                val attemptBytes = encode(working, format, mid)
                if (attemptBytes.size <= safeTarget) {
                    matchedBytes = attemptBytes
                    matchedQ = mid
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            if (matchedBytes != null) {
                return CompressedOutput(matchedBytes, working.width, working.height, format, matchedQ)
            }
            // Still bigger than target even at quality 8 → scale down gently and retry
            val nw = (working.width * 0.82f).toInt().coerceAtLeast(64)
            val nh = (working.height * 0.82f).toInt().coerceAtLeast(32)
            working = Bitmap.createScaledBitmap(working, nw, nh, true)
            bestBytes = encode(working, format, 12)
            bestQuality = 12
        }

        return CompressedOutput(bestBytes, working.width, working.height, format, bestQuality)
    }

    private fun encode(bmp: Bitmap, format: ExamImageFormat, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        bmp.compress(format.compressFormat, quality.coerceIn(5, 100), baos)
        return baos.toByteArray()
    }

    fun formatBytes(bytes: Long): String {
        return if (bytes >= 1024L * 1024L) {
            String.format("%.2f MB", bytes.toFloat() / (1024f * 1024f))
        } else {
            String.format("%.1f KB", bytes.toFloat() / 1024f)
        }
    }

    /**
     * Saves the final exam photo/signature directly into Pictures/TurboExamStudio/
     * so it shows immediately in Phone Gallery & exam form upload pickers!
     */
    fun saveToGallery(context: Context, prefix: String, output: CompressedOutput): String? {
        val safePrefix = prefix.replace(Regex("[^A-Za-z0-9_-]"), "_").take(26).ifBlank { "Exam" }
        val fileName = "${safePrefix}_${output.width}x${output.height}_${System.currentTimeMillis() % 100000}.${output.format.ext}"

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, output.format.mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TurboExamStudio")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
                resolver.openOutputStream(uri)?.use { it.write(output.bytes) }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                fileName
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "TurboExamStudio")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { it.write(output.bytes) }
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(output.format.mime), null)
                fileName
            }
        } catch (_: Exception) {
            null
        }
    }
}
