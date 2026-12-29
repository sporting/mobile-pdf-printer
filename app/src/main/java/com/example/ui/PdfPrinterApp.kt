package com.example.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.PdfFilePrintDocumentAdapter
import com.example.data.PrinterStage
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PasswordUnlockView
import com.example.ui.screens.PrintResultScreen
import com.example.ui.screens.PrintStudioScreen
import com.example.ui.screens.PrinterHomeScreen
import java.io.File

@Composable
fun PdfPrinterApp(
    viewModel: PdfPrinterViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val historyItems by viewModel.historyItems.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadPdfFromUri(uri)
        }
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { targetUri ->
        if (targetUri != null) {
            viewModel.saveResultToCustomUri(targetUri)
        }
    }

    val launchPdfPicker = remember(openPdfLauncher) {
        { openPdfLauncher.launch(arrayOf("application/pdf")) }
    }

    val openPdfFile: (File) -> Unit = { file ->
        openPdfExternally(context, file) { errorMsg ->
            viewModel.showMessage(errorMsg)
        }
    }

    val sharePdfFile: (File, String) -> Unit = { file, title ->
        sharePdfExternally(context, file, title) { errorMsg ->
            viewModel.showMessage(errorMsg)
        }
    }

    val printPdfFile: (File, String, Int) -> Unit = { file, title, pageCount ->
        sendToAndroidPrintManager(context, file, title, pageCount) { errorMsg ->
            viewModel.showMessage(errorMsg)
        }
    }

    val showTopLevelNav = uiState.selectedTab == AppTab.HISTORY ||
        uiState.stage is PrinterStage.Idle

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail && showTopLevelNav) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        NavigationBarItem(
                            selected = uiState.selectedTab == AppTab.PRINTER,
                            onClick = { viewModel.selectTab(AppTab.PRINTER) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.selectedTab == AppTab.PRINTER) {
                                        Icons.Filled.Print
                                    } else {
                                        Icons.Outlined.Print
                                    },
                                    contentDescription = stringResource(R.string.tab_printer)
                                )
                            },
                            label = { Text(stringResource(R.string.tab_printer)) },
                            modifier = Modifier.testTag("nav_tab_printer")
                        )
                        NavigationBarItem(
                            selected = uiState.selectedTab == AppTab.HISTORY,
                            onClick = { viewModel.selectTab(AppTab.HISTORY) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.selectedTab == AppTab.HISTORY) {
                                        Icons.Filled.History
                                    } else {
                                        Icons.Outlined.History
                                    },
                                    contentDescription = stringResource(R.string.tab_history)
                                )
                            },
                            label = { Text(stringResource(R.string.tab_history)) },
                            modifier = Modifier.testTag("nav_tab_history")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && showTopLevelNav) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))
                        NavigationRailItem(
                            selected = uiState.selectedTab == AppTab.PRINTER,
                            onClick = { viewModel.selectTab(AppTab.PRINTER) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.selectedTab == AppTab.PRINTER) {
                                        Icons.Filled.Print
                                    } else {
                                        Icons.Outlined.Print
                                    },
                                    contentDescription = stringResource(R.string.tab_printer)
                                )
                            },
                            label = { Text(stringResource(R.string.tab_printer)) },
                            modifier = Modifier.testTag("rail_tab_printer")
                        )
                        NavigationRailItem(
                            selected = uiState.selectedTab == AppTab.HISTORY,
                            onClick = { viewModel.selectTab(AppTab.HISTORY) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.selectedTab == AppTab.HISTORY) {
                                        Icons.Filled.History
                                    } else {
                                        Icons.Outlined.History
                                    },
                                    contentDescription = stringResource(R.string.tab_history)
                                )
                            },
                            label = { Text(stringResource(R.string.tab_history)) },
                            modifier = Modifier.testTag("rail_tab_history")
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    ) {
                        when (uiState.selectedTab) {
                            AppTab.HISTORY -> {
                                HistoryScreen(
                                    items = historyItems,
                                    onPickPdfClick = launchPdfPicker,
                                    onOpenItem = { item -> openPdfFile(File(item.localFilePath)) },
                                    onShareItem = { item ->
                                        sharePdfFile(File(item.localFilePath), item.outputFileName)
                                    },
                                    onPrintItem = { item ->
                                        printPdfFile(
                                            File(item.localFilePath),
                                            item.outputFileName,
                                            item.pageCount
                                        )
                                    },
                                    onDeleteItem = viewModel::deleteHistoryItem,
                                    onClearAll = viewModel::clearHistory
                                )
                            }

                            AppTab.PRINTER -> {
                                AnimatedContent(
                                    targetState = uiState.stage,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    contentKey = { it::class },
                                    label = "printer_stage_transition"
                                ) { stage ->
                                    when (stage) {
                                        is PrinterStage.Idle -> {
                                            PrinterHomeScreen(
                                                recentCount = historyItems.size,
                                                onPickPdfClick = launchPdfPicker,
                                                onOpenHistoryClick = { viewModel.selectTab(AppTab.HISTORY) }
                                            )
                                        }

                                        is PrinterStage.Loading -> {
                                            LoadingStageView(message = stage.message)
                                        }

                                        is PrinterStage.PasswordPrompt -> {
                                            PasswordUnlockView(
                                                pending = stage.pending,
                                                onUnlockSubmit = viewModel::submitPassword,
                                                onCancel = viewModel::cancelPasswordPrompt
                                            )
                                        }

                                        is PrinterStage.Studio -> {
                                            PrintStudioScreen(
                                                document = stage.document,
                                                settings = stage.settings,
                                                isPrinting = stage.isPrinting,
                                                printProgress = stage.printProgress,
                                                renderThumbnail = viewModel::renderThumbnail,
                                                onTogglePage = viewModel::togglePage,
                                                onSelectAll = viewModel::selectAllPages,
                                                onSelectOdd = viewModel::selectOddPages,
                                                onSelectEven = viewModel::selectEvenPages,
                                                onClearSelection = viewModel::clearSelectedPages,
                                                onApplyPageRange = viewModel::applyPageRange,
                                                onOutputNameChange = viewModel::updateOutputFileName,
                                                onPrintModeChange = viewModel::updatePrintMode,
                                                onPaperSizeChange = viewModel::updatePaperSize,
                                                onColorModeChange = viewModel::updateColorMode,
                                                onRotatePages = viewModel::rotatePages,
                                                onChangeFileClick = launchPdfPicker,
                                                onExecutePrint = viewModel::executePrintToPdf,
                                                onBack = viewModel::resetToIdle
                                            )
                                        }

                                        is PrinterStage.Completed -> {
                                            PrintResultScreen(
                                                result = stage.result,
                                                canSaveDirectlyToDownloads = viewModel.canSaveDirectlyToDownloads(),
                                                renderThumbnail = viewModel::renderThumbnail,
                                                onSaveToDownloads = viewModel::saveResultToDownloads,
                                                onSaveAsCustom = {
                                                    createPdfLauncher.launch(stage.result.displayFileName)
                                                },
                                                onSharePdf = {
                                                    sharePdfFile(
                                                        stage.result.outputFile,
                                                        stage.result.displayFileName
                                                    )
                                                },
                                                onOpenPdf = {
                                                    openPdfFile(stage.result.outputFile)
                                                },
                                                onSystemPrint = {
                                                    printPdfFile(
                                                        stage.result.outputFile,
                                                        stage.result.displayFileName,
                                                        stage.result.pageCount
                                                    )
                                                },
                                                onBackToStudio = viewModel::returnToStudio,
                                                onPrintAnother = {
                                                    viewModel.resetToIdle()
                                                    launchPdfPicker()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingStageView(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(44.dp),
            strokeWidth = 3.5.dp,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

private fun openPdfExternally(
    context: Context,
    file: File,
    onError: (String) -> Unit
) {
    if (!file.exists()) {
        onError("找不到 PDF 檔案")
        return
    }
    try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onError(context.getString(R.string.error_no_pdf_viewer))
    } catch (e: Exception) {
        onError(e.localizedMessage ?: "無法開啟 PDF 檔案")
    }
}

private fun sharePdfExternally(
    context: Context,
    file: File,
    displayName: String,
    onError: (String) -> Unit
) {
    if (!file.exists()) {
        onError("找不到 PDF 檔案")
        return
    }
    try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, displayName)
            putExtra(Intent.EXTRA_TITLE, displayName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享無密碼 PDF")
        context.startActivity(chooser)
    } catch (e: Exception) {
        onError(e.localizedMessage ?: "無法分享 PDF 檔案")
    }
}

private fun sendToAndroidPrintManager(
    context: Context,
    file: File,
    displayName: String,
    pageCount: Int,
    onError: (String) -> Unit
) {
    if (!file.exists()) {
        onError("找不到 PDF 檔案")
        return
    }
    try {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null) {
            onError("此裝置不支援系統列印服務")
            return
        }
        val adapter = PdfFilePrintDocumentAdapter(
            pdfFile = file,
            documentName = displayName,
            pageCount = pageCount
        )
        printManager.print(displayName, adapter, PrintAttributes.Builder().build())
    } catch (e: Exception) {
        onError(e.localizedMessage ?: "無法啟動系統印表機")
    }
}
