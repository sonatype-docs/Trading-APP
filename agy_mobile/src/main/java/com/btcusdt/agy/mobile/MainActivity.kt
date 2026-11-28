package com.btcusdt.agy.mobile

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

private val BgDark = Color(0xFF0B0F17)
private val PanelDark = Color(0xFF111824)
private val CardDark = Color(0xFF161F2E)
private val BorderSubtle = Color(0xFF253247)
private val CyanAccent = Color(0xFF22D3EE)
private val GreenAccent = Color(0xFF10B981)
private val AmberAccent = Color(0xFFF59E0B)
private val RedAccent = Color(0xFFEF4444)
private val TextMain = Color(0xFFF1F5F9)
private val TextMuted = Color(0xFF94A3B8)

data class AttachmentInfo(
    val name: String,
    val mimeType: String,
    val sizeBytes: Int = 0
)

data class ChatMsg(
    val role: String,
    val text: String,
    val timeIst: String = "",
    val toolCalls: List<String> = emptyList(),
    val attachments: List<AttachmentInfo> = emptyList(),
    val model: String = ""
)

data class SessionSummary(
    val id: String,
    val title: String,
    val messageCount: Int
)

data class WorkspaceContextData(
    val files: List<String> = emptyList(),
    val slashCommands: List<SlashCommandItem> = DEFAULT_SLASH_COMMANDS
)

data class ServerStatus(
    val workspace: String = "",
    val hasApiKey: Boolean = false,
    val hasValidKeyFormat: Boolean = false,
    val apkReady: Boolean = false,
    val apkSizeMb: Double = 0.0,
    val apkUpdatedIst: String = "",
    val isBuilding: Boolean = false,
    val buildStatus: String = "IDLE",
    val buildLogTail: String = "",
    val activeTaskId: String? = null,
    val sessions: List<SessionSummary> = emptyList(),
    val models: List<ModelOption> = DEFAULT_MODELS,
    val slashCommands: List<SlashCommandItem> = DEFAULT_SLASH_COMMANDS
)

data class TaskPoll(
    val taskId: String,
    val status: String,
    val done: Boolean,
    val partialReply: String,
    val toolCalls: List<String>,
    val error: String?
)

object AgyRemoteClient {
    private const val DEFAULT_NTFY_TOPIC = "btclab-agy-c812e940"

    private suspend fun httpRequest(
        urlStr: String,
        token: String,
        method: String = "GET",
        jsonBody: JSONObject? = null,
        timeoutMs: Int = 15000
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("Accept", "application/json")
                if (token.isNotBlank()) setRequestProperty("auth-token", token.trim())
                if (jsonBody != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            try {
                if (jsonBody != null) {
                    conn.outputStream.bufferedWriter().use { it.write(jsonBody.toString()) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.readText().orEmpty()
                if (code !in 200..299) {
                    val msg = runCatching { JSONObject(text).optString("message").ifBlank { text } }.getOrDefault(text)
                    error("HTTP $code: $msg")
                }
                text
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun discoverTunnelUrl(topic: String = AgyPrefs.DEFAULT_NTFY_TOPIC): String? = withContext(Dispatchers.IO) {
        val clean = topic.trim().ifBlank { AgyPrefs.DEFAULT_NTFY_TOPIC }
        val res = httpRequest("https://ntfy.sh/$clean/json?poll=1&since=all", token = "")
        if (res.isFailure) return@withContext null
        var latest: String? = null
        res.getOrThrow().lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            TunnelNotifier.extractTunnelUrl(line)?.let { latest = it }
        }
        latest
    }

    suspend fun <T> withTunnelRecovery(
        currentUrl: String,
        ntfyTopic: String,
        onUrlRecovered: (String) -> Unit,
        block: suspend (String) -> Result<T>
    ): Result<T> {
        val cleanCur = currentUrl.trim().trimEnd('/')
        if (cleanCur.isNotBlank()) {
            val initial = block(cleanCur)
            if (initial.isSuccess) return initial
            val msg = initial.exceptionOrNull()?.message.orEmpty()
            if (msg.startsWith("HTTP 401")) return initial
            val fresh = discoverTunnelUrl(ntfyTopic)
            if (!fresh.isNullOrBlank() && fresh != cleanCur) {
                onUrlRecovered(fresh)
                return block(fresh)
            }
            return initial
        }
        val fresh = discoverTunnelUrl(ntfyTopic)
        if (!fresh.isNullOrBlank()) {
            onUrlRecovered(fresh)
            return block(fresh)
        }
        return Result.failure(IllegalStateException("Mac Tunnel URL unavailable; waiting for link"))
    }

    suspend fun login(baseUrl: String, token: String, apiKey: String): Result<JSONObject> {
        val url = baseUrl.trim().trimEnd('/')
        val body = JSONObject().apply {
            put("token", token.trim())
            if (apiKey.isNotBlank()) put("geminiApiKey", apiKey.trim())
        }
        return httpRequest("$url/auth/login", token, "POST", body).map { JSONObject(it) }
    }

    suspend fun saveApiKey(baseUrl: String, token: String, apiKey: String): Result<JSONObject> {
        val url = baseUrl.trim().trimEnd('/')
        val body = JSONObject().put("geminiApiKey", apiKey.trim())
        return httpRequest("$url/auth/settings", token, "POST", body).map { JSONObject(it) }
    }

    private fun parseSlashList(arr: JSONArray?): List<SlashCommandItem> {
        if (arr == null || arr.length() == 0) return DEFAULT_SLASH_COMMANDS
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            SlashCommandItem(
                command = o.optString("command", ""),
                title = o.optString("title", ""),
                description = o.optString("description", ""),
                kind = o.optString("kind", "builtin")
            )
        }.ifEmpty { DEFAULT_SLASH_COMMANDS }
    }

    suspend fun fetchStatus(baseUrl: String, token: String): Result<ServerStatus> {
        val url = baseUrl.trim().trimEnd('/')
        return httpRequest("$url/status", token).map { raw ->
            val o = JSONObject(raw)
            val b = o.optJSONObject("build") ?: JSONObject()
            val act = o.optJSONObject("activeTask")
            val sessArr = o.optJSONArray("sessions") ?: JSONArray()
            val sess = (0 until sessArr.length()).mapNotNull { i ->
                val s = sessArr.optJSONObject(i) ?: return@mapNotNull null
                SessionSummary(
                    id = s.optString("id", ""),
                    title = s.optString("title", ""),
                    messageCount = s.optInt("messageCount", 0)
                )
            }
            val modelsArr = o.optJSONArray("models")
            val models = if (modelsArr != null && modelsArr.length() > 0) {
                (0 until modelsArr.length()).mapNotNull { i ->
                    val m = modelsArr.optJSONObject(i) ?: return@mapNotNull null
                    ModelOption(
                        id = m.optString("id", ""),
                        name = m.optString("name", m.optString("id", "")),
                        tier = m.optString("tier", ""),
                        summary = m.optString("summary", ""),
                        supportsThinking = m.optBoolean("supportsThinking", true),
                        recommended = m.optBoolean("recommended", false),
                        inputLimit = m.optInt("inputLimit", 1048576)
                    )
                }.ifEmpty { DEFAULT_MODELS }
            } else DEFAULT_MODELS
            ServerStatus(
                workspace = o.optString("workspace", ""),
                hasApiKey = o.optBoolean("hasApiKey", false),
                hasValidKeyFormat = o.optBoolean("hasValidKeyFormat", o.optBoolean("hasApiKey", false)),
                apkReady = o.optBoolean("apkReady", false),
                apkSizeMb = o.optDouble("apkSizeMb", 0.0),
                apkUpdatedIst = o.optString("apkUpdatedIst", ""),
                isBuilding = b.optBoolean("isBuilding", false),
                buildStatus = b.optString("buildStatus", "IDLE"),
                buildLogTail = b.optString("buildLogTail", ""),
                activeTaskId = act?.takeIf { !it.optBoolean("done", true) }?.optString("taskId"),
                sessions = sess,
                models = models,
                slashCommands = parseSlashList(o.optJSONArray("slashCommands"))
            )
        }
    }

    suspend fun fetchWorkspaceContext(baseUrl: String, token: String): Result<WorkspaceContextData> {
        val url = baseUrl.trim().trimEnd('/')
        return httpRequest("$url/workspace/context", token).map { raw ->
            val o = JSONObject(raw)
            val filesArr = o.optJSONArray("files") ?: JSONArray()
            val files = (0 until filesArr.length()).map { filesArr.optString(it) }
            WorkspaceContextData(
                files = files,
                slashCommands = parseSlashList(o.optJSONArray("slashCommands"))
            )
        }
    }

    suspend fun fetchMessages(baseUrl: String, token: String, convId: String): Result<List<ChatMsg>> {
        val url = baseUrl.trim().trimEnd('/')
        return httpRequest("$url/chat/messages?conversationId=$convId", token).map { raw ->
            val arr = JSONObject(raw).optJSONArray("messages") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i ->
                val m = arr.optJSONObject(i) ?: return@mapNotNull null
                val tcArr = m.optJSONArray("toolCalls") ?: JSONArray()
                val tools = (0 until tcArr.length()).map { tcArr.optString(it) }
                val attArr = m.optJSONArray("attachments") ?: JSONArray()
                val atts = (0 until attArr.length()).mapNotNull { j ->
                    val a = attArr.optJSONObject(j) ?: return@mapNotNull null
                    AttachmentInfo(
                        name = a.optString("name", "file"),
                        mimeType = a.optString("mimeType", ""),
                        sizeBytes = a.optInt("sizeBytes", 0)
                    )
                }
                ChatMsg(
                    role = m.optString("role", "assistant"),
                    text = m.optString("text", ""),
                    timeIst = m.optString("timeIst", ""),
                    toolCalls = tools,
                    attachments = atts,
                    model = m.optString("model", "")
                )
            }
        }
    }

    suspend fun sendChat(
        baseUrl: String,
        token: String,
        convId: String,
        prompt: String,
        model: String,
        thinkingLevel: String,
        serviceTier: String,
        behavior: String,
        attachments: List<PendingAttachment>
    ): Result<String> {
        val url = baseUrl.trim().trimEnd('/')
        val attArr = JSONArray()
        attachments.forEach { att ->
            attArr.put(
                JSONObject().apply {
                    put("name", att.name)
                    put("mimeType", att.mimeType)
                    put("dataBase64", Base64.encodeToString(att.bytes, Base64.NO_WRAP))
                }
            )
        }
        val body = JSONObject().apply {
            put("conversationId", convId)
            put("prompt", prompt)
            put("model", model)
            put("thinkingLevel", thinkingLevel)
            put("serviceTier", serviceTier)
            put("behavior", behavior)
            if (attArr.length() > 0) put("attachments", attArr)
        }
        return httpRequest("$url/chat", token, "POST", body, timeoutMs = 30000).map { JSONObject(it).optString("taskId") }
    }

    suspend fun pollTask(baseUrl: String, token: String, taskId: String): Result<TaskPoll> {
        val url = baseUrl.trim().trimEnd('/')
        return httpRequest("$url/chat/poll?taskId=$taskId", token).map { raw ->
            val t = JSONObject(raw).getJSONObject("task")
            val tcArr = t.optJSONArray("toolCalls") ?: JSONArray()
            val tools = (0 until tcArr.length()).map { tcArr.optString(it) }
            TaskPoll(
                taskId = t.optString("taskId", taskId),
                status = t.optString("status", "RUNNING"),
                done = t.optBoolean("done", false),
                partialReply = t.optString("partialReply", ""),
                toolCalls = tools,
                error = if (t.has("error") && !t.isNull("error")) t.optString("error") else null
            )
        }
    }

    suspend fun triggerBuild(baseUrl: String, token: String): Result<String> {
        val url = baseUrl.trim().trimEnd('/')
        return httpRequest("$url/build", token, "POST", JSONObject())
    }

    suspend fun downloadApk(
        context: Context,
        baseUrl: String,
        token: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "${baseUrl.trim().trimEnd('/')}/apk/latest.apk"
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(dir, "btclab-update.apk")
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 60000
                setRequestProperty("auth-token", token.trim())
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("Download failed (HTTP $code)")
                val total = conn.contentLengthLong.coerceAtLeast(1L)
                var readTotal = 0L
                val buf = ByteArray(32768)
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            fos.write(buf, 0, n)
                            readTotal += n
                            onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                }
                outFile
            } finally {
                conn.disconnect()
            }
        }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = CyanAccent,
                    background = BgDark,
                    surface = PanelDark,
                    onBackground = TextMain,
                    onSurface = TextMain
                )
            ) {
                AntigravityMobileApp()
            }
        }
    }
}

@Composable
private fun AntigravityMobileApp() {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var serverUrl by remember { mutableStateOf(AgyPrefs.getServerUrl(ctx)) }
    var accessToken by remember { mutableStateOf(AgyPrefs.getAccessToken(ctx)) }
    var ntfyTopic by remember { mutableStateOf(AgyPrefs.getNtfyTopic(ctx)) }
    var apiKeyInput by remember { mutableStateOf("") }
    var loggedIn by remember { mutableStateOf(AgyPrefs.isLoggedIn(ctx)) }
    var liveSyncEnabled by remember { mutableStateOf(AgyPrefs.isLiveSyncEnabled(ctx)) }

    var authError by remember { mutableStateOf<String?>(null) }
    var isBusyAuth by remember { mutableStateOf(false) }

    var status by remember { mutableStateOf<ServerStatus?>(null) }
    var convId by remember { mutableStateOf(AgyPrefs.getConvId(ctx)) }
    var messages by remember { mutableStateOf<List<ChatMsg>>(emptyList()) }
    var activeTaskPoll by remember { mutableStateOf<TaskPoll?>(null) }
    var promptText by remember { mutableStateOf("") }
    var attachments by remember { mutableStateOf<List<PendingAttachment>>(emptyList()) }
    var selectedModel by remember { mutableStateOf(AgyPrefs.getSelectedModel(ctx)) }
    var thinkingLevel by remember { mutableStateOf(AgyPrefs.getThinkingLevel(ctx)) }
    var serviceTier by remember { mutableStateOf(AgyPrefs.getServiceTier(ctx)) }
    var behaviorMode by remember { mutableStateOf(AgyPrefs.getBehaviorMode(ctx)) }
    var workspaceFiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var bannerMsg by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableFloatStateOf(-1f) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Notification delivery proceeds when granted */ }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                val parsed = uris.mapNotNull { readAttachmentFromUri(ctx, it) }
                withContext(Dispatchers.Main) {
                    attachments = (attachments + parsed).take(8)
                }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                val parsed = uris.mapNotNull { readAttachmentFromUri(ctx, it) }
                withContext(Dispatchers.Main) {
                    attachments = (attachments + parsed).take(8)
                }
            }
        }
    }

    fun applyRecoveredUrl(newUrl: String) {
        val clean = newUrl.trim().trimEnd('/')
        if (clean.isBlank()) return
        val changed = AgyPrefs.saveServerUrl(ctx, clean)
        serverUrl = clean
        if (changed) {
            bannerMsg = "Mac link updated: $clean"
        }
    }

    suspend fun refreshAll(autoRecoverUrl: Boolean = true) {
        if (accessToken.isBlank()) return
        val res = if (autoRecoverUrl) {
            AgyRemoteClient.withTunnelRecovery(
                currentUrl = serverUrl,
                ntfyTopic = ntfyTopic,
                onUrlRecovered = { applyRecoveredUrl(it) }
            ) { url -> AgyRemoteClient.fetchStatus(url, accessToken) }
        } else {
            if (serverUrl.isBlank()) return
            AgyRemoteClient.fetchStatus(serverUrl, accessToken)
        }
        res.onSuccess { st ->
            status = st
            val msgsRes = AgyRemoteClient.fetchMessages(serverUrl, accessToken, convId)
            msgsRes.onSuccess { messages = it }
            AgyRemoteClient.fetchWorkspaceContext(serverUrl, accessToken).onSuccess { ctxData ->
                workspaceFiles = ctxData.files
            }
            if (st.activeTaskId != null && activeTaskPoll == null) {
                AgyRemoteClient.pollTask(serverUrl, accessToken, st.activeTaskId).onSuccess {
                    activeTaskPoll = it
                }
            }
        }.onFailure { err ->
            bannerMsg = err.message
        }
    }

    // Persistent login + initial discovery + background notification permission & sync startup
    LaunchedEffect(loggedIn, liveSyncEnabled) {
        if (loggedIn) {
            TunnelNotifier.ensureChannels(ctx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            TunnelScheduler.schedulePeriodicJob(ctx)
            if (liveSyncEnabled) {
                TunnelScheduler.startMonitorService(ctx)
            } else {
                TunnelScheduler.stopMonitorService(ctx)
            }
            refreshAll(true)
        } else if (serverUrl.isBlank() && ntfyTopic.isNotBlank()) {
            AgyRemoteClient.discoverTunnelUrl(ntfyTopic)?.let {
                serverUrl = it
                AgyPrefs.saveServerUrl(ctx, it)
            }
        }
    }

    // Receive instant link updates from TunnelMonitorService / JobService and refresh on resume
    DisposableEffect(loggedIn, lifecycleOwner) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val updated = intent?.getStringExtra(AgyPrefs.EXTRA_URL).orEmpty()
                if (updated.isNotBlank() && updated != serverUrl) {
                    applyRecoveredUrl(updated)
                    if (loggedIn) scope.launch { refreshAll(false) }
                }
            }
        }
        ContextCompat.registerReceiver(
            ctx,
            receiver,
            IntentFilter(AgyPrefs.ACTION_TUNNEL_URL_UPDATED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && loggedIn) {
                scope.launch {
                    val latest = AgyRemoteClient.discoverTunnelUrl(ntfyTopic)
                    if (!latest.isNullOrBlank() && latest != serverUrl) {
                        applyRecoveredUrl(latest)
                    }
                    refreshAll(true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            runCatching { ctx.unregisterReceiver(receiver) }
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Poll active task & build status (auto-recovers if tunnel rotated mid-task)
    LaunchedEffect(loggedIn, activeTaskPoll?.taskId, status?.isBuilding) {
        while (loggedIn && ((activeTaskPoll != null && activeTaskPoll?.done == false) || status?.isBuilding == true)) {
            delay(1500L)
            activeTaskPoll?.let { cur ->
                if (!cur.done) {
                    AgyRemoteClient.withTunnelRecovery(
                        currentUrl = serverUrl,
                        ntfyTopic = ntfyTopic,
                        onUrlRecovered = { applyRecoveredUrl(it) }
                    ) { url -> AgyRemoteClient.pollTask(url, accessToken, cur.taskId) }.onSuccess { polled ->
                        activeTaskPoll = polled
                        if (polled.done) {
                            activeTaskPoll = null
                            refreshAll(true)
                        }
                    }
                }
            }
            if (status?.isBuilding == true) {
                refreshAll(true)
            }
        }
    }

    if (!loggedIn) {
        LoginScreen(
            serverUrl = serverUrl,
            onServerUrlChange = { serverUrl = it },
            ntfyTopic = ntfyTopic,
            onNtfyTopicChange = { ntfyTopic = it },
            token = accessToken,
            onTokenChange = { accessToken = it },
            apiKey = apiKeyInput,
            onApiKeyChange = { apiKeyInput = it },
            isBusy = isBusyAuth,
            error = authError,
            onDiscover = {
                scope.launch {
                    isBusyAuth = true
                    authError = null
                    val discovered = AgyRemoteClient.discoverTunnelUrl(ntfyTopic)
                    if (!discovered.isNullOrBlank()) {
                        serverUrl = discovered
                        AgyPrefs.saveServerUrl(ctx, discovered)
                    } else {
                        authError = "No active tunnel found on ntfy topic yet"
                    }
                    isBusyAuth = false
                }
            },
            onSignIn = {
                scope.launch {
                    isBusyAuth = true
                    authError = null
                    var targetUrl = serverUrl.trim()
                    if (targetUrl.isBlank()) {
                        targetUrl = AgyRemoteClient.discoverTunnelUrl(ntfyTopic).orEmpty()
                        serverUrl = targetUrl
                    }
                    if (targetUrl.isBlank()) {
                        authError = "Enter Mac Tunnel URL or tap Auto-Discover"
                        isBusyAuth = false
                        return@launch
                    }
                    val res = AgyRemoteClient.login(targetUrl, accessToken, apiKeyInput)
                    res.onSuccess { obj ->
                        AgyPrefs.saveLogin(ctx, targetUrl, accessToken, ntfyTopic)
                        AgyPrefs.prefs(ctx).edit().putString("last_notified_url", targetUrl.trim().trimEnd('/')).commit()
                        apiKeyInput = ""
                        loggedIn = true
                        val hasKey = obj.optBoolean("hasApiKey", false)
                        bannerMsg = if (!hasKey) "Connected! Add Gemini API key to chat." else "Connected & signed in persistently"
                        refreshAll(true)
                    }.onFailure { err ->
                        authError = err.message ?: "Login failed"
                    }
                    isBusyAuth = false
                }
            }
        )
    } else {
        WorkspaceScreen(
            serverUrl = serverUrl,
            ntfyTopic = ntfyTopic,
            liveSyncEnabled = liveSyncEnabled,
            status = status,
            convId = convId,
            messages = messages,
            activeTask = activeTaskPoll,
            promptText = promptText,
            onPromptChange = { promptText = it },
            attachments = attachments,
            onPickImages = {
                imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onPickFiles = {
                filePickerLauncher.launch(arrayOf("*/*"))
            },
            onRemoveAttachment = { idx ->
                attachments = attachments.filterIndexed { i, _ -> i != idx }
            },
            selectedModel = selectedModel,
            onSelectModel = {
                selectedModel = it
                AgyPrefs.saveSelectedModel(ctx, it)
            },
            thinkingLevel = thinkingLevel,
            onSelectThinking = {
                thinkingLevel = it
                AgyPrefs.saveThinkingLevel(ctx, it)
            },
            serviceTier = serviceTier,
            onSelectTier = {
                serviceTier = it
                AgyPrefs.saveServiceTier(ctx, it)
            },
            behaviorMode = behaviorMode,
            onSelectBehavior = {
                behaviorMode = it
                AgyPrefs.saveBehaviorMode(ctx, it)
            },
            workspaceFiles = workspaceFiles,
            bannerMsg = bannerMsg,
            downloadProgress = downloadProgress,
            onOpenApiKeyDialog = { showApiKeyDialog = true },
            onSelectSession = { cid ->
                convId = cid
                AgyPrefs.saveConvId(ctx, cid)
                scope.launch { refreshAll(true) }
            },
            onNewSession = {
                val nid = "mobile_${System.currentTimeMillis()}"
                convId = nid
                AgyPrefs.saveConvId(ctx, nid)
                messages = emptyList()
            },
            onRefresh = {
                scope.launch {
                    val fresh = AgyRemoteClient.discoverTunnelUrl(ntfyTopic)
                    if (!fresh.isNullOrBlank() && fresh != serverUrl) {
                        applyRecoveredUrl(fresh)
                    }
                    refreshAll(true)
                }
            },
            onCopyLink = {
                val cm = ctx.getSystemService(ClipboardManager::class.java)
                cm?.setPrimaryClip(ClipData.newPlainText("Antigravity Link", serverUrl))
                bannerMsg = "Copied link: $serverUrl"
            },
            onToggleLiveSync = { enabled ->
                liveSyncEnabled = enabled
                AgyPrefs.setLiveSyncEnabled(ctx, enabled)
                if (enabled) TunnelScheduler.startMonitorService(ctx) else TunnelScheduler.stopMonitorService(ctx)
            },
            onOpenNtfyAlerts = {
                val ntfyUri = Uri.parse("ntfy://ntfy.sh/$ntfyTopic")
                val launched = runCatching {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, ntfyUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
                if (!launched) {
                    runCatching {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ntfy.sh/$ntfyTopic")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            },
            onSendPrompt = {
                val clean = promptText.trim()
                val sendAtts = attachments
                if (clean.isEmpty() && sendAtts.isEmpty()) return@WorkspaceScreen
                promptText = ""
                attachments = emptyList()
                bannerMsg = null
                messages = messages + ChatMsg(
                    role = "user",
                    text = clean.ifBlank { "(Attachment)" },
                    timeIst = "now",
                    attachments = sendAtts.map { AttachmentInfo(it.name, it.mimeType, it.bytes.size) },
                    model = selectedModel
                )
                scope.launch {
                    val res = AgyRemoteClient.withTunnelRecovery(
                        currentUrl = serverUrl,
                        ntfyTopic = ntfyTopic,
                        onUrlRecovered = { applyRecoveredUrl(it) }
                    ) { url ->
                        AgyRemoteClient.sendChat(
                            baseUrl = url,
                            token = accessToken,
                            convId = convId,
                            prompt = clean,
                            model = selectedModel,
                            thinkingLevel = thinkingLevel,
                            serviceTier = serviceTier,
                            behavior = behaviorMode,
                            attachments = sendAtts
                        )
                    }
                    res.onSuccess { tid ->
                        activeTaskPoll = TaskPoll(tid, "RUNNING", false, "", emptyList(), null)
                    }.onFailure { err ->
                        bannerMsg = err.message
                    }
                }
            },
            onTriggerBuild = {
                scope.launch {
                    bannerMsg = "Starting Gradle tests & APK build on Mac..."
                    AgyRemoteClient.withTunnelRecovery(
                        currentUrl = serverUrl,
                        ntfyTopic = ntfyTopic,
                        onUrlRecovered = { applyRecoveredUrl(it) }
                    ) { url -> AgyRemoteClient.triggerBuild(url, accessToken) }.onSuccess {
                        refreshAll(true)
                    }.onFailure { err ->
                        bannerMsg = err.message
                    }
                }
            },
            onInstallUpdate = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ctx.packageManager.canRequestPackageInstalls()) {
                    bannerMsg = "Allow 'Install unknown apps' for Antigravity Mobile, then tap Install Update again."
                    ctx.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${ctx.packageName}")
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    return@WorkspaceScreen
                }
                scope.launch {
                    downloadProgress = 0f
                    bannerMsg = "Downloading latest BTC Lab APK..."
                    val dl = AgyRemoteClient.withTunnelRecovery(
                        currentUrl = serverUrl,
                        ntfyTopic = ntfyTopic,
                        onUrlRecovered = { applyRecoveredUrl(it) }
                    ) { url ->
                        AgyRemoteClient.downloadApk(ctx, url, accessToken) { p -> downloadProgress = p }
                    }
                    downloadProgress = -1f
                    dl.onSuccess { file ->
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                        val installIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(installIntent)
                        bannerMsg = "Installer opened for btclab-update.apk"
                    }.onFailure { err ->
                        bannerMsg = err.message
                    }
                }
            },
            onLogout = {
                AgyPrefs.logout(ctx)
                TunnelScheduler.stopMonitorService(ctx)
                loggedIn = false
            }
        )

        if (showApiKeyDialog) {
            var newKey by remember { mutableStateOf("") }
            var keyErr by remember { mutableStateOf<String?>(null) }
            AlertDialog(
                onDismissRequest = { showApiKeyDialog = false },
                containerColor = CardDark,
                title = { Text("Update Gemini API Key", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Paste your Gemini API Key (starts with AIza...) from Google AI Studio. It is saved only on your Mac.",
                            fontSize = 12.sp,
                            color = TextMuted
                        )
                        OutlinedTextField(
                            value = newKey,
                            onValueChange = { newKey = it; keyErr = null },
                            label = { Text("Gemini API Key (AIza...)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        keyErr?.let { Text(it, fontSize = 11.sp, color = RedAccent, fontFamily = FontFamily.Monospace) }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            scope.launch {
                                AgyRemoteClient.withTunnelRecovery(serverUrl, ntfyTopic, ::applyRecoveredUrl) { url ->
                                    AgyRemoteClient.saveApiKey(url, accessToken, newKey)
                                }.onSuccess {
                                    showApiKeyDialog = false
                                    bannerMsg = "Gemini API Key saved on Mac"
                                    refreshAll(false)
                                }.onFailure { err ->
                                    keyErr = err.message
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black)
                    ) { Text("Save", fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(onClick = { showApiKeyDialog = false }) { Text("Cancel", color = TextMuted) }
                }
            )
        }
    }
}

@Composable
private fun LoginScreen(
    serverUrl: String,
    onServerUrlChange: (String) -> Unit,
    ntfyTopic: String,
    onNtfyTopicChange: (String) -> Unit,
    token: String,
    onTokenChange: (String) -> Unit,
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    isBusy: Boolean,
    error: String?,
    onDiscover: () -> Unit,
    onSignIn: () -> Unit
) {
    var showSecret by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(CyanAccent, CircleShape)
            )
            Text("ANTIGRAVITY MOBILE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TextMain)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Connect to your Mac workspace (BTCUSDT Backtest Lab), edit code, run builds, and push APK updates directly to your phone.",
            fontSize = 12.5.sp,
            color = TextMuted
        )
        Spacer(Modifier.height(18.dp))

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = onServerUrlChange,
                    label = { Text("Mac Tunnel URL") },
                    placeholder = { Text("https://...trycloudflare.com") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyanAccent, unfocusedBorderColor = BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ntfyTopic,
                    onValueChange = onNtfyTopicChange,
                    label = { Text("Auto-Discover ntfy Topic") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyanAccent, unfocusedBorderColor = BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = onTokenChange,
                    label = { Text("Access Token / PIN") },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyanAccent, unfocusedBorderColor = BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = onApiKeyChange,
                    label = { Text("Gemini API Key (saved on Mac once)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CyanAccent, unfocusedBorderColor = BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (showSecret) "Hide Token" else "Show Token",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = CyanAccent,
                    modifier = Modifier.clickable { showSecret = !showSecret }
                )

                if (isBusy) LinearProgressIndicator(color = CyanAccent, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = RedAccent) }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onDiscover,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f)
                    ) { Text("Auto-Discover", color = CyanAccent, fontSize = 12.sp) }
                    Button(
                        onClick = onSignIn,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = Color.Black),
                        modifier = Modifier.weight(1f)
                    ) { Text("Sign In", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceScreen(
    serverUrl: String,
    ntfyTopic: String,
    liveSyncEnabled: Boolean,
    status: ServerStatus?,
    convId: String,
    messages: List<ChatMsg>,
    activeTask: TaskPoll?,
    promptText: String,
    onPromptChange: (String) -> Unit,
    attachments: List<PendingAttachment>,
    onPickImages: () -> Unit,
    onPickFiles: () -> Unit,
    onRemoveAttachment: (Int) -> Unit,
    selectedModel: String,
    onSelectModel: (String) -> Unit,
    thinkingLevel: String,
    onSelectThinking: (String) -> Unit,
    serviceTier: String,
    onSelectTier: (String) -> Unit,
    behaviorMode: String,
    onSelectBehavior: (String) -> Unit,
    workspaceFiles: List<String>,
    bannerMsg: String?,
    downloadProgress: Float,
    onOpenApiKeyDialog: () -> Unit,
    onSelectSession: (String) -> Unit,
    onNewSession: () -> Unit,
    onRefresh: () -> Unit,
    onCopyLink: () -> Unit,
    onToggleLiveSync: (Boolean) -> Unit,
    onOpenNtfyAlerts: () -> Unit,
    onSendPrompt: () -> Unit,
    onTriggerBuild: () -> Unit,
    onInstallUpdate: () -> Unit,
    onLogout: () -> Unit
) {
    var showBuildCard by remember { mutableStateOf(false) }
    var showLinkCard by remember { mutableStateOf(false) }
    var showSessionsMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, activeTask?.partialReply?.length) {
        if (messages.isNotEmpty() || activeTask != null) {
            listState.animateScrollToItem((messages.size + if (activeTask != null) 1 else 0).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header
        Surface(color = PanelDark) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(if (status != null) GreenAccent else AmberAccent, CircleShape)
                        )
                        Text("Antigravity Mobile", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TextMain)
                    }
                    Text(
                        status?.workspace?.substringAfterLast("/") ?: "Connecting to Mac...",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = CyanAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box {
                    OutlinedButton(
                        onClick = { showSessionsMenu = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(convId.take(10), fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = TextMain)
                    }
                    DropdownMenu(expanded = showSessionsMenu, onDismissRequest = { showSessionsMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("+ New Conversation") },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                            onClick = { showSessionsMenu = false; onNewSession() }
                        )
                        status?.sessions?.forEach { s ->
                            DropdownMenuItem(
                                text = { Text("${s.title} (${s.messageCount})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                onClick = { showSessionsMenu = false; onSelectSession(s.id) }
                            )
                        }
                    }
                }

                IconButton(onClick = onOpenApiKeyDialog, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Key,
                        contentDescription = "Gemini API Key",
                        tint = if (status?.hasValidKeyFormat == false) AmberAccent else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = CyanAccent, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onLogout, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout", tint = TextMuted, modifier = Modifier.size(18.dp))
                }
            }
        }
        HorizontalDivider(color = BorderSubtle)

        // Collapsible Build & Update BTC Lab App Card (collapsed by default)
        Card(
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, if (status?.isBuilding == true) CyanAccent else BorderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showBuildCard = !showBuildCard },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Build & Self-Update BTC Lab APK", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextMain)
                        Text(
                            status?.let {
                                "${it.buildStatus} • APK ${it.apkSizeMb}MB (${it.apkUpdatedIst.ifBlank { "none" }})"
                            } ?: "Loading build status...",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = if (status?.isBuilding == true) CyanAccent else GreenAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(if (showBuildCard) "Hide ▲" else "Show ▼", fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = CyanAccent)
                }

                AnimatedVisibility(visible = showBuildCard) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (status?.isBuilding == true) {
                            LinearProgressIndicator(color = CyanAccent, modifier = Modifier.fillMaxWidth())
                        }
                        if (downloadProgress >= 0f) {
                            LinearProgressIndicator(progress = { downloadProgress }, color = GreenAccent, modifier = Modifier.fillMaxWidth())
                        }
                        if (!status?.buildLogTail.isNullOrBlank()) {
                            Surface(shape = RoundedCornerShape(6.dp), color = BgDark) {
                                Text(
                                    status?.buildLogTail.orEmpty(),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    color = TextMuted,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onTriggerBuild,
                                enabled = status?.isBuilding != true,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Build, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Build APK", fontSize = 11.sp, color = CyanAccent)
                            }
                            Button(
                                onClick = onInstallUpdate,
                                enabled = status?.apkReady == true && downloadProgress < 0f,
                                colors = ButtonDefaults.buttonColors(containerColor = GreenAccent, contentColor = Color.Black),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Install Update", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Mac Tunnel Link & Auto-Sync Card (collapsed by default)
        Card(
            shape = RoundedCornerShape(10.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, BorderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLinkCard = !showLinkCard },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mac Tunnel Link & Auto-Sync", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = TextMain)
                        val shortHost = serverUrl.removePrefix("https://").ifBlank { "Auto-discovering..." }
                        Text(
                            "${if (liveSyncEnabled) "SYNC ON" else "SYNC OFF"} • $shortHost",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.5.sp,
                            color = if (liveSyncEnabled) CyanAccent else TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(if (showLinkCard) "Hide ▲" else "Show ▼", fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, color = CyanAccent)
                }

                AnimatedVisibility(visible = showLinkCard) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(shape = RoundedCornerShape(6.dp), color = BgDark) {
                            Column(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    serverUrl.ifBlank { "Waiting for tunnel URL..." },
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.5.sp,
                                    color = GreenAccent
                                )
                                Text(
                                    "ntfy topic: $ntfyTopic",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    color = TextMuted
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Notify & auto-sync link changes", fontSize = 11.sp, color = TextMain)
                            Switch(
                                checked = liveSyncEnabled,
                                onCheckedChange = onToggleLiveSync,
                                colors = SwitchDefaults.colors(checkedThumbColor = BgDark, checkedTrackColor = CyanAccent)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(onClick = onCopyLink, enabled = serverUrl.isNotBlank(), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy Link", fontSize = 11.sp, color = CyanAccent)
                            }
                            OutlinedButton(onClick = onOpenNtfyAlerts, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = GreenAccent, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ntfy App", fontSize = 11.sp, color = GreenAccent)
                            }
                        }
                    }
                }
            }
        }

        if (status != null && !status.hasValidKeyFormat) {
            Surface(
                color = AmberAccent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, AmberAccent),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 2.dp)
                    .clickable { onOpenApiKeyDialog() }
            ) {
                Text(
                    "Gemini API Key missing/invalid (found non-AIza key). Tap here to save your AIza... key.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = AmberAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        bannerMsg?.let { msg ->
            Text(
                msg,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = AmberAccent,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
            )
        }

        // Chat Stream
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty() && activeTask == null) {
                item {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = CardDark),
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Ready on BTCUSDT Backtest Lab", fontWeight = FontWeight.Bold, color = CyanAccent, fontSize = 13.sp)
                            Text(
                                "Ask Antigravity to inspect files, edit the app/scripts, run Gradle tests, and build a new APK you can install directly onto your phone.",
                                fontSize = 12.sp,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
            items(messages) { m ->
                val isUser = m.role == "user"
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isUser) CyanAccent.copy(alpha = 0.16f) else CardDark,
                        border = BorderStroke(1.dp, if (isUser) CyanAccent.copy(alpha = 0.45f) else BorderSubtle)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (m.attachments.isNotEmpty()) {
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    m.attachments.forEach { att ->
                                        Surface(shape = RoundedCornerShape(4.dp), color = BgDark) {
                                            Row(modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.AttachFile, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(10.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text(att.name, fontFamily = FontFamily.Monospace, fontSize = 8.5.sp, color = CyanAccent, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                            if (m.toolCalls.isNotEmpty()) {
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    m.toolCalls.takeLast(4).forEach { tc ->
                                        Surface(shape = RoundedCornerShape(4.dp), color = BgDark) {
                                            Row(modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.Terminal, contentDescription = null, tint = GreenAccent, modifier = Modifier.size(10.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text(tc, fontFamily = FontFamily.Monospace, fontSize = 8.5.sp, color = GreenAccent, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                            Text(m.text, fontSize = 12.5.sp, color = TextMain)
                            if (m.timeIst.isNotBlank() || m.model.isNotBlank()) {
                                Text(
                                    listOfNotNull(m.timeIst.ifBlank { null }, m.model.ifBlank { null }).joinToString(" • "),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
            activeTask?.let { task ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CardDark,
                        border = BorderStroke(1.dp, CyanAccent)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(color = CyanAccent, modifier = Modifier.fillMaxWidth())
                            if (task.toolCalls.isNotEmpty()) {
                                Text(
                                    "Tools: ${task.toolCalls.takeLast(3).joinToString(" • ")}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.5.sp,
                                    color = GreenAccent
                                )
                            }
                            Text(
                                task.partialReply.ifBlank { "Antigravity is working on your Mac..." },
                                fontSize = 12.sp,
                                color = TextMain
                            )
                        }
                    }
                }
            }
        }

        // Exact Antigravity Input Composer Replica
        AntigravityInputComposer(
            promptText = promptText,
            onPromptChange = onPromptChange,
            attachments = attachments,
            onPickImages = onPickImages,
            onPickFiles = onPickFiles,
            onRemoveAttachment = onRemoveAttachment,
            models = status?.models ?: DEFAULT_MODELS,
            selectedModelId = selectedModel,
            onSelectModel = onSelectModel,
            thinkingLevel = thinkingLevel,
            onSelectThinking = onSelectThinking,
            serviceTier = serviceTier,
            onSelectTier = onSelectTier,
            behaviorMode = behaviorMode,
            onSelectBehavior = onSelectBehavior,
            slashCommands = status?.slashCommands ?: DEFAULT_SLASH_COMMANDS,
            workspaceFiles = workspaceFiles,
            canSend = activeTask == null && (promptText.isNotBlank() || attachments.isNotEmpty()),
            onSend = onSendPrompt
        )
    }
}
