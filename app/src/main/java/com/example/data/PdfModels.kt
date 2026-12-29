package com.example.data

import java.io.File

enum class PrintMode {
    LOSSLESS,
    RASTER_PRINT
}

enum class PaperSize(val widthPts: Int, val heightPts: Int) {
    ORIGINAL(0, 0),
    A4(595, 842),
    LETTER(612, 792)
}

enum class ColorMode {
    COLOR,
    GRAYSCALE
}

enum class UnlockStatus {
    UNLOCKED_WITH_PASSWORD,
    RESTRICTIONS_REMOVED,
    ALREADY_OPEN
}

data class PendingLockedPdf(
    val sourceFile: File,
    val displayName: String,
    val fileSizeBytes: Long,
    val wrongPasswordAttempted: Boolean = false
)

data class LoadedPdfDocument(
    val sourceFile: File,
    val workingUnlockedFile: File,
    val displayName: String,
    val originalSizeBytes: Long,
    val pageCount: Int,
    val unlockStatus: UnlockStatus,
    val cacheKeyPrefix: String
)

data class PrintSettings(
    val outputFileName: String = "",
    val selectedPages: Set<Int> = emptySet(),
    val printMode: PrintMode = PrintMode.LOSSLESS,
    val paperSize: PaperSize = PaperSize.ORIGINAL,
    val colorMode: ColorMode = ColorMode.COLOR,
    val rotationDegrees: Int = 0
)

data class PrintedPdfResult(
    val outputFile: File,
    val displayFileName: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val printMode: PrintMode,
    val savedToDownloads: Boolean = false,
    val savedToCustomUri: Boolean = false
)

data class PrintHistoryItem(
    val id: String,
    val outputFileName: String,
    val localFilePath: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val createdAtMillis: Long,
    val printMode: PrintMode,
    val wasPasswordProtected: Boolean
)

sealed interface PrinterStage {
    data object Idle : PrinterStage
    data class Loading(val message: String) : PrinterStage
    data class PasswordPrompt(val pending: PendingLockedPdf) : PrinterStage
    data class Studio(
        val document: LoadedPdfDocument,
        val settings: PrintSettings,
        val isPrinting: Boolean = false,
        val printProgress: Float = 0f
    ) : PrinterStage
    data class Completed(
        val result: PrintedPdfResult,
        val sourceDocument: LoadedPdfDocument
    ) : PrinterStage
}

object PageRangeParser {
    /**
     * Parses expressions such as "1-3, 5, 7-9" into 0-based page indices within [0, totalPages - 1].
     * Returns null if syntax is invalid or produces no valid pages.
     */
    fun parseToZeroBased(input: String, totalPages: Int): Set<Int>? {
        if (totalPages <= 0) return null
        val cleaned = input.trim()
        if (cleaned.isEmpty()) return null

        val result = linkedSetOf<Int>()
        val tokens = cleaned.split(",", "、", ";", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null

        for (token in tokens) {
            if (token.contains("-")) {
                val parts = token.split("-")
                if (parts.size != 2) return null
                val start = parts[0].trim().toIntOrNull() ?: return null
                val end = parts[1].trim().toIntOrNull() ?: return null
                if (start < 1 || end < 1 || start > end || end > totalPages) return null
                for (p in start..end) {
                    result.add(p - 1)
                }
            } else {
                val page = token.toIntOrNull() ?: return null
                if (page < 1 || page > totalPages) return null
                result.add(page - 1)
            }
        }
        return result.ifEmpty { null }
    }

    fun formatSelectionSummary(selectedZeroBased: Set<Int>, totalPages: Int): String {
        if (selectedZeroBased.isEmpty()) return "未選取"
        if (selectedZeroBased.size == totalPages) return "全部 $totalPages 頁"
        val sorted = selectedZeroBased.map { it + 1 }.sorted()
        val ranges = mutableListOf<String>()
        var start = sorted.first()
        var prev = start
        for (i in 1 until sorted.size) {
            val current = sorted[i]
            if (current == prev + 1) {
                prev = current
            } else {
                ranges.add(if (start == prev) "$start" else "$start-$prev")
                start = current
                prev = current
            }
        }
        ranges.add(if (start == prev) "$start" else "$start-$prev")
        return ranges.joinToString(", ")
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format("%.2f MB", mb)
}

fun suggestUnlockedFileName(originalName: String): String {
    val base = originalName
        .removeSuffix(".pdf")
        .removeSuffix(".PDF")
        .trim()
        .ifEmpty { "document" }
    val cleanedBase = base
        .removeSuffix("_無密碼")
        .removeSuffix("_unlocked")
    return "${cleanedBase}_無密碼.pdf"
}

fun ensurePdfExtension(name: String): String {
    val trimmed = name.trim()
        .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        .ifEmpty { "output_無密碼" }
    return if (trimmed.endsWith(".pdf", ignoreCase = true)) trimmed else "$trimmed.pdf"
}
