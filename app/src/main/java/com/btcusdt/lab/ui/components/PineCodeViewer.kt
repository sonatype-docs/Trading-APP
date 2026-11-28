package com.btcusdt.lab.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.WrapText
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.model.PineAssetFile
import com.btcusdt.lab.ui.theme.LocalLabColors
import com.btcusdt.lab.ui.theme.MonoFont
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PineCodeViewer(
    files: List<PineAssetFile>,
    selectedFile: PineAssetFile?,
    code: String,
    onSelectFile: (PineAssetFile) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onExportPine: ((String, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val horizontalScroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    var showFilePickerSheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeMatchCursor by remember { mutableIntStateOf(0) }
    var wordWrap by remember { mutableStateOf(false) }
    var fontSizeSp by remember { mutableFloatStateOf(11.5f) }

    val lines = remember(code) {
        if (code.isEmpty()) emptyList() else code.lines()
    }

    val matchingLineIndices = remember(lines, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else lines.mapIndexedNotNull { idx, line ->
            if (line.contains(searchQuery, ignoreCase = true)) idx else null
        }
    }

    LaunchedEffect(searchQuery, selectedFile?.assetPath) {
        activeMatchCursor = 0
        if (matchingLineIndices.isNotEmpty()) {
            listState.animateScrollToItem(matchingLineIndices.first())
        }
    }

    val focusedLineIndex = matchingLineIndices.getOrNull(activeMatchCursor)

    val gutterDigits = remember(lines.size) {
        lines.size.coerceAtLeast(10).toString().length.coerceAtLeast(3)
    }
    val gutterWidth = (gutterDigits * 9 + 14).dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        // 1. Asset Selector Header & Quick File Chips
        Surface(color = lab.panelBg) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Active file selector card button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = lab.panelElevated,
                    border = BorderStroke(1.dp, lab.accentCyan.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = files.isNotEmpty()) { showFilePickerSheet = true }
                        .testTag("pine_asset_selector_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = lab.accentCyan.copy(alpha = 0.16f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = "Pine script file",
                                tint = lab.accentCyan,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedFile?.fileName ?: "Select a .pine strategy",
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = lab.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (selectedFile != null) {
                                    "${selectedFile.title} • ${selectedFile.lineCount} lines • ${formatBytes(selectedFile.byteSize)}"
                                } else {
                                    "${files.size} .pine files in assets/strategies"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = lab.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (selectedFile != null) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = lab.warningAmber.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = selectedFile.version,
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = lab.warningAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Choose .pine strategy file",
                            tint = lab.accentCyan
                        )
                    }
                }

                // Horizontal scrollable quick-switch file pills
                if (files.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(files, key = { it.assetPath }) { asset ->
                            val isSelected = asset.assetPath == selectedFile?.assetPath
                            SelectablePill(
                                label = asset.fileName.removeSuffix(".pine"),
                                selected = isSelected,
                                onClick = {
                                    onSelectFile(asset)
                                    scope.launch { listState.scrollToItem(0) }
                                },
                                tag = "pine_file_chip_${asset.fileName}"
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        // 2. Code Reader Toolbar (Search, Wrap, Font Size, Copy, Export)
        Surface(color = lab.panelElevated) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { showSearchBar = !showSearchBar },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pine_viewer_search_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search in Pine script",
                            tint = if (showSearchBar) lab.accentCyan else lab.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (wordWrap) lab.accentCyan.copy(alpha = 0.16f) else Color.Transparent,
                        border = BorderStroke(
                            1.dp,
                            if (wordWrap) lab.accentCyan.copy(alpha = 0.55f) else lab.subtleBorder
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { wordWrap = !wordWrap }
                            .testTag("pine_viewer_wrap_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.WrapText,
                                contentDescription = "Toggle word wrap",
                                tint = if (wordWrap) lab.accentCyan else lab.textSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (wordWrap) "Wrap" else "Scroll H",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (wordWrap) lab.accentCyan else lab.textSecondary
                            )
                        }
                    }

                    Spacer(Modifier.width(4.dp))

                    // Font size controls
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, lab.subtleBorder),
                        color = lab.panelBg
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "A-",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textSecondary,
                                modifier = Modifier
                                    .clickable { fontSizeSp = (fontSizeSp - 1f).coerceAtLeast(9.5f) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("pine_viewer_font_decrease")
                            )
                            Text(
                                text = "${fontSizeSp.toInt()}",
                                fontFamily = MonoFont,
                                fontSize = 10.5.sp,
                                color = lab.textMuted
                            )
                            Text(
                                text = "A+",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = lab.textSecondary,
                                modifier = Modifier
                                    .clickable { fontSizeSp = (fontSizeSp + 1f).coerceAtMost(16.5f) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                    .testTag("pine_viewer_font_increase")
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (code.isNotEmpty()) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("PineScript", code))
                                onCopyFeedback("Copied ${selectedFile?.fileName ?: "Pine script"} (${lines.size} lines)")
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pine_viewer_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy Pine source",
                            tint = lab.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (onExportPine != null && selectedFile != null) {
                        IconButton(
                            onClick = { onExportPine(selectedFile.fileName, code) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pine_viewer_export_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = "Export .pine file",
                                tint = lab.accentCyan,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        // Collapsible Search Bar
        AnimatedVisibility(visible = showSearchBar) {
            Surface(color = lab.panelBg) {
                Column {
                    HorizontalDivider(color = lab.subtleBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Find symbol, function, input…", fontSize = 12.sp) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFont),
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pine_viewer_search_input")
                        )
                        if (searchQuery.isNotBlank()) {
                            Text(
                                text = if (matchingLineIndices.isEmpty()) "0/0" else "${activeMatchCursor + 1}/${matchingLineIndices.size}",
                                fontFamily = MonoFont,
                                fontSize = 11.sp,
                                color = if (matchingLineIndices.isEmpty()) lab.bearish else lab.accentCyan
                            )
                            IconButton(
                                onClick = {
                                    if (matchingLineIndices.isNotEmpty()) {
                                        val prev = (activeMatchCursor - 1 + matchingLineIndices.size) % matchingLineIndices.size
                                        activeMatchCursor = prev
                                        scope.launch { listState.animateScrollToItem(matchingLineIndices[prev]) }
                                    }
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match", tint = lab.textPrimary)
                            }
                            IconButton(
                                onClick = {
                                    if (matchingLineIndices.isNotEmpty()) {
                                        val next = (activeMatchCursor + 1) % matchingLineIndices.size
                                        activeMatchCursor = next
                                        scope.launch { listState.animateScrollToItem(matchingLineIndices[next]) }
                                    }
                                },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match", tint = lab.textPrimary)
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        // 3. Syntax-Highlighted Code Canvas
        if (lines.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        tint = lab.textMuted,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "No .pine strategy files found in assets/strategies.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = lab.textSecondary
                    )
                }
            }
        } else {
            val lineHeightSp = (fontSizeSp * 1.45f).sp
            val codeContainerModifier = if (wordWrap) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxSize()
                    .horizontalScroll(horizontalScroll)
            }

            SelectionContainer(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(lab.chartBg)
                    .testTag("pine_code_viewer_list")
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = codeContainerModifier
                ) {
                    itemsIndexed(
                        items = lines,
                        key = { index, _ -> "${selectedFile?.assetPath ?: "code"}_$index" }
                    ) { index, rawLine ->
                        val isMatchLine = focusedLineIndex == index
                        val highlighted = remember(rawLine, lab.isDark, searchQuery, isMatchLine) {
                            PineSyntaxHighlighter.highlightLine(
                                line = rawLine,
                                lab = lab,
                                searchQuery = searchQuery,
                                isFocusedMatchLine = isMatchLine
                            )
                        }
                        val rowBg = when {
                            isMatchLine -> lab.accentCyan.copy(alpha = 0.14f)
                            index % 2 == 1 -> lab.panelBg.copy(alpha = 0.35f)
                            else -> Color.Transparent
                        }

                        val gutterBorderColor = lab.subtleBorder.copy(alpha = 0.6f)
                        Row(
                            modifier = Modifier
                                .then(if (wordWrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 680.dp))
                                .background(rowBg)
                                .drawBehind {
                                    val x = gutterWidth.toPx()
                                    drawLine(
                                        color = gutterBorderColor,
                                        start = Offset(x, 0f),
                                        end = Offset(x, size.height),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                                .padding(end = 16.dp, top = 1.dp, bottom = 1.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            // Line number gutter
                            Text(
                                text = (index + 1).toString(),
                                fontFamily = MonoFont,
                                fontSize = (fontSizeSp - 0.5f).sp,
                                lineHeight = lineHeightSp,
                                color = if (isMatchLine) lab.accentCyan else lab.textMuted,
                                textAlign = TextAlign.End,
                                modifier = Modifier
                                    .width(gutterWidth)
                                    .padding(horizontal = 8.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = highlighted,
                                fontFamily = MonoFont,
                                fontSize = fontSizeSp.sp,
                                lineHeight = lineHeightSp,
                                softWrap = wordWrap,
                                modifier = if (wordWrap) Modifier.weight(1f) else Modifier
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheet File Selector (Detailed Metadata for every .pine asset)
    if (showFilePickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilePickerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = lab.panelBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Strategy Scripts in Assets (${files.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = lab.textPrimary
                )
                Text(
                    text = "Select any bundled .pine strategy file to inspect its Pine Script source.",
                    style = MaterialTheme.typography.bodySmall,
                    color = lab.textSecondary
                )
                Spacer(Modifier.height(4.dp))
                files.forEach { asset ->
                    val selected = asset.assetPath == selectedFile?.assetPath
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) lab.accentCyan.copy(alpha = 0.14f) else lab.panelElevated,
                        border = BorderStroke(1.dp, if (selected) lab.accentCyan else lab.subtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectFile(asset)
                                showFilePickerSheet = false
                                scope.launch { listState.scrollToItem(0) }
                            }
                            .testTag("pine_sheet_item_${asset.fileName}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = asset.fileName,
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (selected) lab.accentCyan else lab.textPrimary
                                )
                                Text(
                                    text = "${asset.title} • ${asset.lineCount} lines • ${formatBytes(asset.byteSize)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = lab.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = lab.warningAmber.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = asset.version,
                                    fontFamily = MonoFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = lab.warningAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PineCodePreviewCardContent(
    code: String,
    maxLinesToShow: Int = 10,
    modifier: Modifier = Modifier
) {
    val lab = LocalLabColors.current
    val previewLines = remember(code, maxLinesToShow) {
        code.lines().take(maxLinesToShow)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(lab.chartBg)
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        previewLines.forEachIndexed { idx, rawLine ->
            val highlighted = remember(rawLine, lab.isDark) {
                PineSyntaxHighlighter.highlightLine(rawLine, lab)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 0.5.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "${idx + 1}",
                    fontFamily = MonoFont,
                    fontSize = 9.5.sp,
                    color = lab.textMuted,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .width(28.dp)
                        .padding(end = 8.dp)
                )
                Text(
                    text = highlighted,
                    fontFamily = MonoFont,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun formatBytes(bytes: Int): String {
    return if (bytes >= 1024) {
        String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    } else {
        "$bytes B"
    }
}
