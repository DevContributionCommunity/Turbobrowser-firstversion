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
import java.util.zip.CRC32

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

enum class ExamSizeMode(val label: String) {
    AUTO("Auto Fit"),
    INCREASE("Increase ↑"),
    COMPRESS("Compress ↓")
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
    val actionNote: String = "",
    val savedFileName: String? = null
)

object ExamStudioEngine {

    const val MAX_TARGET_BYTES = 50L * 1024L * 1024L // 50 MB safe mobile cap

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
     * Adjusts an image cleanly to the exact target size in JPG / JPEG / PNG / WEBP:
     * - Compresses DOWN cleanly when target < encoded size (or mode == COMPRESS).
     * - Increases UP cleanly to exact target size when target > encoded size (or mode == INCREASE),
     *   encoding at 100% quality first and using 100% spec-compliant metadata padding (JPEG COM, PNG tEXt CRC32, RIFF JUNK).
     */
    fun compressToTargetBytes(
        input: Bitmap,
        targetBytes: Long,
        format: ExamImageFormat,
        exactW: Int = 0,
        exactH: Int = 0,
        cropCenterForPhoto: Boolean = false,
        mode: ExamSizeMode = ExamSizeMode.AUTO,
        originalBytes: ByteArray? = null,
        originalMatchesFormat: Boolean = false
    ): CompressedOutput {
        val safeTarget = targetBytes.coerceIn(4 * 1024L, MAX_TARGET_BYTES)
        val didResize = exactW > 0 && exactH > 0
        var working = if (didResize) {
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

        // Start from original exact bytes when user didn't resize/stamp/convert and wants to keep or grow size
        val baseHighBytes: ByteArray = if (
            originalBytes != null &&
            !didResize &&
            originalMatchesFormat &&
            mode != ExamSizeMode.COMPRESS &&
            originalBytes.size <= safeTarget
        ) {
            originalBytes
        } else {
            encode(working, format, 100)
        }

        // Case 1: User explicitly wants INCREASE mode
        if (mode == ExamSizeMode.INCREASE) {
            val boosted = if (baseHighBytes.size < safeTarget) {
                padValidImageToTarget(baseHighBytes, safeTarget.toInt(), format)
            } else {
                baseHighBytes
            }
            val note = if (boosted.size > baseHighBytes.size) {
                "Increased to target (100% quality)"
            } else {
                "Already at/above target (100% quality kept)"
            }
            return CompressedOutput(boosted, working.width, working.height, format, 100, note)
        }

        // Case 2: AUTO mode and current 100% quality file is SMALLER than requested target → NEVER shrink! Boost up to target!
        if (mode == ExamSizeMode.AUTO && baseHighBytes.size < safeTarget) {
            val boosted = padValidImageToTarget(baseHighBytes, safeTarget.toInt(), format)
            val note = if (boosted.size > baseHighBytes.size) {
                "Increased to target (100% quality)"
            } else {
                "Original quality kept"
            }
            return CompressedOutput(boosted, working.width, working.height, format, 100, note)
        }

        // Case 3: Exact fit already
        if (baseHighBytes.size == safeTarget.toInt()) {
            return CompressedOutput(baseHighBytes, working.width, working.height, format, 100, "Exact target fit")
        }

        // Case 4: COMPRESS mode (or AUTO when baseHighBytes > safeTarget) → compress cleanly <= targetBytes
        if (format == ExamImageFormat.PNG) {
            var scale = 0.86f
            var bestBytes = baseHighBytes
            while (scale >= 0.14f) {
                val nw = (working.width * scale).toInt().coerceAtLeast(60)
                val nh = (working.height * scale).toInt().coerceAtLeast(30)
                val resized = Bitmap.createScaledBitmap(working, nw, nh, true)
                val bytes = encode(resized, format, 100)
                bestBytes = bytes
                working = resized
                if (bytes.size <= safeTarget) {
                    return CompressedOutput(bytes, working.width, working.height, format, 100, "Compressed")
                }
                scale -= 0.12f
            }
            return CompressedOutput(bestBytes, working.width, working.height, format, 100, "Compressed to minimum possible")
        }

        // Binary search quality for JPG / JPEG / WEBP
        var bestBytes = baseHighBytes
        var bestQuality = 95
        for (attempt in 0..5) {
            var lo = 8
            var hi = 99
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
                return CompressedOutput(matchedBytes, working.width, working.height, format, matchedQ, "Compressed")
            }
            val nw = (working.width * 0.82f).toInt().coerceAtLeast(64)
            val nh = (working.height * 0.82f).toInt().coerceAtLeast(32)
            working = Bitmap.createScaledBitmap(working, nw, nh, true)
            bestBytes = encode(working, format, 12)
            bestQuality = 12
        }

        return CompressedOutput(bestBytes, working.width, working.height, format, bestQuality, "Compressed")
    }

    /**
     * Pads an image file strictly according to official format specs so it remains 100% valid
     * in Android Gallery, Chrome, Windows, and all Indian Govt Exam upload portals:
     * - JPG/JPEG: ISO/IEC 10918-1 COM (0xFF 0xFE) comment marker segments right after SOI (0xFF 0xD8).
     * - PNG: W3C PNG ancillary tEXt chunk with real CRC-32 right before IEND.
     * - WEBP: RIFF JUNK chunk appended cleanly with updated RIFF file-size header.
     */
    private fun padValidImageToTarget(src: ByteArray, targetSize: Int, format: ExamImageFormat): ByteArray {
        val needed = targetSize - src.size
        if (needed <= 8) return src

        return try {
            when (format) {
                ExamImageFormat.JPG, ExamImageFormat.JPEG -> padJpegWithComSegments(src, targetSize)
                ExamImageFormat.PNG -> padPngWithTextChunk(src, targetSize)
                ExamImageFormat.WEBP -> padWebpWithJunkChunk(src, targetSize)
            }
        } catch (_: Exception) {
            src
        }
    }

    private fun padJpegWithComSegments(src: ByteArray, targetSize: Int): ByteArray {
        // Verify JPEG SOI marker: FF D8
        if (src.size < 4 || (src[0].toInt() and 0xFF) != 0xFF || (src[1].toInt() and 0xFF) != 0xD8) {
            return src
        }
        val needed = targetSize - src.size
        if (needed < 4) return src

        val out = ByteArrayOutputStream(targetSize)
        // Write SOI
        out.write(src, 0, 2)

        // Emit valid COM (FF FE <lenHi> <lenLo> <spaces>) segments; max total segment payload = 65533 bytes (len = 65535)
        var remaining = needed
        val maxPayload = 65531
        val spacesBuf = ByteArray(maxPayload) { 0x20 } // ASCII space — guaranteed no 0xFF marker collision
        while (remaining >= 4) {
            val payloadLen = minOf(remaining - 4, maxPayload)
            // Avoid leaving 1..3 orphan bytes that cannot form a valid COM segment
            val after = remaining - (payloadLen + 4)
            val safePayloadLen = if (after in 1..3 && payloadLen > 4) payloadLen - 4 else payloadLen
            val segLenField = safePayloadLen + 2
            out.write(0xFF)
            out.write(0xFE)
            out.write((segLenField shr 8) and 0xFF)
            out.write(segLenField and 0xFF)
            if (safePayloadLen > 0) {
                out.write(spacesBuf, 0, safePayloadLen)
            }
            remaining -= (safePayloadLen + 4)
        }

        // Write rest of original valid JPEG stream
        out.write(src, 2, src.size - 2)
        return out.toByteArray()
    }

    private fun padPngWithTextChunk(src: ByteArray, targetSize: Int): ByteArray {
        // Standard PNG ends with 12-byte IEND chunk: 00 00 00 00 'I' 'E' 'N' 'D' AE 42 60 82
        val iendSize = 12
        if (src.size < 24) return src
        val iendPos = src.size - iendSize
        if (src[iendPos + 4] != 'I'.code.toByte() || src[iendPos + 5] != 'E'.code.toByte() ||
            src[iendPos + 6] != 'N'.code.toByte() || src[iendPos + 7] != 'D'.code.toByte()
        ) {
            return src
        }
        val overhead = 12 // 4 len + 4 type + 4 crc
        val keyword = "Comment\u0000".toByteArray(Charsets.US_ASCII)
        val needed = targetSize - src.size
        val spaceCount = needed - overhead - keyword.size
        if (spaceCount < 1) return src

        val dataLen = keyword.size + spaceCount
        val typeBytes = "tEXt".toByteArray(Charsets.US_ASCII)
        val crc = CRC32().apply {
            update(typeBytes)
            update(keyword)
            val chunk = ByteArray(minOf(spaceCount, 32768)) { 0x20 }
            var left = spaceCount
            while (left > 0) {
                val n = minOf(left, chunk.size)
                update(chunk, 0, n)
                left -= n
            }
        }
        val crcVal = crc.value.toInt()

        val out = ByteArrayOutputStream(targetSize)
        out.write(src, 0, iendPos)
        // Length (big-endian)
        out.write((dataLen ushr 24) and 0xFF)
        out.write((dataLen ushr 16) and 0xFF)
        out.write((dataLen ushr 8) and 0xFF)
        out.write(dataLen and 0xFF)
        // Type
        out.write(typeBytes)
        // Data (keyword + spaces)
        out.write(keyword)
        val chunk = ByteArray(minOf(spaceCount, 32768)) { 0x20 }
        var left = spaceCount
        while (left > 0) {
            val n = minOf(left, chunk.size)
            out.write(chunk, 0, n)
            left -= n
        }
        // CRC32 (big-endian)
        out.write((crcVal ushr 24) and 0xFF)
        out.write((crcVal ushr 16) and 0xFF)
        out.write((crcVal ushr 8) and 0xFF)
        out.write(crcVal and 0xFF)
        // IEND
        out.write(src, iendPos, iendSize)
        return out.toByteArray()
    }

    private fun padWebpWithJunkChunk(src: ByteArray, targetSize: Int): ByteArray {
        // Check RIFF....WEBP header
        if (src.size < 12 || src[0] != 'R'.code.toByte() || src[1] != 'I'.code.toByte() ||
            src[2] != 'F'.code.toByte() || src[3] != 'F'.code.toByte() ||
            src[8] != 'W'.code.toByte() || src[9] != 'E'.code.toByte() ||
            src[10] != 'B'.code.toByte() || src[11] != 'P'.code.toByte()
        ) {
            return src
        }
        val needed = targetSize - src.size
        val payloadLen = (needed - 8).let { if (it % 2 == 1) it - 1 else it }
        if (payloadLen < 2) return src

        val newTotal = src.size + 8 + payloadLen
        val out = ByteArray(newTotal)
        System.arraycopy(src, 0, out, 0, src.size)
        val riffSize = newTotal - 8
        out[4] = (riffSize and 0xFF).toByte()
        out[5] = ((riffSize ushr 8) and 0xFF).toByte()
        out[6] = ((riffSize ushr 16) and 0xFF).toByte()
        out[7] = ((riffSize ushr 24) and 0xFF).toByte()

        val pos = src.size
        out[pos] = 'J'.code.toByte()
        out[pos + 1] = 'U'.code.toByte()
        out[pos + 2] = 'N'.code.toByte()
        out[pos + 3] = 'K'.code.toByte()
        out[pos + 4] = (payloadLen and 0xFF).toByte()
        out[pos + 5] = ((payloadLen ushr 8) and 0xFF).toByte()
        out[pos + 6] = ((payloadLen ushr 16) and 0xFF).toByte()
        out[pos + 7] = ((payloadLen ushr 24) and 0xFF).toByte()
        return out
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
