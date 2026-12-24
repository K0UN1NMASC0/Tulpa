package me.rerere.rikkahub.data.service

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.runtime.collectAsState
import me.rerere.ai.provider.ProviderSetting
import me.rerere.rikkahub.data.datastore.SettingsStore
import org.koin.compose.koinInject
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

// Tulpa pink theme colors
private val TulpaPink = Color(0xFFFCE5EB)
private val TulpaPinkDark = Color(0xFFA36779)
private val TulpaPinkAccent = Color(0xFFF1C5D4)
private val TulpaPinkButton = Color(0xFFE8879B)
private val TulpaWhite = Color(0xFFFFFFFF)

class ProactiveSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(
                    primary = TulpaPinkButton,
                    onPrimary = TulpaWhite,
                    surface = TulpaWhite,
                    surfaceVariant = TulpaPink,
                    outline = TulpaPinkAccent
                )
            ) {
                ProactiveSettingsScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProactiveSettingsScreen() {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("proactive_settings", Context.MODE_PRIVATE)
    val enabledPrefs = context.getSharedPreferences("proactive_prefs", Context.MODE_PRIVATE)

    var enabled by remember { mutableStateOf(enabledPrefs.getBoolean("enabled", false)) }
    var baseUrl by remember { mutableStateOf(prefs.getString("proactive_base_url", "") ?: "") }
    var apiKey by remember { mutableStateOf(prefs.getString("proactive_api_key", "") ?: "") }
    var modelId by remember { mutableStateOf(prefs.getString("proactive_model_id", "") ?: "") }
    var interval by remember { mutableStateOf(prefs.getInt("proactive_interval", 180).toString()) }
    var dailyLimit by remember { mutableStateOf(prefs.getInt("proactive_daily_limit", 6).toString()) }
    var maxTokens by remember { mutableStateOf(prefs.getInt("proactive_max_tokens", 800).toString()) }
    var customPrompt by remember { mutableStateOf(prefs.getString("proactive_custom_prompt", "") ?: "") }

    // ===== 模型：选一个运营商 + 该运营商下多个模型（按顺序依次尝试）=====
    val settingsStore: SettingsStore = koinInject()
    val appSettings by settingsStore.settingsFlow.collectAsState()
    var showManual by remember { mutableStateOf(false) }
    var showModelPicker by remember { mutableStateOf(false) }
    var pickedProviderId by remember {
        mutableStateOf(prefs.getString("proactive_provider_id", "") ?: "")
    }
    var pickedModels by remember {
        mutableStateOf(
            (prefs.getString("proactive_model_id", "") ?: "")
                .split(",", "，", ";", "；")
                .map { it.trim() }
                .filter { it.isNotBlank() }
        )
    }
    val allProviders = remember(appSettings) {
        appSettings.providers
            .filterIsInstance<ProviderSetting.OpenAI>()
            .filter { it.models.isNotEmpty() }
    }
    val pickedProvider = remember(allProviders, pickedProviderId) {
        allProviders.firstOrNull { it.id.toString() == pickedProviderId }
    }
    val pickedSummary = remember(pickedProvider, pickedModels) {
        when {
            pickedProvider == null && pickedModels.isEmpty() -> "还没选模型"
            else -> buildString {
                pickedProvider?.let { append(it.name).append("：") }
                if (pickedModels.isEmpty()) append("未选模型")
                else append(pickedModels.joinToString(" → "))
            }
        }
    }

    fun applyModelPick(provider: ProviderSetting?, models: List<String>) {
        pickedProviderId = provider?.id?.toString() ?: ""
        pickedModels = models
        modelId = models.joinToString(",")
        if (provider is ProviderSetting.OpenAI) {
            baseUrl = provider.baseUrl
            apiKey = provider.apiKey
        }
        prefs.edit()
            .putString("proactive_provider_id", pickedProviderId)
            .putString("proactive_model_id", modelId)
            .putString("proactive_base_url", baseUrl)
            .putString("proactive_api_key", apiKey)
            .apply()
    }

    // 连接测试结果（每行URL的通/不通状态）
    val scope = rememberCoroutineScope()
    var probeResult by remember { mutableStateOf("") }
    var probing by remember { mutableStateOf(false) }

    val stateStore = remember(context) { ProactiveStateStore(context) }
    val lastSentTime = remember {
        val ts = stateStore.load().lastContactAt.takeIf { it > 0L }
            ?: prefs.getLong("last_sent_time", 0L)
        if (ts > 0) SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(Date(ts))
        else "还没发过哦"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "主动消息",
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TulpaPink,
                    titleContentColor = TulpaPinkDark
                )
            )
        },
        containerColor = TulpaPink
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 16.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // 总开关卡片
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = TulpaWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "启用主动消息",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = TulpaPinkDark
                        )
                        Text(
                            if (enabled) "Koun会定时来找你说话 ♡" else "开启后Koun会主动给你发消息",
                            fontSize = 12.sp,
                            color = TulpaPinkDark.copy(alpha = 0.6f)
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { newVal ->
                            enabled = newVal
                            enabledPrefs.edit().putBoolean("enabled", newVal).apply()
                            if (newVal) {
                                val mins = interval.trim().toIntOrNull()?.coerceAtLeast(15) ?: 180
                                stateStore.markEnabled(System.currentTimeMillis())
                                ProactiveMessageReceiver.schedule(context, mins, mins)
                                Toast.makeText(context, "已启用", Toast.LENGTH_SHORT).show()
                            } else {
                                ProactiveMessageReceiver.cancel(context)
                                Toast.makeText(context, "已停用", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = TulpaWhite,
                            checkedTrackColor = TulpaPinkButton,
                            uncheckedThumbColor = TulpaPinkAccent,
                            uncheckedTrackColor = TulpaPink
                        )
                    )
                }
            }

            // 状态信息
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = TulpaWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "⏱",
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "上次发送",
                            fontSize = 14.sp,
                            color = TulpaPinkDark
                        )
                    }
                    Text(
                        lastSentTime,
                        fontSize = 14.sp,
                        color = TulpaPinkDark.copy(alpha = 0.7f)
                    )
                }
            }

            // API 配置卡片
            AnimatedVisibility(
                visible = enabled,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = TulpaWhite),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "API 配置",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TulpaPinkDark
                        )

                        // ===== 模型：选一个运营商 + 该运营商下的多个模型（依次尝试）=====
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = TulpaWhite),
                            border = BorderStroke(1.dp, TulpaPinkAccent)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "模型",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TulpaPinkDark
                                )
                                Text(
                                    pickedSummary,
                                    fontSize = 12.sp,
                                    color = Color(0xFF8C7A80),
                                    maxLines = 4
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { showModelPicker = true },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TulpaPinkButton)
                                    ) {
                                        Text("选择模型", fontSize = 13.sp)
                                    }
                                    if (pickedProvider != null || pickedModels.isNotEmpty()) {
                                        TextButton(
                                            onClick = {
                                                pickedProviderId = ""
                                                pickedModels = emptyList()
                                                prefs.edit()
                                                    .putString("proactive_provider_id", "")
                                                    .putString("proactive_model_id", "")
                                                    .apply()
                                            },
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text("清空", fontSize = 12.sp, color = TulpaPinkButton)
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = { showManual = !showManual },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text(
                                        if (showManual) "收起手动填写" else "手动填写 Base URL / Key / 模型",
                                        fontSize = 12.sp,
                                        color = TulpaPinkButton
                                    )
                                }
                                AnimatedVisibility(
                                    visible = showManual,
                                    enter = expandVertically(),
                                    exit = shrinkVertically()
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(
                                            value = baseUrl,
                                            onValueChange = { baseUrl = it },
                                            label = { Text("Base URL（可多行/逗号分隔，从上到下自动切换）") },
                                            placeholder = { Text("局域网: http://192.168.x.x:3000/v1\n公网: https://xxx.net/v1") },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = false,
                                            minLines = 2,
                                            maxLines = 4,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = TulpaPinkButton,
                                                unfocusedBorderColor = TulpaPinkAccent,
                                                cursorColor = TulpaPinkButton
                                            )
                                        )

                                        OutlinedTextField(
                                            value = apiKey,
                                            onValueChange = { apiKey = it },
                                            label = { Text("API Key") },
                                            placeholder = { Text("sk-...") },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = TulpaPinkButton,
                                                unfocusedBorderColor = TulpaPinkAccent,
                                                cursorColor = TulpaPinkButton
                                            )
                                        )

                                        OutlinedTextField(
                                            value = modelId,
                                            onValueChange = { modelId = it },
                                            label = { Text("Model（可逗号分隔多个，依次自动切换）") },
                                            placeholder = { Text("claude-sonnet-4-20250514, gpt-4o") },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = TulpaPinkButton,
                                                unfocusedBorderColor = TulpaPinkAccent,
                                                cursorColor = TulpaPinkButton
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = interval,
                            onValueChange = { interval = it },
                            label = { Text("基础间隔（分钟，最小 15）") },
                            placeholder = { Text("180") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TulpaPinkButton,
                                unfocusedBorderColor = TulpaPinkAccent,
                                cursorColor = TulpaPinkButton
                            )
                        )

                        OutlinedTextField(
                            value = dailyLimit,
                            onValueChange = { dailyLimit = it },
                            label = { Text("每日最多主动消息条数") },
                            placeholder = { Text("6") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TulpaPinkButton,
                                unfocusedBorderColor = TulpaPinkAccent,
                                cursorColor = TulpaPinkButton
                            )
                        )

                        OutlinedTextField(
                            value = maxTokens,
                            onValueChange = { maxTokens = it },
                            label = { Text("Max Tokens (主动消息最大长度)") },
                            placeholder = { Text("800") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TulpaPinkButton,
                                unfocusedBorderColor = TulpaPinkAccent,
                                cursorColor = TulpaPinkButton
                            )
                        )

                        Text(
                            "\uD83D\uDCA1 \u5EFA\u8BAE 600+\uFF0C\u592A\u5C0F\u4F1A\u622A\u65AD\u3002\u4E0D\u8BBE\u4E0A\u9650\uFF0C\u968F\u4F60\u586B\u3002",
                            fontSize = 11.sp,
                            color = TulpaPinkDark,
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            "主动消息提示词",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TulpaPinkDark
                        )

                        Text(
                            "可用变量: \${idleMinutes} 距上次聊天分钟数, \${unansweredProactiveCount} 已连发未回复条数。留空则使用默认提示词。",
                            fontSize = 11.sp,
                            color = TulpaPinkDark.copy(alpha = 0.6f),
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
                        )

                        OutlinedTextField(
                            value = customPrompt,
                            onValueChange = { customPrompt = it },
                            label = { Text("自定义提示词（可选）") },
                            placeholder = { Text("留空使用默认提示词") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = false,
                            minLines = 4,
                            maxLines = 10,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TulpaPinkButton,
                                unfocusedBorderColor = TulpaPinkAccent,
                                cursorColor = TulpaPinkButton
                            )
                        )

                        OutlinedButton(
                            onClick = { customPrompt = "" },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = TulpaPinkButton
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, TulpaPinkAccent)
                        ) {
                            Text("✂️", fontSize = 14.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("恢复默认提示词", fontWeight = FontWeight.Medium)
                        }

                        // 保存按钮
                        Button(
                            onClick = {
                                val url = baseUrl.trim()
                                val key = apiKey.trim()
                                val model = modelId.trim()
                                val mins = interval.trim().toIntOrNull()?.coerceAtLeast(15) ?: 180
                                val daily = dailyLimit.trim().toIntOrNull()?.coerceAtLeast(1) ?: 6

                                if (url.isBlank() || key.isBlank() || model.isBlank()) {
                                    Toast.makeText(context, "请填写完整哦", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }

                                val tokens = maxTokens.trim().toIntOrNull() ?: 800

                                prefs.edit()
                                    .putString("proactive_base_url", url)
                                    .putString("proactive_api_key", key)
                                    .putString("proactive_model_id", model)
                                    .putInt("proactive_interval", mins)
                                    .putInt("proactive_daily_limit", daily)
                                    .putInt("proactive_max_tokens", tokens)
                                    .putString("proactive_custom_prompt", customPrompt.trim())
                                    .apply()
                                enabled = true
                                enabledPrefs.edit().putBoolean("enabled", true).apply()
                                stateStore.markEnabled(System.currentTimeMillis())

                                ProactiveMessageReceiver.schedule(context, mins, mins)
                                Toast.makeText(context, "已保存！${mins}分钟后Koun会来找你 ♡", Toast.LENGTH_LONG).show()
                                (context as? ComponentActivity)?.finish()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TulpaPinkButton,
                                contentColor = TulpaWhite
                            )
                        ) {
                            Text("保存并启用", fontWeight = FontWeight.Medium)
                        }

                        // 测试按钮
                        OutlinedButton(
                            onClick = {
                                val url = baseUrl.trim()
                                val key = apiKey.trim()
                                val model = modelId.trim()

                                if (url.isBlank() || key.isBlank() || model.isBlank()) {
                                    Toast.makeText(context, "先填写API配置", Toast.LENGTH_SHORT).show()
                                    return@OutlinedButton
                                }

                                // 先保存
                                prefs.edit()
                                    .putString("proactive_base_url", url)
                                    .putString("proactive_api_key", key)
                                    .putString("proactive_model_id", model)
                                    .putInt("proactive_interval", interval.trim().toIntOrNull() ?: 180)
                                    .putInt("proactive_daily_limit", dailyLimit.trim().toIntOrNull()?.coerceAtLeast(1) ?: 6)
                                    .putInt("proactive_max_tokens", maxTokens.trim().toIntOrNull() ?: 800)
                                    .putString("proactive_custom_prompt", customPrompt.trim())
                                    .apply()

                                // 立刻触发一次（强制，不改变周期调度）
                                ProactiveMessageReceiver.enqueueNow(context, force = true)
                                Toast.makeText(context, "测试中…稍等片刻会收到通知", Toast.LENGTH_LONG).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = TulpaPinkButton
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, TulpaPinkAccent)
                        ) {
                            Text("💌", fontSize = 14.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("立即测试一次", fontWeight = FontWeight.Medium)
                        }

                        // 连接测试：逐个 ping Base URL，只看通不通，不调模型、不管发不发
                        OutlinedButton(
                            onClick = {
                                val urls = baseUrl.split('\n', ',', ';', '，', '；')
                                    .map { it.trim().trimEnd('/') }
                                    .filter { it.isNotBlank() }
                                    .distinct()
                                val key = apiKey.trim()
                                val model = modelId.trim()

                                if (urls.isEmpty() || key.isBlank() || model.isBlank()) {
                                    Toast.makeText(context, "先填写API配置", Toast.LENGTH_SHORT).show()
                                    return@OutlinedButton
                                }

                                probing = true
                                probeResult = "测试中…"
                                scope.launch {
                                    val sb = StringBuilder()
                                    val client = OkHttpClient.Builder()
                                        .connectTimeout(6, TimeUnit.SECONDS)
                                        .readTimeout(10, TimeUnit.SECONDS)
                                        .build()
                                    // 最小请求体：1 token，尽量省钱
                                    val firstModel = model
                                        .split(',', ';', '，', '；')
                                        .map { it.trim() }
                                        .filter { it.isNotBlank() }
                                        .firstOrNull() ?: model
                                    val bodyJson = JSONObject()
                                        .put("model", firstModel)
                                        .put(
                                            "messages",
                                            JSONArray().put(
                                                JSONObject().put("role", "user").put("content", "hi")
                                            )
                                        )
                                        .put("max_tokens", 1)
                                        .toString()
                                    val reqBody = bodyJson.toRequestBody("application/json".toMediaType())
                                    for ((i, base) in urls.withIndex()) {
                                        val line = withContext(Dispatchers.IO) {
                                            try {
                                                val req = Request.Builder()
                                                    .url("$base/chat/completions")
                                                    .addHeader("Authorization", "Bearer $key")
                                                    .addHeader("Content-Type", "application/json")
                                                    .post(reqBody)
                                                    .build()
                                                val start = System.currentTimeMillis()
                                                client.newCall(req).execute().use { resp ->
                                                    val ms = System.currentTimeMillis() - start
                                                    if (resp.isSuccessful) "✓ [${i + 1}] 通 (${resp.code}, ${ms}ms)\n$base"
                                                    else "✗ [${i + 1}] HTTP ${resp.code}\n$base"
                                                }
                                            } catch (e: Exception) {
                                                "✗ [${i + 1}] ${e.javaClass.simpleName}: ${e.message}\n$base"
                                            }
                                        }
                                        sb.append(line).append("\n\n")
                                        probeResult = sb.toString().trimEnd()
                                    }
                                    probing = false
                                }
                            },
                            enabled = !probing,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = TulpaPinkButton
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, TulpaPinkAccent)
                        ) {
                            Text("🔌", fontSize = 14.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (probing) "测试中…" else "连接测试（逐个URL）", fontWeight = FontWeight.Medium)
                        }

                        // 连接测试结果显示
                        if (probeResult.isNotBlank()) {
                            Text(
                                probeResult,
                                fontSize = 12.sp,
                                color = TulpaPinkDark,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(TulpaPink, RoundedCornerShape(10.dp))
                                    .padding(12.dp)
                            )
                        }
                    }
                }
            }

            ProactiveDebugCard(context)

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showModelPicker) {
        ProactiveModelPickDialog(
            providers = allProviders,
            initialProviderId = pickedProviderId,
            initialModels = pickedModels,
            onDismiss = { showModelPicker = false },
            onPick = { provider, models ->
                applyModelPick(provider, models)
                showModelPicker = false
            }
        )
    }

}

@Composable
private fun ProactiveModelPickDialog(
    providers: List<ProviderSetting>,
    initialProviderId: String,
    initialModels: List<String>,
    onDismiss: () -> Unit,
    onPick: (ProviderSetting?, List<String>) -> Unit,
) {
    var providerId by remember { mutableStateOf(initialProviderId) }
    var picked by remember { mutableStateOf(initialModels) }
    var expanded by remember { mutableStateOf(false) }

    val current = providers.firstOrNull { it.id.toString() == providerId } ?: providers.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择模型") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    OutlinedButton(
                        onClick = { expanded = true },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TulpaPinkButton)
                    ) {
                        Text(current?.name ?: "选一个运营商", fontSize = 13.sp)
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        providers.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.name}（${p.models.size} 个模型）") },
                                onClick = {
                                    providerId = p.id.toString()
                                    picked = emptyList()
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                Text(
                    "按勾选顺序依次尝试：第一个没发出来就用第二个",
                    fontSize = 11.sp,
                    color = Color(0xFF8C7A80)
                )
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(current?.models.orEmpty(), key = { it.id.toString() }) { model ->
                        val order = picked.indexOf(model.modelId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    picked = if (order >= 0) {
                                        picked.filterNot { it == model.modelId }
                                    } else {
                                        picked + model.modelId
                                    }
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = order >= 0, onCheckedChange = null)
                            Text(
                                text = if (order >= 0) "${order + 1}. ${model.displayName.ifBlank { model.modelId }}"
                                else model.displayName.ifBlank { model.modelId },
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (picked.isNotEmpty()) {
                    Text(
                        "顺序：" + picked.joinToString(" → "),
                        fontSize = 11.sp,
                        color = TulpaPinkDark
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(current, picked) }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

private fun debugReasonText(reason: String): String = when (reason) {
    "idle_due" -> "接续话题，该发了"
    "free_due" -> "自由话题，该发了"
    "idle_recent" -> "接续话题，时间未到"
    "free_recent" -> "自由话题，时间未到"
    "backoff" -> "退避中（已连发未回复）"
    "cooldown" -> "冷却中（距上次太近）"
    "lease_active" -> "租约中（有任务在跑）"
    "daily_budget" -> "已达今日上限"
    "wait_for_reply" -> "等用户回复（连发已到上限）"
    "waiting_assistant" -> "等助手回复（最后是用户消息）"
    "slot_consumed" -> "槽位已消费"
    "force" -> "手动触发"
    else -> reason
}

@Composable
private fun ProactiveDebugCard(context: Context) {
    val debugStore = remember { ProactiveDebugStore(context) }
    var entries by remember { mutableStateOf(debugStore.load()) }
    val timeFmt = remember { SimpleDateFormat("MM/dd HH:mm:ss", Locale.getDefault()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = TulpaWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "调试记录",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TulpaPinkDark
                )
                Row {
                    TextButton(onClick = { entries = debugStore.load() }) {
                        Text("刷新", fontSize = 12.sp, color = TulpaPinkButton)
                    }
                    TextButton(onClick = { debugStore.clear(); entries = emptyList() }) {
                        Text("清除", fontSize = 12.sp, color = TulpaPinkButton)
                    }
                }
            }
            Text(
                "显示触发来源、消息角色、最后用户消息是否已回复、最终发送/跳过原因。不含聊天正文。",
                fontSize = 11.sp,
                color = TulpaPinkDark.copy(alpha = 0.6f)
            )
            if (entries.isEmpty()) {
                Text(
                    "还没有记录。点「立即测试一次」或等定时巡检后就会出现。",
                    fontSize = 12.sp,
                    color = TulpaPinkDark.copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                entries.take(30).forEach { entry ->
                    ProactiveDebugEntryRow(entry, timeFmt)
                }
            }
        }
    }
}

@Composable
private fun ProactiveDebugEntryRow(entry: ProactiveDebugEntry, timeFmt: SimpleDateFormat) {
    val timeStr = try {
        timeFmt.format(Date(entry.timestamp))
    } catch (_: Exception) {
        ""
    }
    val triggerLabel = when (entry.trigger) {
        "manual_test" -> "手动测试"
        "legacy_service" -> "旧服务"
        else -> "定时巡检"
    }
    val modeLabel = when (entry.mode) {
        "IDLE" -> "接续话题"
        "FREE" -> "自由话题"
        else -> ""
    }
    val lastRoleLabel = when (entry.lastRole) {
        "USER" -> "用户"
        "ASSISTANT" -> "助手"
        else -> "无"
    }
    val outcomeLabel = when (entry.outcome) {
        "sent" -> "✅ 已发送"
        "pass" -> "⏭ 跳过(PASS)"
        "not_due" -> "🕐 未到期"
        "slot_consumed" -> "🕐 已处理"
        "config_incomplete" -> "⚠️ 配置缺失"
        "api_error" -> "❌ 接口错误"
        "pending_wait" -> "⏳ 待对账"
        "pending_dropped" -> "⚠️ 对账丢失"
        else -> entry.outcome
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TulpaPink, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(timeStr, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TulpaPinkDark)
            Spacer(modifier = Modifier.width(8.dp))
            Text(triggerLabel, fontSize = 11.sp, color = TulpaPinkDark)
            if (modeLabel.isNotEmpty()) {
                Spacer(modifier = Modifier.width(4.dp))
                Text("· $modeLabel", fontSize = 11.sp, color = TulpaPinkDark.copy(alpha = 0.8f))
            }
        }
        Text(
            "最后消息角色=$lastRoleLabel · 用户已回复=${if (entry.lastUserReplied) "是" else "否"} · 用户消息数=${entry.userMessageCount}",
            fontSize = 11.sp,
            color = TulpaPinkDark.copy(alpha = 0.7f)
        )
        Text(
            "$outcomeLabel · ${debugReasonText(entry.reason)}",
            fontSize = 11.sp,
            color = TulpaPinkDark
        )
    }
}
