package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ColorMode
import com.example.data.LoadedPdfDocument
import com.example.data.PageRangeParser
import com.example.data.PaperSize
import com.example.data.PdfPrintEngine
import com.example.data.PendingLockedPdf
import com.example.data.PrintHistoryItem
import com.example.data.PrintHistoryRepository
import com.example.data.PrintMode
import com.example.data.PrintSettings
import com.example.data.PrinterStage
import com.example.data.UnlockAttemptResult
import com.example.data.UnlockStatus
import com.example.data.suggestUnlockedFileName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class AppTab {
    PRINTER,
    HISTORY
}

data class PdfPrinterUiState(
    val selectedTab: AppTab = AppTab.PRINTER,
    val stage: PrinterStage = PrinterStage.Idle,
    val snackbarMessage: String? = null
)

class PdfPrinterViewModel(application: Application) : AndroidViewModel(application) {

    private val engine = PdfPrintEngine(application.applicationContext)
    private val historyRepository = PrintHistoryRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(PdfPrinterUiState())
    val uiState: StateFlow<PdfPrinterUiState> = _uiState.asStateFlow()

    val historyItems: StateFlow<List<PrintHistoryItem>> = historyRepository.historyItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun loadPdfFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedTab = AppTab.PRINTER,
                    stage = PrinterStage.Loading("正在讀取 PDF 檔案…")
                )
            }
            try {
                val copied = engine.copySourceFromUri(uri)
                when (val result = engine.tryUnlockPdf(copied.file, password = null)) {
                    is UnlockAttemptResult.PasswordRequired -> {
                        _uiState.update {
                            it.copy(
                                stage = PrinterStage.PasswordPrompt(
                                    PendingLockedPdf(
                                        sourceFile = copied.file,
                                        displayName = copied.displayName,
                                        fileSizeBytes = copied.sizeBytes,
                                        wrongPasswordAttempted = false
                                    )
                                )
                            )
                        }
                    }

                    is UnlockAttemptResult.Success -> {
                        val doc = LoadedPdfDocument(
                            sourceFile = copied.file,
                            workingUnlockedFile = result.workingUnlockedFile,
                            displayName = copied.displayName,
                            originalSizeBytes = copied.sizeBytes,
                            pageCount = result.pageCount,
                            unlockStatus = result.unlockStatus,
                            cacheKeyPrefix = result.cacheKeyPrefix
                        )
                        _uiState.update {
                            it.copy(
                                stage = PrinterStage.Studio(
                                    document = doc,
                                    settings = PrintSettings(
                                        outputFileName = suggestUnlockedFileName(doc.displayName),
                                        selectedPages = (0 until doc.pageCount).toSet()
                                    )
                                )
                            )
                        }
                    }

                    is UnlockAttemptResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                stage = PrinterStage.Idle,
                                snackbarMessage = result.reason
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        stage = PrinterStage.Idle,
                        snackbarMessage = e.localizedMessage ?: "無法讀取此 PDF，請確認檔案未損毀"
                    )
                }
            }
        }
    }

    fun submitPassword(password: String) {
        val current = _uiState.value.stage as? PrinterStage.PasswordPrompt ?: return
        val pending = current.pending
        viewModelScope.launch {
            _uiState.update {
                it.copy(stage = PrinterStage.Loading("正在解密並載入頁面…"))
            }
            when (val result = engine.tryUnlockPdf(pending.sourceFile, password = password)) {
                is UnlockAttemptResult.PasswordRequired -> {
                    _uiState.update {
                        it.copy(
                            stage = PrinterStage.PasswordPrompt(
                                pending.copy(wrongPasswordAttempted = true)
                            )
                        )
                    }
                }

                is UnlockAttemptResult.Success -> {
                    val doc = LoadedPdfDocument(
                        sourceFile = pending.sourceFile,
                        workingUnlockedFile = result.workingUnlockedFile,
                        displayName = pending.displayName,
                        originalSizeBytes = pending.fileSizeBytes,
                        pageCount = result.pageCount,
                        unlockStatus = result.unlockStatus,
                        cacheKeyPrefix = result.cacheKeyPrefix
                    )
                    _uiState.update {
                        it.copy(
                            stage = PrinterStage.Studio(
                                document = doc,
                                settings = PrintSettings(
                                    outputFileName = suggestUnlockedFileName(doc.displayName),
                                    selectedPages = (0 until doc.pageCount).toSet()
                                )
                            )
                        )
                    }
                }

                is UnlockAttemptResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            stage = PrinterStage.PasswordPrompt(pending),
                            snackbarMessage = result.reason
                        )
                    }
                }
            }
        }
    }

    fun cancelPasswordPrompt() {
        engine.cleanupOldWorkingFiles()
        _uiState.update { it.copy(stage = PrinterStage.Idle) }
    }

    fun togglePage(pageIndex: Int) {
        updateStudioSettings { settings, _ ->
            val next = if (pageIndex in settings.selectedPages) {
                settings.selectedPages - pageIndex
            } else {
                settings.selectedPages + pageIndex
            }
            settings.copy(selectedPages = next)
        }
    }

    fun selectAllPages() {
        updateStudioSettings { settings, doc ->
            settings.copy(selectedPages = (0 until doc.pageCount).toSet())
        }
    }

    fun selectOddPages() {
        updateStudioSettings { settings, doc ->
            settings.copy(selectedPages = (0 until doc.pageCount step 2).toSet())
        }
    }

    fun selectEvenPages() {
        updateStudioSettings { settings, doc ->
            settings.copy(selectedPages = (1 until doc.pageCount step 2).toSet())
        }
    }

    fun clearSelectedPages() {
        updateStudioSettings { settings, _ ->
            settings.copy(selectedPages = emptySet())
        }
    }

    fun applyPageRange(rangeText: String): Boolean {
        val studio = _uiState.value.stage as? PrinterStage.Studio ?: return false
        val parsed = PageRangeParser.parseToZeroBased(rangeText, studio.document.pageCount)
            ?: return false
        updateStudioSettings { settings, _ ->
            settings.copy(selectedPages = parsed)
        }
        return true
    }

    fun updateOutputFileName(name: String) {
        updateStudioSettings { settings, _ ->
            settings.copy(outputFileName = name)
        }
    }

    fun updatePrintMode(mode: PrintMode) {
        updateStudioSettings { settings, _ ->
            settings.copy(printMode = mode)
        }
    }

    fun updatePaperSize(size: PaperSize) {
        updateStudioSettings { settings, _ ->
            settings.copy(paperSize = size)
        }
    }

    fun updateColorMode(mode: ColorMode) {
        updateStudioSettings { settings, _ ->
            settings.copy(colorMode = mode)
        }
    }

    fun rotatePages() {
        updateStudioSettings { settings, _ ->
            settings.copy(rotationDegrees = (settings.rotationDegrees + 90) % 360)
        }
    }

    fun executePrintToPdf() {
        val studio = _uiState.value.stage as? PrinterStage.Studio ?: return
        if (studio.isPrinting) return
        if (studio.settings.selectedPages.isEmpty()) {
            showMessage("請至少選擇一頁再進行列印")
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(stage = studio.copy(isPrinting = true, printProgress = 0.08f))
            }
            try {
                val result = engine.printToPasswordFreePdf(
                    workingUnlockedFile = studio.document.workingUnlockedFile,
                    settings = studio.settings,
                    onProgress = { progress ->
                        _uiState.update { state ->
                            val currentStudio = state.stage as? PrinterStage.Studio
                            if (currentStudio != null) {
                                state.copy(stage = currentStudio.copy(printProgress = progress))
                            } else {
                                state
                            }
                        }
                    }
                )

                val historyItem = PrintHistoryItem(
                    id = UUID.randomUUID().toString(),
                    outputFileName = result.displayFileName,
                    localFilePath = result.outputFile.absolutePath,
                    pageCount = result.pageCount,
                    fileSizeBytes = result.fileSizeBytes,
                    createdAtMillis = System.currentTimeMillis(),
                    printMode = result.printMode,
                    wasPasswordProtected = studio.document.unlockStatus != UnlockStatus.ALREADY_OPEN
                )
                historyRepository.addItem(historyItem)

                _uiState.update {
                    it.copy(
                        stage = PrinterStage.Completed(
                            result = result,
                            sourceDocument = studio.document
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        stage = studio.copy(isPrinting = false, printProgress = 0f),
                        snackbarMessage = e.localizedMessage ?: "匯出失敗，請重試"
                    )
                }
            }
        }
    }

    fun canSaveDirectlyToDownloads(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun saveResultToDownloads() {
        val completed = _uiState.value.stage as? PrinterStage.Completed ?: return
        viewModelScope.launch {
            try {
                val uri = engine.saveToPublicDownloads(
                    sourceFile = completed.result.outputFile,
                    displayFileName = completed.result.displayFileName
                )
                if (uri != null) {
                    _uiState.update {
                        it.copy(
                            stage = completed.copy(
                                result = completed.result.copy(savedToDownloads = true)
                            ),
                            snackbarMessage = "已儲存至「下載 / PDF隨身印」"
                        )
                    }
                } else {
                    showMessage("請使用「另存新檔」選擇儲存位置")
                }
            } catch (e: Exception) {
                showMessage(e.localizedMessage ?: "儲存至下載資料夾失敗")
            }
        }
    }

    fun saveResultToCustomUri(targetUri: Uri) {
        val completed = _uiState.value.stage as? PrinterStage.Completed ?: return
        viewModelScope.launch {
            try {
                engine.copyToUri(completed.result.outputFile, targetUri)
                _uiState.update {
                    it.copy(
                        stage = completed.copy(
                            result = completed.result.copy(savedToCustomUri = true)
                        ),
                        snackbarMessage = "已儲存至指定位置"
                    )
                }
            } catch (e: Exception) {
                showMessage(e.localizedMessage ?: "另存新檔失敗")
            }
        }
    }

    fun returnToStudio() {
        val completed = _uiState.value.stage as? PrinterStage.Completed ?: return
        val doc = completed.sourceDocument
        _uiState.update {
            it.copy(
                stage = PrinterStage.Studio(
                    document = doc,
                    settings = PrintSettings(
                        outputFileName = completed.result.displayFileName,
                        selectedPages = (0 until doc.pageCount).toSet(),
                        printMode = completed.result.printMode
                    )
                )
            )
        }
    }

    fun resetToIdle() {
        engine.cleanupOldWorkingFiles()
        _uiState.update { it.copy(stage = PrinterStage.Idle) }
    }

    fun deleteHistoryItem(id: String) {
        viewModelScope.launch {
            historyRepository.removeItem(id)
            showMessage("已刪除列印紀錄")
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearAll()
            showMessage("已清除全部列印紀錄")
        }
    }

    suspend fun renderThumbnail(
        workingFile: File,
        cacheKeyPrefix: String,
        pageIndex: Int,
        targetWidthPx: Int = 420
    ): Bitmap? = engine.renderPageThumbnail(workingFile, cacheKeyPrefix, pageIndex, targetWidthPx)

    private fun updateStudioSettings(
        transform: (PrintSettings, LoadedPdfDocument) -> PrintSettings
    ) {
        _uiState.update { state ->
            val studio = state.stage as? PrinterStage.Studio ?: return@update state
            state.copy(stage = studio.copy(settings = transform(studio.settings, studio.document)))
        }
    }

    override fun onCleared() {
        super.onCleared()
        engine.cleanupOldWorkingFiles()
    }
}
