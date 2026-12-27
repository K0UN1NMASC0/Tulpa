package me.rerere.rikkahub.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.rerere.ai.core.MessageRole
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessagePart
import kotlin.uuid.Uuid

@Serializable
enum class FavoriteType(val value: String) {
    @SerialName("node")
    NODE("node"),

    // Keep old value for compatibility with existing data.
    @SerialName("message")
    MESSAGE("message");

    companion object {
        fun fromValue(value: String): FavoriteType? = entries.firstOrNull { it.value == value }
    }
}

@Serializable
data class FavoriteMeta(
    val title: String? = null,
    val subtitle: String? = null,
    val previewText: String? = null,
)

@Serializable
data class NodeFavoriteRef(
    val conversationId: Uuid,
    val nodeId: Uuid,
)

data class NodeFavoriteTarget(
    val conversationId: Uuid,
    val conversationTitle: String,
    val nodeId: Uuid,
    val node: MessageNode,
    val previousNode: MessageNode? = null,
    val conversationNodes: List<MessageNode> = emptyList(),
)

@Serializable
data class FavoriteMessageSnapshot(
    val messageId: String = "",
    val role: String = "",
    val text: String = "",
    val translation: String? = null,
    val createdAt: String = "",
    val attachments: List<String> = emptyList(),
)

@Serializable
data class NodeFavoriteSnapshot(
    val version: Int = 1,
    val conversationId: String = "",
    val conversationTitle: String = "",
    val nodeId: String = "",
    val message: FavoriteMessageSnapshot = FavoriteMessageSnapshot(),
    val previousMessage: FavoriteMessageSnapshot? = null,
    /** 收藏当时的完整对话（当前选中的每一条消息），用于不依赖原窗口也能完整阅读。 */
    val conversationMessages: List<FavoriteMessageSnapshot> = emptyList(),
)

private val FAVORITE_TIME_REMINDER_PATTERN = Regex("""<time_reminder>[\s\S]*?</time_reminder>\n?""")

/** 收藏完整的正文与译文；同时去掉仅用于模型的时间锚点。 */
fun UIMessage.buildFavoriteMessageSnapshot(): FavoriteMessageSnapshot {
    val text = parts
        .filterIsInstance<UIMessagePart.Text>()
        .map { FAVORITE_TIME_REMINDER_PATTERN.replace(it.text, "").trim() }
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
    val attachments = parts.mapNotNull { part ->
        when (part) {
            is UIMessagePart.Image -> "图片"
            is UIMessagePart.Video -> "视频"
            is UIMessagePart.Audio -> "语音"
            is UIMessagePart.Document -> "文件：${part.fileName.ifBlank { "附件" }}"
            else -> null
        }
    }.distinct()
    return FavoriteMessageSnapshot(
        messageId = id.toString(),
        role = role.name,
        text = text,
        translation = translation?.trim()?.takeIf { it.isNotBlank() },
        createdAt = createdAt.toString(),
        attachments = attachments,
    )
}

fun FavoriteMessageSnapshot.hasVisibleContent(): Boolean =
    text.isNotBlank() || !translation.isNullOrBlank() || attachments.isNotEmpty()

fun NodeFavoriteTarget.buildFavoriteSnapshot(): NodeFavoriteSnapshot {
    val nodes = conversationNodes.ifEmpty { listOfNotNull(previousNode, node) }
        .let { list -> if (list.any { it.id == nodeId }) list else list + node }
    val conversationMessages = nodes.mapNotNull { candidate ->
        runCatching { candidate.currentMessage.buildFavoriteMessageSnapshot() }.getOrNull()
    }.filter { it.hasVisibleContent() }
    return NodeFavoriteSnapshot(
        conversationId = conversationId.toString(),
        conversationTitle = conversationTitle,
        nodeId = nodeId.toString(),
        message = node.currentMessage.buildFavoriteMessageSnapshot(),
        previousMessage = runCatching {
            previousNode?.currentMessage?.buildFavoriteMessageSnapshot()
        }.getOrNull(),
        conversationMessages = conversationMessages,
    )
}

fun Conversation.buildFavoriteConversationMessages(): List<FavoriteMessageSnapshot> =
    messageNodes.mapNotNull { node ->
        runCatching { node.currentMessage.buildFavoriteMessageSnapshot() }.getOrNull()
    }.filter { it.hasVisibleContent() }

/**
 * 回到原对话时先按节点 id 找；对话被原地压缩后节点 id 会重新生成，
 * 此时用收藏快照里的消息 id 找回仍保留着的那条消息。
 */
fun findFavoriteMessageNodeId(
    nodes: List<MessageNode>,
    favoriteNodeId: Uuid,
    favoriteMessageId: String?,
): Uuid? {
    nodes.firstOrNull { it.id == favoriteNodeId }?.let { return it.id }
    if (favoriteMessageId.isNullOrBlank()) return null
    return nodes.firstOrNull { node ->
        node.messages.any { it.id.toString() == favoriteMessageId }
    }?.id
}

/**
 * 收藏快照与原对话（若还在）取并集：既保留收藏时的完整上下文，
 * 也补上之后继续聊的新消息。同一条消息以收藏时保存的正文优先。
 */
fun mergeFavoriteConversationMessages(
    stored: List<FavoriteMessageSnapshot>,
    live: List<FavoriteMessageSnapshot>,
): List<FavoriteMessageSnapshot> {
    if (stored.isEmpty()) return live
    if (live.isEmpty()) return stored

    fun key(message: FavoriteMessageSnapshot): String =
        message.messageId.ifBlank { "${message.role}|${message.createdAt}|${message.text.hashCode()}" }

    val liveByKey = live.associateBy(::key)
    val merged = LinkedHashMap<String, FavoriteMessageSnapshot>()
    stored.forEach { message ->
        val liveMessage = liveByKey[key(message)]
        merged[key(message)] = liveMessage?.let { mergeFavoriteMessage(message, it) } ?: message
    }
    live.forEach { message ->
        if (!merged.containsKey(key(message))) merged[key(message)] = message
    }
    if (merged.values.any { it.createdAt.isBlank() }) return merged.values.toList()

    val storedOrder = stored.withIndex().associate { key(it.value) to it.index }
    val liveOrder = live.withIndex().associate { key(it.value) to it.index }
    return merged.values.sortedWith(
        compareBy<FavoriteMessageSnapshot> { it.createdAt }
            .thenBy { message ->
                storedOrder[key(message)] ?: (stored.size + (liveOrder[key(message)] ?: Int.MAX_VALUE))
            }
    )
}

private fun mergeFavoriteMessage(
    stored: FavoriteMessageSnapshot,
    live: FavoriteMessageSnapshot,
): FavoriteMessageSnapshot = stored.copy(
    text = stored.text.ifBlank { live.text },
    translation = stored.translation?.takeIf { it.isNotBlank() } ?: live.translation,
    role = stored.role.ifBlank { live.role },
    createdAt = stored.createdAt.ifBlank { live.createdAt },
    attachments = stored.attachments.ifEmpty { live.attachments },
)

fun UIMessage.buildFavoritePreview(maxLength: Int = 160): String {
    val plainText = parts
        .filterIsInstance<UIMessagePart.Text>()
        .joinToString("\n") { it.text.trim() }
        .trim()
    if (plainText.isNotBlank()) {
        return plainText.take(maxLength)
    }
    return when (role) {
        MessageRole.USER -> "[User Message]"
        MessageRole.ASSISTANT -> "[Assistant Message]"
        MessageRole.SYSTEM -> "[System Message]"
        MessageRole.TOOL -> "[Tool Message]"
    }
}

fun MessageNode.buildFavoritePreview(maxLength: Int = 160): String {
    return currentMessage.buildFavoritePreview(maxLength)
}
