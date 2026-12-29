package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.ColorMode
import com.example.data.LoadedPdfDocument
import com.example.data.PageRangeParser
import com.example.data.PaperSize
import com.example.data.PrintMode
import com.example.data.PrintSettings
import com.example.data.UnlockStatus
import com.example.data.formatFileSize
import java.io.File

@Composable
fun PrintStudioScreen(
    document: LoadedPdfDocument,
    settings: PrintSettings,
    isPrinting: Boolean,
    printProgress: Float,
    renderThumbnail: suspend (File, String, Int, Int) -> Bitmap?,
    onTogglePage: (Int) -> Unit,
    onSelectAll: () -> Unit,
    onSelectOdd: () -> Unit,
    onSelectEven: () -> Unit,
    onClearSelection: () -> Unit,
    onApplyPageRange: (String) -> Boolean,
    onOutputNameChange: (String) -> Unit,
    onPrintModeChange: (PrintMode) -> Unit,
    onPaperSizeChange: (PaperSize) -> Unit,
    onColorModeChange: (ColorMode) -> Unit,
    onRotatePages: () -> Unit,
    onChangeFileClick: () -> Unit,
    onExecutePrint: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = !isPrinting, onBack = onBack)

    var inspectedPageIndex by remember { mutableStateOf<Int?>(null) }
    var customRangeText by rememberSaveable(document.cacheKeyPrefix) { mutableStateOf("") }
    var rangeError by rememberSaveable(document.cacheKeyPrefix) { mutableStateOf(false) }

    val grayscaleFilter = remember(settings.printMode, settings.colorMode) {
        if (settings.printMode == PrintMode.RASTER_PRINT && settings.colorMode == ColorMode.GRAYSCALE) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        } else {
            null
        }
    }

    val selectedSummary = remember(settings.selectedPages, document.pageCount) {
        PageRangeParser.formatSelectionSummary(settings.selectedPages, document.pageCount)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Scrollable Studio Content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        enabled = !isPrinting,
                        modifier = Modifier.testTag("studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                    Text(
                        text = stringResource(R.string.studio_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                TextButton(
                    onClick = onChangeFileClick,
                    enabled = !isPrinting,
                    modifier = Modifier.testTag("change_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.studio_change_file))
                }
            }

            // Document Status Summary Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = CircleShape
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LockOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = when (document.unlockStatus) {
                                        UnlockStatus.UNLOCKED_WITH_PASSWORD -> stringResource(R.string.badge_unlocked)
                                        UnlockStatus.RESTRICTIONS_REMOVED -> stringResource(R.string.badge_restrictions_removed)
                                        UnlockStatus.ALREADY_OPEN -> stringResource(R.string.badge_already_open)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Text(
                            text = "${document.pageCount} 頁 · ${formatFileSize(document.originalSizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = document.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Page Preview Carousel Section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.section_pages),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "已選 ${settings.selectedPages.size} / ${document.pageCount} 頁（$selectedSummary）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("page_preview_carousel")
                ) {
                    items(count = document.pageCount, key = { it }) { pageIndex ->
                        PageThumbnailCard(
                            document = document,
                            pageIndex = pageIndex,
                            isSelected = pageIndex in settings.selectedPages,
                            rotationDegrees = settings.rotationDegrees,
                            colorFilter = grayscaleFilter,
                            renderThumbnail = renderThumbnail,
                            onToggle = { onTogglePage(pageIndex) },
                            onInspect = { inspectedPageIndex = pageIndex }
                        )
                    }
                }

                // Quick Select Chips Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = settings.selectedPages.size == document.pageCount,
                        onClick = onSelectAll,
                        label = { Text(stringResource(R.string.action_select_all)) },
                        modifier = Modifier.testTag("select_all_pages_chip")
                    )
                    if (document.pageCount > 1) {
                        val oddSet = (0 until document.pageCount step 2).toSet()
                        val evenSet = (1 until document.pageCount step 2).toSet()
                        FilterChip(
                            selected = settings.selectedPages == oddSet,
                            onClick = onSelectOdd,
                            label = { Text(stringResource(R.string.action_select_odd)) },
                            modifier = Modifier.testTag("select_odd_pages_chip")
                        )
                        FilterChip(
                            selected = settings.selectedPages == evenSet,
                            onClick = onSelectEven,
                            label = { Text(stringResource(R.string.action_select_even)) },
                            modifier = Modifier.testTag("select_even_pages_chip")
                        )
                    }
                    FilterChip(
                        selected = settings.selectedPages.isEmpty(),
                        onClick = onClearSelection,
                        label = { Text(stringResource(R.string.action_select_none)) },
                        modifier = Modifier.testTag("clear_pages_chip")
                    )
                }

                // Custom Page Range Input (shown cleanly for multi-page PDFs)
                if (document.pageCount > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customRangeText,
                            onValueChange = {
                                customRangeText = it
                                rangeError = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_page_range_input"),
                            label = { Text(stringResource(R.string.page_range_input_label)) },
                            singleLine = true,
                            isError = rangeError,
                            supportingText = if (rangeError) {
                                { Text(stringResource(R.string.page_range_invalid)) }
                            } else {
                                null
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    rangeError = !onApplyPageRange(customRangeText)
                                }
                            ),
                            shape = MaterialTheme.shapes.small
                        )
                        Button(
                            onClick = { rangeError = !onApplyPageRange(customRangeText) },
                            enabled = customRangeText.isNotBlank(),
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .height(50.dp)
                                .testTag("apply_page_range_button"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(stringResource(R.string.page_range_apply))
                        }
                    }
                }
            }

            // Print Settings Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.section_print_settings),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Output Filename
                    OutlinedTextField(
                        value = settings.outputFileName,
                        onValueChange = onOutputNameChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("output_filename_input"),
                        label = { Text(stringResource(R.string.output_filename_label)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.small
                    )

                    // Print Mode Selection
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.mode_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PrintModeOptionCard(
                                title = stringResource(R.string.mode_lossless),
                                description = stringResource(R.string.mode_lossless_desc),
                                selected = settings.printMode == PrintMode.LOSSLESS,
                                onClick = { onPrintModeChange(PrintMode.LOSSLESS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_lossless_card")
                            )
                            PrintModeOptionCard(
                                title = stringResource(R.string.mode_raster),
                                description = stringResource(R.string.mode_raster_desc),
                                selected = settings.printMode == PrintMode.RASTER_PRINT,
                                onClick = { onPrintModeChange(PrintMode.RASTER_PRINT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mode_raster_card")
                            )
                        }
                    }

                    // Raster-specific Paper Size & Color Mode Controls
                    AnimatedVisibility(visible = settings.printMode == PrintMode.RASTER_PRINT) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.paper_size_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PaperSize.entries.forEach { paper ->
                                        val labelRes = when (paper) {
                                            PaperSize.ORIGINAL -> R.string.paper_original
                                            PaperSize.A4 -> R.string.paper_a4
                                            PaperSize.LETTER -> R.string.paper_letter
                                        }
                                        FilterChip(
                                            selected = settings.paperSize == paper,
                                            onClick = { onPaperSizeChange(paper) },
                                            label = { Text(stringResource(labelRes)) },
                                            modifier = Modifier.testTag("paper_${paper.name.lowercase()}_chip")
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.color_mode_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = settings.colorMode == ColorMode.COLOR,
                                        onClick = { onColorModeChange(ColorMode.COLOR) },
                                        label = { Text(stringResource(R.string.color_full)) },
                                        modifier = Modifier.testTag("color_full_chip")
                                    )
                                    FilterChip(
                                        selected = settings.colorMode == ColorMode.GRAYSCALE,
                                        onClick = { onColorModeChange(ColorMode.GRAYSCALE) },
                                        label = { Text(stringResource(R.string.color_grayscale)) },
                                        modifier = Modifier.testTag("color_grayscale_chip")
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Page Rotation Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.rotation_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "目前角度：${settings.rotationDegrees}°",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            onClick = onRotatePages,
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.testTag("rotate_pages_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.RotateRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "順時針轉 90°",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sticky Bottom Print Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(visible = isPrinting) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.printing_in_progress),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${(printProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { printProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }
                }

                Button(
                    onClick = onExecutePrint,
                    enabled = !isPrinting && settings.selectedPages.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("print_to_pdf_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Print,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isPrinting) {
                            stringResource(R.string.printing_in_progress)
                        } else {
                            "${stringResource(R.string.action_print_to_pdf)}（${settings.selectedPages.size} 頁）"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }

    // Full-Page Inspection Dialog
    inspectedPageIndex?.let { pageIndex ->
        PageInspectDialog(
            document = document,
            pageIndex = pageIndex,
            rotationDegrees = settings.rotationDegrees,
            colorFilter = grayscaleFilter,
            renderThumbnail = renderThumbnail,
            onDismiss = { inspectedPageIndex = null }
        )
    }
}

@Composable
private fun PageThumbnailCard(
    document: LoadedPdfDocument,
    pageIndex: Int,
    isSelected: Boolean,
    rotationDegrees: Int,
    colorFilter: ColorFilter?,
    renderThumbnail: suspend (File, String, Int, Int) -> Bitmap?,
    onToggle: () -> Unit,
    onInspect: () -> Unit
) {
    var bitmap by remember(document.cacheKeyPrefix, pageIndex) { mutableStateOf<Bitmap?>(null) }
    val animatedRotation by animateFloatAsState(
        targetValue = rotationDegrees.toFloat(),
        label = "page_rotation"
    )

    LaunchedEffect(document.cacheKeyPrefix, pageIndex) {
        bitmap = renderThumbnail(document.workingUnlockedFile, document.cacheKeyPrefix, pageIndex, 360)
    }

    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = Modifier
            .width(146.dp)
            .testTag("page_card_$pageIndex"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        tonalElevation = if (isSelected) 2.dp else 0.dp
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.74f)
                    .background(Color.White)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                val bmp = bitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "${stringResource(R.string.cd_page_preview)} ${pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        colorFilter = colorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                            .graphicsLayer {
                                rotationZ = animatedRotation
                                alpha = if (isSelected) 1f else 0.38f
                            }
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                }

                // Selection Badge top-end
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f)
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Page Strip with Inspect Action (48dp touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format("P.%02d", pageIndex + 1),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                IconButton(
                    onClick = onInspect,
                    modifier = Modifier.testTag("inspect_page_$pageIndex")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ZoomIn,
                        contentDescription = "放大預覽第 ${pageIndex + 1} 頁",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PrintModeOptionCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PageInspectDialog(
    document: LoadedPdfDocument,
    pageIndex: Int,
    rotationDegrees: Int,
    colorFilter: ColorFilter?,
    renderThumbnail: suspend (File, String, Int, Int) -> Bitmap?,
    onDismiss: () -> Unit
) {
    var hiResBitmap by remember(document.cacheKeyPrefix, pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(document.cacheKeyPrefix, pageIndex) {
        hiResBitmap = renderThumbnail(document.workingUnlockedFile, document.cacheKeyPrefix, pageIndex, 1080)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLowest
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "第 ${pageIndex + 1} 頁 / 共 ${document.pageCount} 頁",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "關閉預覽"
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = hiResBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "${stringResource(R.string.cd_page_preview)} ${pageIndex + 1}",
                            contentScale = ContentScale.Fit,
                            colorFilter = colorFilter,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .graphicsLayer { rotationZ = rotationDegrees.toFloat() }
                        )
                    } else {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}
