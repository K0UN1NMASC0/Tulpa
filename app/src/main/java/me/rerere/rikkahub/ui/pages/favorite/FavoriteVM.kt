package me.rerere.rikkahub.ui.pages.favorite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.db.entity.FavoriteEntity
import me.rerere.rikkahub.data.favorite.NodeFavoriteAdapter
import me.rerere.rikkahub.data.model.FavoriteType
import me.rerere.rikkahub.data.model.FavoriteMessageSnapshot
import me.rerere.rikkahub.data.model.NodeFavoriteSnapshot
import me.rerere.rikkahub.data.model.buildFavoriteConversationMessages
import me.rerere.rikkahub.data.model.findFavoriteMessageNodeId
import me.rerere.rikkahub.data.model.mergeFavoriteConversationMessages
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.FavoriteRepository
import kotlin.uuid.Uuid

sealed interface FavoriteOriginalTarget {
    data class Open(val nodeId: Uuid?) : FavoriteOriginalTarget
    data object Missing : FavoriteOriginalTarget
}

data class NodeFavoriteListItem(
    val id: String,
    val refKey: String,
    val conversationId: Uuid,
    val nodeId: Uuid,
    val conversationTitle: String,
    val preview: String,
    val createdAt: Long,
    val snapshot: NodeFavoriteSnapshot? = null,
)

class FavoriteVM(
    private val favoriteRepository: FavoriteRepository,
    private val conversationRepository: ConversationRepository,
) : ViewModel() {
    val nodeFavorites = favoriteRepository
        .listByType(FavoriteType.NODE)
        .map { favorites ->
            favorites.mapNotNull { entity ->
                val ref = NodeFavoriteAdapter.decodeRef(entity) ?: return@mapNotNull null
                val meta = NodeFavoriteAdapter.decodeMeta(entity)

                NodeFavoriteListItem(
                    id = entity.id,
                    refKey = entity.refKey,
                    conversationId = ref.conversationId,
                    nodeId = ref.nodeId,
                    conversationTitle = meta?.title.orEmpty(),
                    preview = meta?.previewText ?: "",
                    createdAt = entity.createdAt,
                    snapshot = NodeFavoriteAdapter.decodeSnapshot(entity),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun removeFavorite(refKey: String) {
        viewModelScope.launch {
            favoriteRepository.deleteByRefKey(refKey)
        }
    }

    suspend fun getEntityByRefKey(refKey: String): FavoriteEntity? {
        return favoriteRepository.getByRefKey(refKey)
    }

    fun restoreFavorite(entity: FavoriteEntity) {
        viewModelScope.launch {
            favoriteRepository.upsert(entity)
        }
    }

    /**
     * 阅读页的完整对话 = 收藏时保存的对话快照 ∪ 仍然存在的原对话。
     * 原对话被原地压缩（节点 id 改变）不影响这里；原对话删了也还能看快照。
     */
    suspend fun loadConversationMessages(item: NodeFavoriteListItem): List<FavoriteMessageSnapshot> {
        val stored = item.snapshot?.conversationMessages.orEmpty()
        val live = runCatching {
            conversationRepository.getConversationById(item.conversationId)
                ?.buildFavoriteConversationMessages()
                .orEmpty()
        }.getOrDefault(emptyList())
        return mergeFavoriteConversationMessages(stored, live)
    }

    /**
     * 只要原对话还在就允许跳回；目标节点被压缩重写后，用消息 id 尝试找回新节点。
     * 找不到节点也没关系：回到对话本身，不把“还在的对话”误报成已归档。
     */
    suspend fun resolveOriginalTarget(item: NodeFavoriteListItem): FavoriteOriginalTarget {
        val exists = runCatching {
            conversationRepository.existsConversationById(item.conversationId)
        }.getOrDefault(false)
        if (!exists) return FavoriteOriginalTarget.Missing
        val nodeId = runCatching {
            conversationRepository.getConversationById(item.conversationId)?.let { conversation ->
                findFavoriteMessageNodeId(
                    nodes = conversation.messageNodes,
                    favoriteNodeId = item.nodeId,
                    favoriteMessageId = item.snapshot?.message?.messageId,
                )
            }
        }.getOrNull()
        return FavoriteOriginalTarget.Open(nodeId)
    }
}
