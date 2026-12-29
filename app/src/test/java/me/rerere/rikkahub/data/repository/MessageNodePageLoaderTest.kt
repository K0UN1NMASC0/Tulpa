package me.rerere.rikkahub.data.repository

import android.database.sqlite.SQLiteBlobTooBigException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageNodePageLoaderTest {
    @Test
    fun loadMessageNodePagesCollectsAllPages() = runBlocking {
        val pages = listOf(listOf(1, 2), listOf(3), emptyList())
        var calls = 0
        val result = loadMessageNodePages(pageSize = 2) { _, _ ->
            pages[calls++]
        }

        assertEquals(listOf(1, 2, 3), result)
        assertEquals(3, calls)
    }

    @Test
    fun loadMessageNodePagesSkipsUnreadablePages() = runBlocking {
        val result = loadMessageNodePages(pageSize = 2) { _, offset ->
            when (offset) {
                0 -> throw SQLiteBlobTooBigException("blob too big")
                2 -> throw IllegalStateException("row could not be read")
                4 -> listOf(5, 6)
                else -> emptyList()
            }
        }

        assertEquals(listOf(5, 6), result)
    }

    @Test
    fun loadMessageNodePagesRethrowsCancellation() {
        var calls = 0
        try {
            runBlocking {
                loadMessageNodePages<Int>(pageSize = 2) { _, _ ->
                    calls++
                    if (calls == 1) {
                        throw CancellationException("cancelled")
                    }
                    emptyList()
                }
            }
            throw AssertionError("CancellationException should not be swallowed")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
        assertEquals(1, calls)
    }
}
