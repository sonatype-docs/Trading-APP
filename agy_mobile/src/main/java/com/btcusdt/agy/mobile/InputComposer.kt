package com.btcusdt.agy.mobile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import java.util.Locale

data class ModelOption(
    val id: String,
    val name: String,
    val tier: String,
    val summary: String,
    val supportsThinking: Boolean,
    val recommended: Boolean,
    val inputLimit: Int
)

data class SlashCommandItem(
    val command: String,
    val title: String,
    val description: String,
    val kind: String
)

data class PendingAttachment(
    val name: String,
    val mimeType: String,
    val bytes: ByteArray,
    val isImage: Boolean,
    val thumbnail: Bitmap?
)

val DEFAULT_MODELS = listOf(
    ModelOption(
        id = "gemini-4-hydrogen",
        name = "Gemini 4 Hydrogen",
        tier = "Default",
        summary = "Antigravity SDK default localharness text model for balanced coding & tool execution.",
        supportsThinking = true,
        recommended = true,
        inputLimit = 1048576
    ),
    ModelOption(
        id = "gemini-2.5-pro",
        name = "Gemini 2.5 Pro",
        tier = "Pro Reasoning",
        summary = "Deep multi-file reasoning, complex architecture, and root-cause debugging.",
        supportsThinking = true,
        recommended = true,
        inputLimit = 1048576
    ),
    ModelOption(
        id = "gemini-2.5-flash",
        name = "Gemini 2.5 Flash",
        tier = "Fast Balanced",
        summary = "Low-latency agentic coding, multimodal inspection, and rapid build iterations.",
        supportsThinking = true,
        recommended = true,
        inputLimit = 1048576
    ),
    ModelOption(
        id = "gemini-2.5-flash-lite",
        name = "Gemini 2.5 Flash-Lite",
        tier = "Ultra Fast",
        summary = "Lightweight, quickest responses for short questions and status queries.",
        supportsThinking = false,
        recommended = false,
        inputLimit = 1048576
    ),
    ModelOption(
        id = "gemini-3-flash-preview",
        name = "Gemini 3 Flash Preview",
        tier = "Next-Gen Flash",
        summary = "Preview fast multimodal agent model with configurable thinking levels.",
        supportsThinking = true,
        recommended = false,
        inputLimit = 1048576
    ),
    ModelOption(
        id = "gemini-3.1-pro-preview",
        name = "Gemini 3.1 Pro Preview",
        tier = "Frontier Preview",
        summary = "Highest-capability preview reasoning model for hard engineering tasks.",
        supportsThinking = true,
        recommended = false,
        inputLimit = 1048576
    )
)

val DEFAULT_SLASH_COMMANDS = listOf(
    SlashCommandItem("/plan", "Planning Mode", "Plan step-by-step before editing files (native /plan).", "builtin"),
    SlashCommandItem("/goal", "Autonomous Goal", "Extra-thorough execution until goal and tests pass.", "builtin"),
    SlashCommandItem("/boost", "Deep Thinking Boost", "Force HIGH thinking level and rigorous verification.", "builtin"),
    SlashCommandItem("/grill-me", "Interactive Interview", "Clarify design decisions with targeted questions first.", "builtin"),
    SlashCommandItem("/teamwork", "Multi-Agent Team", "Decompose work across parallel subagents cleanly.", "builtin"),
    SlashCommandItem("/compact", "Compact Context", "Summarize conversation state and next steps concisely.", "builtin"),
    SlashCommandItem("/schedule", "Schedule Automation", "Configure a recurring cron or delayed background task.", "builtin"),
    SlashCommandItem("/browser", "Web & UI Inspection", "Inspect live web pages or UI views and verify state.", "builtin"),
    SlashCommandItem("/learn", "Save Project Learning", "Persist corrections or setup workflows for future tasks.", "builtin")
)

fun readAttachmentFromUri(context: Context, uri: Uri): PendingAttachment? = runCatching {
    val cr = context.contentResolver
    var displayName = "attachment"
    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && !c.isNull(idx)) displayName = c.getString(idx)
        }
    }
    var mime = cr.getType(uri)?.lowercase(Locale.US) ?: guessMimeFromName(displayName)
    val rawBytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
    val isImg = mime.startsWith("image/")
    var sendBytes = rawBytes
    var thumb: Bitmap? = null
    if (isImg) {
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
        if (decoded != null) {
            thumb = Bitmap.createScaledBitmap(
                decoded,
                96.coerceAtMost(decoded.width).coerceAtLeast(1),
                ((96f / decoded.width.coerceAtLeast(1)) * decoded.height).toInt().coerceAtLeast(1),
                true
            )
            // Keep upload crisp & under reasonable mobile bandwidth (~2MB) if camera photo is huge
            if (rawBytes.size > 2_500_000) {
                val maxSide = 1600
                val scale = minOf(maxSide.toFloat() / decoded.width, maxSide.toFloat() / decoded.height, 1f)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
                } else decoded
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                sendBytes = baos.toByteArray()
                mime = "image/jpeg"
                if (scaled !== decoded) scaled.recycle()
            }
            decoded.recycle()
        }
    }
    PendingAttachment(
        name = displayName,
        mimeType = mime,
        bytes = sendBytes,
        isImage = isImg,
        thumbnail = thumb
    )
}.getOrNull()

private fun guessMimeFromName(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return when (ext) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        "pdf" -> "application/pdf"
        "json" -> "application/json"
        "csv" -> "text/csv"
        "xml" -> "text/xml"
        "html", "htm" -> "text/html"
        "js", "mjs" -> "text/javascript"
        "css" -> "text/css"
        else -> "text/plain"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AntigravityInputComposer(
    promptText: String,
    onPromptChange: (String) -> Unit,
    attachments: List<PendingAttachment>,
    onPickImages: () -> Unit,
    onPickFiles: () -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    models: List<ModelOption>,
    selectedModelId: String,
    onSelectModel: (String) -> Unit,
    thinkingLevel: String,
    onSelectThinking: (String) -> Unit,
    serviceTier: String,
    onSelectTier: (String) -> Unit,
    behaviorMode: String,
    onSelectBehavior: (String) -> Unit,
    slashCommands: List<SlashCommandItem>,
    workspaceFiles: List<String>,
    canSend: Boolean,
    onSend: () -> Unit
) {
    var forceSlashMenu by remember { mutableStateOf(false) }
    var forceMentionMenu by remember { mutableStateOf(false) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showModelSheet by remember { mutableStateOf(false) }

    val slashQuery = remember(promptText, forceSlashMenu) {
        val trimmed = promptText.trimStart()
        when {
            trimmed.startsWith("/") && !trimmed.contains(' ') && !trimmed.contains('\n') -> trimmed
            forceSlashMenu -> "/"
            else -> null
        }
    }

    val mentionToken = remember(promptText, forceMentionMenu) {
        val lastAt = promptText.lastIndexOf('@')
        val validTyping = lastAt >= 0 &&
            (lastAt == 0 || promptText[lastAt - 1].isWhitespace()) &&
            !promptText.substring(lastAt).contains(' ') &&
            !promptText.substring(lastAt).contains('\n')
        when {
            validTyping -> promptText.substring(lastAt)
            forceMentionMenu -> "@"
            else -> null
        }
    }

    val filteredSlash = remember(slashQuery, slashCommands) {
        val q = slashQuery?.lowercase(Locale.US) ?: return@remember emptyList()
        val list = slashCommands.ifEmpty { DEFAULT_SLASH_COMMANDS }
        if (q == "/") list else list.filter {
            it.command.lowercase(Locale.US).contains(q) || it.title.lowercase(Locale.US).contains(q.removePrefix("/"))
        }
    }

    val filteredFiles = remember(mentionToken, workspaceFiles) {
        val q = mentionToken?.removePrefix("@")?.lowercase(Locale.US) ?: return@remember emptyList()
        val base = if (q.isBlank()) workspaceFiles else workspaceFiles.filter { it.lowercase(Locale.US).contains(q) }
        base.take(35)
    }

    val activeModel = remember(models, selectedModelId) {
        (models.ifEmpty { DEFAULT_MODELS }).find { it.id == selectedModelId }
            ?: models.firstOrNull()
            ?: DEFAULT_MODELS.first()
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Slash Command Palette
        AnimatedVisibility(visible = slashQuery != null && filteredSlash.isNotEmpty()) {
            Surface(
                color = Color(0xFF161F2E),
                border = BorderStroke(1.dp, Color(0xFF253247)),
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("SLASH COMMANDS & SKILLS", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color(0xFF22D3EE), fontWeight = FontWeight.Bold)
                        Text("Close", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color(0xFF94A3B8), modifier = Modifier.clickable { forceSlashMenu = false })
                    }
                    HorizontalDivider(color = Color(0xFF253247))
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(filteredSlash) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        forceSlashMenu = false
                                        val rest = promptText.trimStart().let { t ->
                                            if (t.startsWith("/")) t.substringAfter(' ', "") else promptText
                                        }.trimStart()
                                        onPromptChange(if (rest.isNotBlank()) "${item.command} $rest" else "${item.command} ")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (item.kind == "builtin") Color(0xFF22D3EE).copy(alpha = 0.16f) else Color(0xFF10B981).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        item.command,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.kind == "builtin") Color(0xFF22D3EE) else Color(0xFF10B981),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF1F5F9))
                                    Text(item.description, fontSize = 10.sp, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // @ Context File Mention Palette
        AnimatedVisibility(visible = slashQuery == null && mentionToken != null && filteredFiles.isNotEmpty()) {
            Surface(
                color = Color(0xFF161F2E),
                border = BorderStroke(1.dp, Color(0xFF253247)),
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("@ CONTEXT FILES & FOLDERS", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                        Text("Close", fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Color(0xFF94A3B8), modifier = Modifier.clickable { forceMentionMenu = false })
                    }
                    HorizontalDivider(color = Color(0xFF253247))
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(filteredFiles) { path ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        forceMentionMenu = false
                                        val lastAt = promptText.lastIndexOf('@')
                                        val updated = if (lastAt >= 0 && !promptText.substring(lastAt).contains(' ')) {
                                            promptText.substring(0, lastAt) + "@$path "
                                        } else {
                                            val sep = if (promptText.isEmpty() || promptText.last().isWhitespace()) "" else " "
                                            "$promptText$sep@$path "
                                        }
                                        onPromptChange(updated)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                                Text(path, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color(0xFFF1F5F9), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // Main Composer Surface
        Surface(
            color = Color(0xFF111824),
            border = BorderStroke(1.dp, Color(0xFF253247)),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Attached Images / Documents Preview Row
                if (attachments.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        attachments.forEachIndexed { idx, att ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF161F2E),
                                border = BorderStroke(1.dp, Color(0xFF253247))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (att.thumbnail != null) {
                                        Image(
                                            bitmap = att.thumbnail.asImageBitmap(),
                                            contentDescription = att.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                    } else {
                                        Icon(Icons.Default.AttachFile, contentDescription = null, tint = Color(0xFF22D3EE), modifier = Modifier.size(16.dp))
                                    }
                                    Column {
                                        Text(
                                            att.name,
                                            fontSize = 10.5.sp,
                                            color = Color(0xFFF1F5F9),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.width(86.dp)
                                        )
                                        Text("${(att.bytes.size / 1024).coerceAtLeast(1)} KB", fontFamily = FontFamily.Monospace, fontSize = 8.5.sp, color = Color(0xFF94A3B8))
                                    }
                                    IconButton(onClick = { onRemoveAttachment(idx) }, modifier = Modifier.size(20.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Input Field
                OutlinedTextField(
                    value = promptText,
                    onValueChange = {
                        onPromptChange(it)
                        if (!it.trimStart().startsWith("/")) forceSlashMenu = false
                        if (!it.contains('@')) forceMentionMenu = false
                    },
                    placeholder = { Text("Ask anything, @ to mention, / for workflows", fontSize = 13.sp, color = Color(0xFF94A3B8)) },
                    maxLines = 5,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF22D3EE),
                        unfocusedBorderColor = Color(0xFF253247)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Exact Replica Input Toolbar: [+ Attach] [/] [@] [Detailed Model • Thinking • Mode ▼] [Send]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF161F2E),
                            border = BorderStroke(1.dp, Color(0xFF253247)),
                            modifier = Modifier
                                .size(34.dp)
                                .clickable { showAttachMenu = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Add, contentDescription = "Attach media or files", tint = Color(0xFFF1F5F9), modifier = Modifier.size(18.dp))
                            }
                        }
                        DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Images / Screenshots") },
                                leadingIcon = { Icon(Icons.Default.Image, contentDescription = null, tint = Color(0xFF22D3EE)) },
                                onClick = { showAttachMenu = false; onPickImages() }
                            )
                            DropdownMenuItem(
                                text = { Text("Documents / PDF / Code") },
                                leadingIcon = { Icon(Icons.Default.AttachFile, contentDescription = null, tint = Color(0xFF10B981)) },
                                onClick = { showAttachMenu = false; onPickFiles() }
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (slashQuery != null) Color(0xFF22D3EE).copy(alpha = 0.18f) else Color(0xFF161F2E),
                        border = BorderStroke(1.dp, Color(0xFF253247)),
                        modifier = Modifier
                            .size(34.dp)
                            .clickable {
                                forceMentionMenu = false
                                forceSlashMenu = !forceSlashMenu
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Code, contentDescription = "Slash commands", tint = Color(0xFF22D3EE), modifier = Modifier.size(16.dp))
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (mentionToken != null) Color(0xFF10B981).copy(alpha = 0.18f) else Color(0xFF161F2E),
                        border = BorderStroke(1.dp, Color(0xFF253247)),
                        modifier = Modifier
                            .size(34.dp)
                            .clickable {
                                forceSlashMenu = false
                                forceMentionMenu = !forceMentionMenu
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AlternateEmail, contentDescription = "Mention files", tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                        }
                    }

                    // Detailed Model + Thinking + Execution Mode Selector Pill
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF161F2E),
                        border = BorderStroke(1.dp, Color(0xFF253247)),
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clickable { showModelSheet = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF22D3EE), modifier = Modifier.size(13.dp))
                                Text(
                                    "${activeModel.name} • ${thinkingLevel.uppercase(Locale.US)} • ${behaviorMode.take(4).uppercase(Locale.US)}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = Color(0xFFF1F5F9),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (canSend) Color(0xFF22D3EE) else Color(0xFF161F2E),
                        modifier = Modifier
                            .size(36.dp)
                            .clickable(enabled = canSend) {
                                forceSlashMenu = false
                                forceMentionMenu = false
                                onSend()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = if (canSend) Color.Black else Color(0xFF94A3B8),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showModelSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var customModelInput by remember { mutableStateOf(selectedModelId) }
        ModalBottomSheet(
            onDismissRequest = { showModelSheet = false },
            sheetState = sheetState,
            containerColor = Color(0xFF111824),
            contentColor = Color(0xFFF1F5F9)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("MODEL, THINKING & AGENT MODE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF22D3EE))

                // Agent Execution Mode
                Text("Execution Mode", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF1F5F9))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "autonomous" to "Autonomous (Fast)",
                        "interactive" to "Interactive (Plan)",
                        "minimal" to "Minimal"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = behaviorMode == key,
                            onClick = { onSelectBehavior(key) },
                            label = { Text(label, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF22D3EE).copy(alpha = 0.22f))
                        )
                    }
                }

                // Thinking Level
                Text("Thinking Depth", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF1F5F9))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("minimal", "low", "medium", "high", "xhigh").forEach { lvl ->
                        FilterChip(
                            selected = thinkingLevel == lvl,
                            onClick = { onSelectThinking(lvl) },
                            label = { Text(lvl.uppercase(Locale.US), fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF22D3EE).copy(alpha = 0.22f))
                        )
                    }
                }

                // Service Tier
                Text("Service Tier", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF1F5F9))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("standard", "priority", "flex").forEach { tier ->
                        FilterChip(
                            selected = serviceTier == tier,
                            onClick = { onSelectTier(tier) },
                            label = { Text(tier.uppercase(Locale.US), fontFamily = FontFamily.Monospace, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF10B981).copy(alpha = 0.22f))
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFF253247))
                Text("Detailed Model Catalog", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFF1F5F9))

                (models.ifEmpty { DEFAULT_MODELS }).forEach { m ->
                    val selected = m.id == selectedModelId
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFF19273C) else Color(0xFF161F2E)),
                        border = BorderStroke(1.dp, if (selected) Color(0xFF22D3EE) else Color(0xFF253247)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectModel(m.id)
                                customModelInput = m.id
                            }
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(m.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFF1F5F9))
                                    Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF22D3EE).copy(alpha = 0.16f)) {
                                        Text(m.tier, fontFamily = FontFamily.Monospace, fontSize = 9.sp, color = Color(0xFF22D3EE), modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                                    }
                                    if (m.recommended) {
                                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF10B981).copy(alpha = 0.16f)) {
                                            Text("REC", fontFamily = FontFamily.Monospace, fontSize = 8.5.sp, color = Color(0xFF10B981), modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                                if (selected) Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color(0xFF22D3EE), modifier = Modifier.size(16.dp))
                            }
                            Text(
                                "${m.id} • ${(m.inputLimit / 1000)}k ctx • ${if (m.supportsThinking) "Thinking OK" else "Fast No-Think"}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.5.sp,
                                color = Color(0xFF94A3B8)
                            )
                            Text(m.summary, fontSize = 11.sp, color = Color(0xFFCBD5E1))
                        }
                    }
                }

                // Custom model override
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customModelInput,
                        onValueChange = { customModelInput = it },
                        label = { Text("Custom Model ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (customModelInput.isNotBlank()) onSelectModel(customModelInput.trim())
                            showModelSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22D3EE), contentColor = Color.Black)
                    ) {
                        Text("Apply", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
