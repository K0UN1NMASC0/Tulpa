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
)

@Serializable
data class FavoriteMessageSnapshot(
    val messageId: String = "",
    val role: String = "",
    val text: String = "",
    val translation: String? = null,
    val createdAt: String = "",
)

@Serializable
data class NodeFavoriteSnapshot(
    val version: Int = 1,
    val conversationId: String = "",
    val conversationTitle: String = "",
    val nodeId: String = "",
    val message: FavoriteMessageSnapshot = FavoriteMessageSnapshot(),
    val previousMessage: FavoriteMessageSnapshot? = null,
)

private val FAVORITE_TIME_REMINDER_PATTERN = Regex("""<time_reminder>[\s\S]*?</time_reminder>\n?""")

/** 收藏完整的正文与译文；同时去掉仅用于模型的时间锚点。 */
fun UIMessage.buildFavoriteMessageSnapshot(): FavoriteMessageSnapshot {
    val text = parts
        .filterIsInstance<UIMessagePart.Text>()
        .map { FAVORITE_TIME_REMINDER_PATTERN.replace(it.text, "").trim() }
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
    return FavoriteMessageSnapshot(
        messageId = id.toString(),
        role = role.name,
        text = text,
        translation = translation?.trim()?.takeIf { it.isNotBlank() },
        createdAt = createdAt.toString(),
    )
}

fun NodeFavoriteTarget.buildFavoriteSnapshot(): NodeFavoriteSnapshot {
    return NodeFavoriteSnapshot(
        conversationId = conversationId.toString(),
        conversationTitle = conversationTitle,
        nodeId = nodeId.toString(),
        message = node.currentMessage.buildFavoriteMessageSnapshot(),
        previousMessage = runCatching {
            previousNode?.currentMessage?.buildFavoriteMessageSnapshot()
        }.getOrNull(),
    )
}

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
