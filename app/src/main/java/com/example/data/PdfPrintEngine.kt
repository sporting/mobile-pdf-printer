package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface UnlockAttemptResult {
    data class Success(
        val workingUnlockedFile: File,
        val pageCount: Int,
        val unlockStatus: UnlockStatus,
        val cacheKeyPrefix: String
    ) : UnlockAttemptResult

    data class PasswordRequired(val wrongPasswordAttempted: Boolean) : UnlockAttemptResult
    data class Failure(val reason: String) : UnlockAttemptResult
}

data class CopiedSourcePdf(
    val file: File,
    val displayName: String,
    val sizeBytes: Long
)

class PdfPrintEngine(private val context: Context) {

    private val renderMutex = Mutex()
    private val previewCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    init {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    private fun workCacheDir(): File =
        File(context.cacheDir, "unlocked_pdfs").apply { if (!exists()) mkdirs() }

    private fun exportedDir(): File =
        File(context.filesDir, "exported_pdfs").apply { if (!exists()) mkdirs() }

    suspend fun copySourceFromUri(uri: Uri): CopiedSourcePdf = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri)
        val target = File(workCacheDir(), "source_${System.currentTimeMillis()}.pdf")
        // Clean older temporary source/working files so sensitive files don't accumulate
        cleanupOldWorkingFiles()

        val inputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("無法存取選擇的檔案")
        inputStream.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
            }
        }
        CopiedSourcePdf(
            file = target,
            displayName = displayName,
            sizeBytes = target.length()
        )
    }

    suspend fun tryUnlockPdf(
        sourceFile: File,
        password: String?
    ): UnlockAttemptResult = withContext(Dispatchers.IO) {
        var pdDoc: PDDocument? = null
        try {
            pdDoc = if (password == null) {
                PDDocument.load(sourceFile)
            } else {
                PDDocument.load(sourceFile, password)
            }

            val wasEncrypted = pdDoc.isEncrypted
            val unlockStatus = when {
                password != null && wasEncrypted -> UnlockStatus.UNLOCKED_WITH_PASSWORD
                wasEncrypted -> UnlockStatus.RESTRICTIONS_REMOVED
                else -> UnlockStatus.ALREADY_OPEN
            }

            val pageCount = pdDoc.numberOfPages
            if (pageCount <= 0) {
                return@withContext UnlockAttemptResult.Failure("此 PDF 沒有任何頁面")
            }

            // Strip all encryption and owner permissions into a clean working PDF
            pdDoc.isAllSecurityToBeRemoved = true
            val workingFile = File(workCacheDir(), "working_${System.currentTimeMillis()}.pdf")
            pdDoc.save(workingFile)

            previewCache.evictAll()
            UnlockAttemptResult.Success(
                workingUnlockedFile = workingFile,
                pageCount = pageCount,
                unlockStatus = unlockStatus,
                cacheKeyPrefix = "${workingFile.name}_${workingFile.lastModified()}"
            )
        } catch (_: InvalidPasswordException) {
            UnlockAttemptResult.PasswordRequired(wrongPasswordAttempted = password != null)
        } catch (e: Exception) {
            val message = e.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "無法讀取此 PDF，請確認檔案格式正確"
            UnlockAttemptResult.Failure(message)
        } finally {
            try {
                pdDoc?.close()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun renderPageThumbnail(
        workingUnlockedFile: File,
        cacheKeyPrefix: String,
        pageIndex: Int,
        targetWidthPx: Int = 420
    ): Bitmap? = withContext(Dispatchers.IO) {
        val key = "${cacheKeyPrefix}_p${pageIndex}_w$targetWidthPx"
        previewCache.get(key)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        renderMutex.withLock {
            previewCache.get(key)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }

            if (!workingUnlockedFile.exists()) return@withLock null
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            var page: PdfRenderer.Page? = null
            try {
                pfd = ParcelFileDescriptor.open(workingUnlockedFile, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                if (pageIndex !in 0 until renderer.pageCount) return@withLock null
                page = renderer.openPage(pageIndex)

                val pageW = page.width.coerceAtLeast(1)
                val pageH = page.height.coerceAtLeast(1)
                val scale = targetWidthPx.toFloat() / pageW.toFloat()
                val bmpW = (pageW * scale).roundToInt().coerceIn(80, 1200)
                val bmpH = (pageH * scale).roundToInt().coerceIn(80, 1800)

                val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                previewCache.put(key, bitmap)
                bitmap
            } catch (_: Exception) {
                null
            } finally {
                try {
                    page?.close()
                } catch (_: Exception) {
                }
                try {
                    renderer?.close()
                } catch (_: Exception) {
                }
                try {
                    pfd?.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    suspend fun printToPasswordFreePdf(
        workingUnlockedFile: File,
        settings: PrintSettings,
        onProgress: (Float) -> Unit
    ): PrintedPdfResult = withContext(Dispatchers.IO) {
        val sortedSelected = settings.selectedPages.sorted()
        require(sortedSelected.isNotEmpty()) { "請至少選擇一頁" }

        val cleanDisplayName = ensurePdfExtension(settings.outputFileName)
        val uniqueDiskName = "${System.currentTimeMillis()}_${cleanDisplayName}"
        val outputFile = File(exportedDir(), uniqueDiskName)

        when (settings.printMode) {
            PrintMode.LOSSLESS -> {
                onProgress(0.2f)
                PDDocument.load(workingUnlockedFile).use { doc ->
                    val total = doc.numberOfPages
                    val keepSet = sortedSelected.toSet()
                    // Remove unselected pages in reverse order to preserve structure & fonts
                    for (idx in (total - 1) downTo 0) {
                        if (idx !in keepSet) {
                            doc.removePage(idx)
                        }
                    }
                    onProgress(0.6f)
                    if (settings.rotationDegrees != 0) {
                        for (i in 0 until doc.numberOfPages) {
                            val page = doc.getPage(i)
                            page.rotation = (page.rotation + settings.rotationDegrees) % 360
                        }
                    }
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(outputFile)
                }
                onProgress(1f)
            }

            PrintMode.RASTER_PRINT -> {
                renderRasterizedPdf(
                    workingUnlockedFile = workingUnlockedFile,
                    selectedPages = sortedSelected,
                    paperSize = settings.paperSize,
                    colorMode = settings.colorMode,
                    rotationDegrees = settings.rotationDegrees,
                    outputFile = outputFile,
                    onProgress = onProgress
                )
            }
        }

        PrintedPdfResult(
            outputFile = outputFile,
            displayFileName = cleanDisplayName,
            pageCount = sortedSelected.size,
            fileSizeBytes = outputFile.length(),
            printMode = settings.printMode
        )
    }

    private fun renderRasterizedPdf(
        workingUnlockedFile: File,
        selectedPages: List<Int>,
        paperSize: PaperSize,
        colorMode: ColorMode,
        rotationDegrees: Int,
        outputFile: File,
        onProgress: (Float) -> Unit
    ) {
        val pfd = ParcelFileDescriptor.open(workingUnlockedFile, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        val pdfDocument = PdfDocument()

        val grayscalePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            if (colorMode == ColorMode.GRAYSCALE) {
                val cm = ColorMatrix().apply { setSaturation(0f) }
                colorFilter = ColorMatrixColorFilter(cm)
            }
        }

        try {
            val totalSelected = selectedPages.size
            selectedPages.forEachIndexed { outIndex, sourcePageIdx ->
                if (sourcePageIdx !in 0 until renderer.pageCount) return@forEachIndexed
                val page = renderer.openPage(sourcePageIdx)
                try {
                    val srcW = page.width.coerceAtLeast(1)
                    val srcH = page.height.coerceAtLeast(1)

                    // Render crisp ~200 DPI bitmap clamped safely to prevent OOM
                    val dpiScale = 200f / 72f
                    val maxDim = 2200f
                    val clampFactor = min(1f, maxDim / maxOf(srcW * dpiScale, srcH * dpiScale))
                    val renderScale = dpiScale * clampFactor
                    val bmpW = (srcW * renderScale).roundToInt().coerceAtLeast(1)
                    val bmpH = (srcH * renderScale).roundToInt().coerceAtLeast(1)

                    val rawBitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                    rawBitmap.eraseColor(Color.WHITE)
                    page.render(rawBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                    val finalBitmap = if (rotationDegrees != 0) {
                        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                        Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true).also {
                            if (it !== rawBitmap) rawBitmap.recycle()
                        }
                    } else {
                        rawBitmap
                    }

                    val isQuarterTurn = rotationDegrees == 90 || rotationDegrees == 270
                    val rotatedSrcW = if (isQuarterTurn) srcH else srcW
                    val rotatedSrcH = if (isQuarterTurn) srcW else srcH

                    val (pageW, pageH) = when (paperSize) {
                        PaperSize.ORIGINAL -> rotatedSrcW to rotatedSrcH
                        PaperSize.A4, PaperSize.LETTER -> {
                            if (rotatedSrcW > rotatedSrcH) {
                                paperSize.heightPts to paperSize.widthPts
                            } else {
                                paperSize.widthPts to paperSize.heightPts
                            }
                        }
                    }

                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, outIndex + 1).create()
                    val outPage = pdfDocument.startPage(pageInfo)
                    val canvas: Canvas = outPage.canvas
                    canvas.drawColor(Color.WHITE)

                    val margin = if (paperSize == PaperSize.ORIGINAL) 0f else 18f
                    val availW = (pageW - margin * 2f).coerceAtLeast(1f)
                    val availH = (pageH - margin * 2f).coerceAtLeast(1f)
                    val fitScale = min(availW / finalBitmap.width, availH / finalBitmap.height)
                    val drawW = finalBitmap.width * fitScale
                    val drawH = finalBitmap.height * fitScale
                    val dx = (pageW - drawW) / 2f
                    val dy = (pageH - drawH) / 2f

                    val drawMatrix = Matrix().apply {
                        postScale(fitScale, fitScale)
                        postTranslate(dx, dy)
                    }
                    canvas.drawBitmap(finalBitmap, drawMatrix, grayscalePaint)
                    pdfDocument.finishPage(outPage)
                    finalBitmap.recycle()

                    onProgress((outIndex + 1).toFloat() / totalSelected.toFloat())
                } finally {
                    page.close()
                }
            }

            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
        } finally {
            pdfDocument.close()
            renderer.close()
            pfd.close()
        }
    }

    suspend fun saveToPublicDownloads(sourceFile: File, displayFileName: String): Uri? =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                return@withContext null
            }
            val safeName = ensurePdfExtension(displayFileName)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/PDF隨身印"
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("無法開啟下載資料夾輸出串流")

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        }

    suspend fun copyToUri(sourceFile: File, targetUri: Uri) = withContext(Dispatchers.IO) {
        val output = context.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("無法寫入目標位置")
        output.use { out ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(out)
            }
        }
    }

    fun cleanupOldWorkingFiles() {
        previewCache.evictAll()
        workCacheDir().listFiles()?.forEach { file ->
            try {
                file.delete()
            } catch (_: Exception) {
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                val queried = cursor.getString(nameIdx)
                if (!queried.isNullOrBlank()) return queried
            }
        }
        val lastSegment = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
        return if (!lastSegment.isNullOrBlank()) ensurePdfExtension(lastSegment) else "document.pdf"
    }
}
