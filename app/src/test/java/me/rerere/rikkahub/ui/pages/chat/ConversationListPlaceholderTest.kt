package me.rerere.rikkahub.ui.pages.chat

import androidx.paging.LoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationListPlaceholderTest {

    @Test
    fun emptyListIsLoadingBeforeRefreshCompletes() {
        assertEquals(
            ConversationListPlaceholder.Loading,
            conversationListPlaceholder(0, LoadState.Loading)
        )
        assertEquals(
            ConversationListPlaceholder.Loading,
            conversationListPlaceholder(0, LoadState.Idle)
        )
        assertEquals(
            ConversationListPlaceholder.Loading,
            conversationListPlaceholder(0, LoadState.NotLoading(endOfPaginationReached = false))
        )
    }

    @Test
    fun emptyListShowsEmptyOnlyAfterCompletedRefresh() {
        assertEquals(
            ConversationListPlaceholder.Empty,
            conversationListPlaceholder(0, LoadState.NotLoading(endOfPaginationReached = true))
        )
    }

    @Test
    fun refreshErrorIsShownAsError() {
        assertEquals(
            ConversationListPlaceholder.Error,
            conversationListPlaceholder(0, LoadState.Error(RuntimeException("db busy")))
        )
    }

    @Test
    fun loadedItemsHideThePlaceholder() {
        assertNull(conversationListPlaceholder(3, LoadState.Loading))
        assertNull(conversationListPlaceholder(1, LoadState.Error(RuntimeException("refresh failed"))))
    }
}
