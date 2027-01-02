package me.rerere.rikkahub.ui.pages.voice

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Download04
import me.rerere.hugeicons.stroke.Favourite
import me.rerere.hugeicons.stroke.InLove
import me.rerere.hugeicons.stroke.Play
import me.rerere.hugeicons.stroke.Stop
import me.rerere.rikkahub.data.db.dao.ConversationDAO
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.utils.VoiceBlockUtils
import me.rerere.rikkahub.data.voice.VoiceCacheManager
import me.rerere.rikkahub.data.voice.VoiceFilePlayer
import me.rerere.rikkahub.data.voice.VoiceRecord
import me.rerere.rikkahub.ui.components.ai.TablerIcons
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.pages.favorite.FavoriteLook
import me.rerere.rikkahub.ui.pages.favorite.FavoritePill
import me.rerere.rikkahub.ui.pages.favorite.FavoriteRoundIconButton
import me.rerere.rikkahub.ui.pages.favorite.FavoriteTheme
import me.rerere.rikkahub.ui.pages.favorite.GroupHeader
import me.rerere.rikkahub.ui.pages.favorite.favoritePaperBackground
import org.koin.compose.koinInject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.uuid.Uuid

private const val UNLINKED_WINDOW_KEY = "__unlinked__"
private val voiceTagPattern = Regex("""<voice>([\s\S]*?)</voice>""")
private val bracketedTagPattern = Regex("""\[.*?]""")

private data class VoiceWindowRef(
    val id: String,
    val title: String,
)

private data class VoiceWindowGroup(
    val key: String,
    val title: String,
    val records: List<VoiceRecord>,
)

@Composable
fun VoiceArchivePage() {
    val context = LocalContext.current
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()
    val voiceCacheManager = remember { VoiceCacheManager(context) }
    val conversationDao: ConversationDAO = koinInject()
    val conversationRepository: ConversationRepository = koinInject()

    var records by remember { mutableStateOf(voiceCacheManager.getAllRecords()) }
    var totalSize by remember { mutableStateOf(voiceCacheManager.getTotalCacheSize()) }
    var onlyFavorites by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var playingHash by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<VoiceRecord?>(null) }
    val showVoiceTags = remember { mutableStateMapOf<String, Boolean>() }

    var windowAssignments by remember { mutableStateOf<Map<String, VoiceWindowRef>>(emptyMap()) }
    var assignmentsLoaded by remember { mutableStateOf(false) }
    val recordSignature = remember(records) { records.map { it.hash }.sorted() }

    DisposableEffect(Unit) {
        onDispose {
            VoiceFilePlayer.stop()
        }
    }

    fun refresh() {
        records = voiceCacheManager.getAllRecords()
        totalSize = voiceCacheManager.getTotalCacheSize()
    }

    LaunchedEffect(recordSignature) {
        if (recordSignature.isEmpty()) {
            windowAssignments = emptyMap()
            assignmentsLoaded = true
        } else {
            assignmentsLoaded = false
            windowAssignments = withContext(Dispatchers.IO) {
                resolveVoiceWindows(records, conversationDao, conversationRepository)
            }
            assignmentsLoaded = true
        }
    }

    val displayedRecords = remember(records, onlyFavorites) {
        if (onlyFavorites) records.filter { it.isFavorite } else records
    }
    val groups = remember(displayedRecords, windowAssignments, assignmentsLoaded) {
        buildVoiceWindowGroups(displayedRecords, windowAssignments, assignmentsLoaded)
    }

    FavoriteTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent,
            contentColor = FavoriteLook.Ink,
        ) {
            Box(modifier = Modifier.fillMaxSize().favoritePaperBackground()) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentColor = FavoriteLook.Ink,
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        LazyColumn(
                            modifier = Modifier
                                .widthIn(max = 680.dp)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(
                                start = 22.dp,
                                end = 22.dp,
                                top = 10.dp,
                                bottom = 48.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            item(key = "voice_header") {
                                VoiceArchiveHeader(
                                    totalCount = records.size,
                                    favoriteCount = records.count { it.isFavorite },
                                    totalSize = totalSize,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                            item(key = "voice_tools") {
                                VoiceTools(
                                    onlyFavorites = onlyFavorites,
                                    onOnlyFavoritesChange = { onlyFavorites = it },
                                    visibleCount = displayedRecords.size,
                                    totalCount = records.size,
                                    onClearCache = { showClearDialog = true },
                                )
                            }
                            when {
                                records.isEmpty() -> {
                                    item(key = "voice_empty") {
                                        VoiceEmptyState("还没有缓存的语音")
                                    }
                                }

                                !assignmentsLoaded -> {
                                    item(key = "voice_loading") {
                                        VoiceEmptyState("正在按聊天窗口整理…")
                                    }
                                }

                                displayedRecords.isEmpty() -> {
                                    item(key = "voice_no_favorite") {
                                        VoiceEmptyState("还没有收藏的语音哦")
                                    }
                                }

                                else -> {
                                    groups.forEach { group ->
                                        item(key = "voice_group_${group.key}") {
                                            GroupHeader(
                                                windowName = group.title,
                                                count = group.records.size,
                                                countUnit = "条",
                                            )
                                        }
                                        items(group.records, key = { it.hash }) { record ->
                                            VoiceRecordCard(
                                                record = record,
                                                showTags = showVoiceTags[record.hash] == true,
                                                isPlaying = playingHash == record.hash,
                                                onPlay = {
                                                    val file = voiceCacheManager.getAudioFile(record.hash)
                                                    if (file.exists()) {
                                                        VoiceFilePlayer.playOrStop(
                                                            context,
                                                            record.hash,
                                                            file,
                                                        ) { hash, playing ->
                                                            playingHash = if (playing) hash else null
                                                        }
                                                    } else {
                                                        Toast.makeText(context, "音频文件不存在", Toast.LENGTH_SHORT).show()
                                                        refresh()
                                                    }
                                                },
                                                onToggleFavorite = {
                                                    voiceCacheManager.toggleFavoriteByHash(record.hash)
                                                    refresh()
                                                },
                                                onToggleTags = {
                                                    showVoiceTags[record.hash] =
                                                        !(showVoiceTags[record.hash] ?: false)
                                                },
                                                onSave = {
                                                    scope.launch {
                                                        val file = voiceCacheManager.getAudioFile(record.hash)
                                                        val success = voiceCacheManager.saveFileToDownloads(file)
                                                        Toast.makeText(
                                                            context,
                                                            if (success) "已保存到 Download/Koun语音" else "保存失败",
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                },
                                                onDeleteRequest = { pendingDelete = record },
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

    pendingDelete?.let { record ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("确认删除这条语音吗？") },
            text = { Text("删除后不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    if (playingHash == record.hash) {
                        VoiceFilePlayer.stop()
                        playingHash = null
                    }
                    voiceCacheManager.deleteRecord(record.hash)
                    pendingDelete = null
                    refresh()
                    Toast.makeText(context, "已删除这条语音", Toast.LENGTH_SHORT).show()
                }) {
                    Text("删除", color = FavoriteLook.AccentDeep)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消")
                }
            },
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清理语音缓存") },
            text = { Text("要清空未收藏的缓存语音，还是清空全部语音？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        VoiceFilePlayer.stop()
                        playingHash = null
                        voiceCacheManager.clearAllCache(keepFavorites = true)
                        refresh()
                        showClearDialog = false
                        Toast.makeText(context, "已清理未收藏的缓存", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("仅清理未收藏")
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            VoiceFilePlayer.stop()
                            playingHash = null
                            voiceCacheManager.clearAllCache(keepFavorites = false)
                            refresh()
                            showClearDialog = false
                            Toast.makeText(context, "已清空全部缓存", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text("全部清空", color = FavoriteLook.AccentDeep)
                    }
                    TextButton(onClick = { showClearDialog = false }) {
                        Text("取消")
                    }
                }
            },
        )
    }
}

private suspend fun resolveVoiceWindows(
    records: List<VoiceRecord>,
    conversationDao: ConversationDAO,
    conversationRepository: ConversationRepository,
): Map<String, VoiceWindowRef> {
    val wantedHashes = records.mapTo(HashSet()) { it.hash }
    if (wantedHashes.isEmpty()) return emptyMap()
    val entities = runCatching { conversationDao.getAll().first() }.getOrNull() ?: return emptyMap()
    val recordsByHash = records.associateBy { it.hash }
    val bestMatch = mutableMapOf<String, Pair<Long, VoiceWindowRef>>()

    for (entity in entities) {
        val conversation = runCatching {
            conversationRepository.getConversationById(Uuid.parse(entity.id))
        }.getOrNull() ?: continue
        val window = VoiceWindowRef(
            id = conversation.id.toString(),
            title = conversation.title.trim().ifBlank { "未命名窗口" },
        )
        for (node in conversation.messageNodes) {
            for (message in node.messages) {
                val messageMillis = runCatching {
                    message.createdAt.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
                }.getOrNull()
                for (part in message.parts) {
                    if (part !is UIMessagePart.Text) continue
                    for (match in voiceTagPattern.findAll(part.text)) {
                        val content = match.groupValues[1].trim()
                        val hash = VoiceBlockUtils.contentHash(content)
                        if (hash !in wantedHashes) continue
                        val record = recordsByHash[hash] ?: continue
                        val diff = if (messageMillis != null && record.timestamp > 0) {
                            abs(record.timestamp - messageMillis)
                        } else {
                            Long.MAX_VALUE
                        }
                        val previous = bestMatch[hash]
                        if (previous == null || diff < previous.first) {
                            bestMatch[hash] = diff to window
                        }
                    }
                }
            }
        }
    }
    return bestMatch.mapValues { it.value.second }
}

private fun buildVoiceWindowGroups(
    records: List<VoiceRecord>,
    assignments: Map<String, VoiceWindowRef>,
    assignmentsLoaded: Boolean,
): List<VoiceWindowGroup> {
    if (records.isEmpty()) return emptyList()
    val byWindow = LinkedHashMap<String, MutableList<VoiceRecord>>()
    val unlinked = mutableListOf<VoiceRecord>()
    records.forEach { record ->
        val ref = assignments[record.hash]
        if (assignmentsLoaded && ref != null) {
            byWindow.getOrPut(ref.id) { mutableListOf() }.add(record)
        } else {
            unlinked.add(record)
        }
    }
    val groups = mutableListOf<VoiceWindowGroup>()
    byWindow.forEach { (id, windowRecords) ->
        val title = windowRecords.firstNotNullOfOrNull { assignments[it.hash]?.title } ?: "未命名窗口"
        groups.add(
            VoiceWindowGroup(
                key = id,
                title = title,
                records = windowRecords.sortedByDescending { it.timestamp },
            )
        )
    }
    if (unlinked.isNotEmpty()) {
        groups.add(
            VoiceWindowGroup(
                key = UNLINKED_WINDOW_KEY,
                title = "未关联窗口",
                records = unlinked.sortedByDescending { it.timestamp },
            )
        )
    }
    return groups.sortedByDescending { group ->
        group.records.maxOfOrNull { it.timestamp } ?: 0L
    }
}

@Composable
private fun VoiceArchiveHeader(
    totalCount: Int,
    favoriteCount: Int,
    totalSize: Long,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FavoriteRoundIconButton(
            icon = TablerIcons.ArrowLeft,
            contentDescription = "返回",
            onClick = onBack,
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Koun语音",
                color = FavoriteLook.Ink,
                fontFamily = FavoriteLook.Serif,
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 38.sp,
                letterSpacing = 0.7.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "A SMALL VOICE ARCHIVE",
                color = FavoriteLook.Accent.copy(alpha = 0.72f),
                fontFamily = FavoriteLook.Mono,
                fontSize = 9.sp,
                letterSpacing = 1.9.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "共 $totalCount 条 · 收藏 $favoriteCount 条 · ${formatFileSize(totalSize)}",
                color = FavoriteLook.InkFaint,
                fontFamily = FavoriteLook.Sans,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.2.sp,
            )
        }
    }
}

@Composable
private fun VoiceTools(
    onlyFavorites: Boolean,
    onOnlyFavoritesChange: (Boolean) -> Unit,
    visibleCount: Int,
    totalCount: Int,
    onClearCache: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FavoritePill(
                    text = "全部",
                    selected = !onlyFavorites,
                    onClick = { onOnlyFavoritesChange(false) },
                )
                FavoritePill(
                    text = "收藏",
                    selected = onlyFavorites,
                    onClick = { onOnlyFavoritesChange(true) },
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$visibleCount/$totalCount 条",
                color = FavoriteLook.InkFaint,
                fontFamily = FavoriteLook.Mono,
                fontSize = 10.5.sp,
                letterSpacing = 0.3.sp,
            )
            Spacer(Modifier.width(9.dp))
            FavoritePill(
                text = "清理缓存",
                icon = HugeIcons.Delete01,
                enabled = totalCount > 0,
                onClick = onClearCache,
            )
        }
    }
}

@Composable
private fun VoiceEmptyState(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 56.dp, bottom = 24.dp),
        color = FavoriteLook.InkFaint,
        fontFamily = FavoriteLook.Serif,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        textAlign = TextAlign.Center,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VoiceRecordCard(
    record: VoiceRecord,
    showTags: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleTags: () -> Unit,
    onSave: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dateFormat = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
    val dateStr = remember(record.timestamp) { dateFormat.format(Date(record.timestamp)) }
    val sizeStr = remember(record.fileSize) { formatFileSize(record.fileSize) }
    val shownText = remember(record.text, record.displayText, showTags) {
        if (showTags) {
            record.text
        } else {
            record.displayText
                .replace(bracketedTagPattern, "")
                .trim()
                .ifBlank { "（仅含语音标签）" }
        }
    }
    val shape = RoundedCornerShape(22.dp)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = FavoriteLook.Card.copy(alpha = 0.93f),
        contentColor = FavoriteLook.Ink,
        border = BorderStroke(0.8.dp, FavoriteLook.Border),
        shadowElevation = 1.5.dp,
        tonalElevation = 0.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .combinedClickable(
                        onClick = onPlay,
                        onLongClick = { menuExpanded = true },
                    )
                    .padding(start = 21.dp, end = 17.dp, top = 19.dp, bottom = 16.dp),
            ) {
                Text(
                    text = shownText,
                    modifier = Modifier.fillMaxWidth(),
                    color = FavoriteLook.Ink,
                    fontFamily = FavoriteLook.Serif,
                    fontSize = 18.sp,
                    lineHeight = 29.sp,
                    letterSpacing = 0.15.sp,
                )
                Spacer(Modifier.height(17.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(FavoriteLook.AccentSoft)
                            .clickable(onClick = onPlay),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) HugeIcons.Stop else HugeIcons.Play,
                            contentDescription = if (isPlaying) "停止播放" else "播放语音",
                            tint = FavoriteLook.AccentDeep,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (record.isFavorite) HugeIcons.InLove else HugeIcons.Favourite,
                            contentDescription = if (record.isFavorite) "取消收藏" else "收藏语音",
                            tint = if (record.isFavorite) FavoriteLook.Accent else FavoriteLook.InkFaint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = dateStr,
                        color = FavoriteLook.InkFaint,
                        fontFamily = FavoriteLook.Mono,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(10.dp)
                            .background(FavoriteLook.Hairline)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = sizeStr,
                        color = FavoriteLook.InkFaint,
                        fontFamily = FavoriteLook.Mono,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                    )
                }
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (showTags) "隐藏语音标签" else "显示语音标签",
                            color = FavoriteLook.Ink,
                            fontFamily = FavoriteLook.Sans,
                            fontSize = 13.sp,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleTags()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "保存",
                            color = FavoriteLook.Ink,
                            fontFamily = FavoriteLook.Sans,
                            fontSize = 13.sp,
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = HugeIcons.Download04,
                            contentDescription = null,
                            tint = FavoriteLook.InkSoft,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onSave()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "删除",
                            color = FavoriteLook.AccentDeep,
                            fontFamily = FavoriteLook.Sans,
                            fontSize = 13.sp,
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = HugeIcons.Delete01,
                            contentDescription = null,
                            tint = FavoriteLook.AccentDeep,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDeleteRequest()
                    },
                )
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "${bytes}B"
        bytes < 1024 * 1024 -> "${bytes / 1024}KB"
        else -> String.format(Locale.getDefault(), "%.1fMB", bytes / (1024.0 * 1024.0))
    }
}
