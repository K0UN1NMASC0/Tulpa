package me.rerere.rikkahub.ui.pages.favorite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.db.entity.FavoriteEntity
import me.rerere.rikkahub.data.favorite.NodeFavoriteAdapter
import me.rerere.rikkahub.data.model.FavoriteLegacyRecovery
import me.rerere.rikkahub.data.model.FavoriteType
import me.rerere.rikkahub.data.model.NodeFavoriteSnapshot
import me.rerere.rikkahub.data.model.buildFavoriteMessageSnapshot
import me.rerere.rikkahub.data.model.findFavoriteMessageNodeId
import me.rerere.rikkahub.data.model.hasReadableContent
import me.rerere.rikkahub.data.repository.ConversationRepository
import me.rerere.rikkahub.data.repository.FavoriteRepository
import me.rerere.rikkahub.utils.JsonInstant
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
     * 旧版收藏只存了截断摘要。这里只在原对话里找回被收藏的那一条消息，
     * 拼成单条快照；成功后顺手回填 snapshotJson（保留其余元信息不变）。
     */
    suspend fun recoverLegacySnapshot(item: NodeFavoriteListItem): NodeFavoriteSnapshot? {
        val original = item.snapshot
        if (original?.hasReadableContent() == true) return original
        val conversation = runCatching {
            conversationRepository.getConversationById(item.conversationId)
        }.getOrNull() ?: return null
        val recovered = runCatching {
            FavoriteLegacyRecovery.findMessage(
                conversation = conversation,
                favoriteNodeId = item.nodeId,
                favoriteMessageId = original?.message?.messageId?.takeIf { it.isNotBlank() },
                preview = item.preview,
                favoriteCreatedAtMillis = item.createdAt,
            )
        }.getOrNull() ?: return null
        val recoveredSnapshot = runCatching {
            NodeFavoriteSnapshot(
                conversationId = conversation.id.toString(),
                conversationTitle = conversation.title.ifBlank { item.conversationTitle },
                nodeId = recovered.nodeId.toString(),
                message = recovered.message.buildFavoriteMessageSnapshot(),
                previousMessage = original?.previousMessage,
            )
        }.getOrNull() ?: return null
        if (!recoveredSnapshot.hasReadableContent()) return null

        runCatching {
            val entity = favoriteRepository.getByRefKey(item.refKey) ?: return@runCatching
            val stored = NodeFavoriteAdapter.decodeSnapshot(entity)
            if (stored?.hasReadableContent() != true) {
                favoriteRepository.upsert(
                    entity.copy(snapshotJson = JsonInstant.encodeToString(recoveredSnapshot))
                )
            }
        }
        return recoveredSnapshot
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
