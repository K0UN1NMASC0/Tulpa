package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Message01
import me.rerere.hugeicons.stroke.MessageBlocked
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.db.dao.ConversationDAO
import me.rerere.rikkahub.data.db.dao.MessageNodeDAO
import me.rerere.rikkahub.data.db.dao.getMessageCountsByConversation
import me.rerere.rikkahub.data.db.entity.ConversationEntity
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.ui.components.message.ChatMessage
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.context.showMood
import me.rerere.rikkahub.ui.pages.chat.AssistantBackground
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import me.rerere.rikkahub.utils.toLocalDateTime
import org.koin.compose.koinInject
import java.time.Instant
import kotlin.uuid.Uuid

private const val DELETED_ASSISTANT_TITLE = "已删除助手"

private data class AssistantChatGroup(
    val assistantId: String,
    val title: String,
    val supporting: String,
    val deleted: Boolean,
)

private fun findAssistant(assistants: List<Assistant>, assistantId: String): Assistant? {
    val id = runCatching { Uuid.parse(assistantId) }.getOrNull() ?: return null
    return assistants.firstOrNull { it.id == id }
}

/**
 * 第一层：按对话表里实际出现的 assistantId 分组（包含助手已被删除的残留记录）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRecordManagerPage(
    conversationDao: ConversationDAO = koinInject(),
    messageNodeDao: MessageNodeDAO = koinInject(),
) {
    val navController = LocalNavController.current
    val settings = LocalSettings.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val conversations by produceState<List<ConversationEntity>?>(initialValue = null, conversationDao) {
        conversationDao.getAll().collect { value = it }
    }
    val messageCounts by produceState<Map<String, Int>>(initialValue = emptyMap(), conversations) {
        if (conversations != null) {
            value = runCatching {
                messageNodeDao.getMessageCountsByConversation()
                    .associate { it.conversationId to it.messageCount }
            }.getOrDefault(emptyMap())
        }
    }

    val groups = remember(conversations, messageCounts, settings.assistants) {
        conversations.orEmpty()
            .groupBy { it.assistantId }
            .map { (assistantId, entityList) ->
                val assistant = findAssistant(settings.assistants, assistantId)
                val assistantName = assistant?.name?.takeIf { it.isNotBlank() }
                val totalMessages = entityList.sumOf { messageCounts[it.id] ?: 0 }
                val deleted = assistantName == null
                val title = assistantName ?: if (assistant == null) DELETED_ASSISTANT_TITLE else "未命名助手"
                val idSuffix = assistantId.takeLast(8).ifBlank { "未知" }
                val supporting = buildString {
                    if (deleted) append("ID 尾号 $idSuffix · ")
                    append("${entityList.size} 个窗口 · $totalMessages 条消息")
                }
                AssistantChatGroup(
                    assistantId = assistantId,
                    title = title,
                    supporting = supporting,
                    deleted = deleted,
                )
            }
            .sortedWith(compareBy<AssistantChatGroup> { it.deleted }.thenBy { it.title.lowercase() })
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("多助手聊天记录管理") },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor
    ) { innerPadding ->
        when {
            conversations == null -> Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }

            groups.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("暂无聊天记录")
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = innerPadding + PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        text = "仅列出数据库中实际存在聊天记录的助手。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
                items(groups, key = { it.assistantId }) { group ->
                    CardGroup {
                        item(
                            onClick = { navController.navigate(Screen.ChatRecordAssistant(group.assistantId)) },
                            leadingContent = {
                                Icon(
                                    imageVector = if (group.deleted) HugeIcons.MessageBlocked else HugeIcons.Message01,
                                    contentDescription = null,
                                    tint = if (group.deleted) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            },
                            headlineContent = { Text(group.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(group.supporting) },
                            trailingContent = { Icon(HugeIcons.ArrowRight01, null) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 第二层：某个 assistantId 名下的全部聊天窗口。点击查看，长按删除单个窗口。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatRecordAssistantPage(
    assistantId: String,
    conversationDao: ConversationDAO = koinInject(),
    messageNodeDao: MessageNodeDAO = koinInject(),
    repository: ConversationRepository = koinInject(),
) {
    val navController = LocalNavController.current
    val settings = LocalSettings.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val conversations by produceState<List<ConversationEntity>?>(initialValue = null, conversationDao) {
        conversationDao.getAll().collect { value = it }
    }
    val messageCounts by produceState<Map<String, Int>>(initialValue = emptyMap(), conversations) {
        if (conversations != null) {
            value = runCatching {
                messageNodeDao.getMessageCountsByConversation()
                    .associate { it.conversationId to it.messageCount }
            }.getOrDefault(emptyMap())
        }
    }
    val assistant = remember(settings.assistants, assistantId) { findAssistant(settings.assistants, assistantId) }
    val assistantName = assistant?.name?.takeIf { it.isNotBlank() }
    val deleted = assistantName == null
    val title = assistantName ?: if (assistant == null) DELETED_ASSISTANT_TITLE else "未命名助手"
    val windows = remember(conversations, assistantId) {
        conversations.orEmpty()
            .filter { it.assistantId == assistantId }
            .sortedByDescending { it.updateAt }
    }
    val totalMessages = windows.sumOf { messageCounts[it.id] ?: 0 }

    var pendingDelete by remember { mutableStateOf<ConversationEntity?>(null) }
    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("确认删除此聊天窗口？") },
            text = {
                Text(
                    "「${target.title.ifBlank { "未命名对话" }}」删除后不可恢复。" +
                        "仅删除该窗口及其消息记录，不删除助手或记忆。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        val ok = runCatching { repository.deleteConversationById(target.id) }.isSuccess
                        toaster.showMood(if (ok) "已删除该聊天窗口" else "删除失败")
                    }
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            },
        )
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title) },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor
    ) { innerPadding ->
        when {
            conversations == null -> Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }

            windows.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("该助手名下已没有聊天窗口")
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = innerPadding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "共 ${windows.size} 个窗口 · $totalMessages 条消息",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (deleted) {
                            Text(
                                text = "助手 ID：$assistantId",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "点击窗口查看聊天记录，长按可删除该窗口",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(windows, key = { it.id }) { entity ->
                    ListItem(
                        headlineContent = {
                            Text(
                                text = entity.title.ifBlank { "未命名对话" },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        supportingContent = {
                            Text(
                                "${messageCounts[entity.id] ?: 0} 条消息 · " +
                                    Instant.ofEpochMilli(entity.updateAt).toLocalDateTime()
                            )
                        },
                        leadingContent = { Icon(HugeIcons.Message01, null) },
                        colors = CustomColors.listItemColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .combinedClickable(
                                onClick = { navController.navigate(Screen.ChatRecordViewer(entity.id)) },
                                onLongClick = { pendingDelete = entity },
                            ),
                    )
                }
            }
        }
    }
}

/**
 * 第三层：纯只读查看某个窗口当前选中的历史消息，复用真实聊天气泡渲染，不提供输入框或模型操作。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRecordViewerPage(
    conversationId: String,
    repository: ConversationRepository = koinInject(),
) {
    val navController = LocalNavController.current
    val settings = LocalSettings.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val conversationResult by produceState<Result<Conversation?>?>(initialValue = null, conversationId) {
        value = runCatching {
            repository.getConversationById(Uuid.parse(conversationId))
        }
    }
    val conversation = conversationResult?.getOrNull()
    val assistant = conversation?.let { conv ->
        settings.assistants.firstOrNull { it.id == conv.assistantId }
    }

    var showDeleteDialog by remember { mutableStateOf(false) }
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("是否删除此聊天记录/窗口？") },
            text = { Text("删除后不可恢复。仅删除该窗口及其消息记录，不会删除助手或记忆。") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    scope.launch {
                        val ok = runCatching { repository.deleteConversationById(conversationId) }.isSuccess
                        if (ok) {
                            toaster.showMood("已删除该聊天记录")
                            navController.popBackStack()
                        } else {
                            toaster.showMood("删除失败")
                        }
                    }
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("取消") }
            },
        )
    }

    val backgroundSettings = remember(settings, assistant) {
        if (assistant != null) settings.copy(assistantId = assistant.id) else settings
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        if (backgroundSettings.assistants.isNotEmpty()) {
            AssistantBackground(setting = backgroundSettings, modifier = Modifier.fillMaxSize())
        }
        Scaffold(
            topBar = {
                LargeFlexibleTopAppBar(
                    title = {
                        Text(
                            text = conversation?.title?.ifBlank { "聊天记录" } ?: "聊天记录",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = { BackButton() },
                    actions = {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(
                                imageVector = HugeIcons.Cancel01,
                                contentDescription = "删除此聊天记录",
                            )
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = CustomColors.topBarColors
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = Color.Transparent
        ) { innerPadding ->
            when {
                conversationResult == null -> Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }

                conversation == null -> Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("找不到该聊天记录，或记录已损坏")
                }

                conversation.messageNodes.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("该窗口没有聊天记录")
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = innerPadding + PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(
                        items = conversation.messageNodes,
                        key = { index, node -> "$index-${node.id}" }
                    ) { index, node ->
                        ChatMessage(
                            node = node,
                            assistant = assistant,
                            lastMessage = index == conversation.messageNodes.lastIndex,
                            readOnly = true,
                            onFork = {},
                            onRegenerate = {},
                            onEdit = {},
                            onShare = {},
                            onDelete = {},
                            onUpdate = {},
                        )
                    }
                }
            }
        }
    }
}
