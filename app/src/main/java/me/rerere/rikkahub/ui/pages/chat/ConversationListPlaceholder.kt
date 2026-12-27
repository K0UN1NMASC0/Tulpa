package me.rerere.rikkahub.ui.pages.chat

import androidx.paging.LoadState

internal enum class ConversationListPlaceholder {
    Loading,
    Empty,
    Error,
}

/**
 * 决定历史对话列表为空时该显示什么。
 *
 * Paging 刚创建时 itemCount 就是 0，refresh 还是 Loading 或尚未完成的
 * NotLoading；只有首屏加载明确完成且确实没有数据时，才能显示「没有对话记录」。
 */
internal fun conversationListPlaceholder(
    itemCount: Int,
    refresh: LoadState,
): ConversationListPlaceholder? {
    if (itemCount > 0) return null
    return when (refresh) {
        is LoadState.Error -> ConversationListPlaceholder.Error
        is LoadState.NotLoading -> {
            if (refresh.endOfPaginationReached) {
                ConversationListPlaceholder.Empty
            } else {
                ConversationListPlaceholder.Loading
            }
        }
        else -> ConversationListPlaceholder.Loading
    }
}
