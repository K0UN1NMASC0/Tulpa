package me.rerere.rikkahub.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodRecordRulesTest {

    @Test
    fun startCreatesOngoingRecordAndListsNewestFirst() {
        val old = PeriodRecord(id = "old", startEpochDay = 100, endEpochDay = 104)
        val result = PeriodRecordRules.start(listOf(old), startEpochDay = 200, id = "new")

        result as PeriodRecordsResult.Success
        assertEquals(listOf("new", "old"), result.records.map { it.id })
        assertEquals(200L, result.records.first().startEpochDay)
        assertTrue(result.records.first().isOngoing)
        assertNull(result.records.first().endEpochDay)
    }

    @Test
    fun startRejectsWhenAnotherRecordIsOngoing() {
        val active = PeriodRecord(id = "a", startEpochDay = 100)
        val result = PeriodRecordRules.start(listOf(active), startEpochDay = 200, id = "b")

        assertEquals(PeriodRecordsResult.Failure(PeriodRecordError.ONGOING_EXISTS), result)
    }

    @Test
    fun finishSetsEndDateOfOngoingRecord() {
        val active = PeriodRecord(id = "a", startEpochDay = 100)
        val result = PeriodRecordRules.finish(listOf(active), endEpochDay = 105)

        result as PeriodRecordsResult.Success
        assertEquals(PeriodRecord(id = "a", startEpochDay = 100, endEpochDay = 105), result.records.single())
        assertFalse(result.records.single().isOngoing)
        assertNull(PeriodRecordRules.ongoing(result.records))
    }

    @Test
    fun finishRejectsMissingRecordOrEndBeforeStart() {
        assertEquals(
            PeriodRecordsResult.Failure(PeriodRecordError.NOT_FOUND),
            PeriodRecordRules.finish(emptyList(), endEpochDay = 100),
        )
        val active = PeriodRecord(id = "a", startEpochDay = 100)
        assertEquals(
            PeriodRecordsResult.Failure(PeriodRecordError.END_BEFORE_START),
            PeriodRecordRules.finish(listOf(active), endEpochDay = 99),
        )
    }

    @Test
    fun editCanChangeDatesOfFinishedRecord() {
        val finished = PeriodRecord(id = "a", startEpochDay = 100, endEpochDay = 104)
        val updated = finished.copy(startEpochDay = 98, endEpochDay = 106)
        val result = PeriodRecordRules.edit(listOf(finished), updated)

        result as PeriodRecordsResult.Success
        assertEquals(listOf(updated), result.records)
    }

    @Test
    fun editCanForgetEndDateToReopenRecord() {
        val finished = PeriodRecord(id = "a", startEpochDay = 100, endEpochDay = 104)
        val reopened = finished.copy(endEpochDay = null)
        val result = PeriodRecordRules.edit(listOf(finished), reopened)

        result as PeriodRecordsResult.Success
        assertEquals(listOf(reopened), result.records)
        assertEquals("a", PeriodRecordRules.ongoing(result.records)?.id)
    }

    @Test
    fun editRejectsReopeningWhileAnotherRecordIsOngoing() {
        val finished = PeriodRecord(id = "a", startEpochDay = 100, endEpochDay = 104)
        val active = PeriodRecord(id = "b", startEpochDay = 200)
        val result = PeriodRecordRules.edit(
            listOf(finished, active),
            finished.copy(endEpochDay = null),
        )

        assertEquals(PeriodRecordsResult.Failure(PeriodRecordError.ONGOING_EXISTS), result)
    }

    @Test
    fun editRejectsEndBeforeStartAndUnknownRecord() {
        val record = PeriodRecord(id = "a", startEpochDay = 100, endEpochDay = 104)
        assertEquals(
            PeriodRecordsResult.Failure(PeriodRecordError.END_BEFORE_START),
            PeriodRecordRules.edit(listOf(record), record.copy(endEpochDay = 99)),
        )
        assertEquals(
            PeriodRecordsResult.Failure(PeriodRecordError.NOT_FOUND),
            PeriodRecordRules.edit(listOf(record), record.copy(id = "missing")),
        )
    }

    @Test
    fun adjacentRangesAreAllowedButOverlapsAreRejected() {
        val first = PeriodRecord(id = "a", startEpochDay = 100, endEpochDay = 103)
        val adjacent = PeriodRecord(id = "b", startEpochDay = 104, endEpochDay = 107)
        val result = PeriodRecordRules.edit(listOf(first, adjacent), adjacent)

        result as PeriodRecordsResult.Success
        assertEquals(2, result.records.size)

        assertTrue(PeriodRecordRules.start(listOf(first), startEpochDay = 104, id = "c") is PeriodRecordsResult.Success)
        assertEquals(
            PeriodRecordsResult.Failure(PeriodRecordError.OVERLAP),
            PeriodRecordRules.start(listOf(first), startEpochDay = 103, id = "c"),
        )
        assertEquals(
            PeriodRecordsResult.Failure(PeriodRecordError.OVERLAP),
            PeriodRecordRules.start(listOf(first), startEpochDay = 103, id = "c"),
        )
        // 同一记录在编辑时不算和自己重叠。
        assertEquals(
            PeriodRecordsResult.Success(listOf(first)),
            PeriodRecordRules.edit(listOf(first), first),
        )
        assertTrue(PeriodRecordRules.start(listOf(first), startEpochDay = 108, id = "d") is PeriodRecordsResult.Success)
    }

    @Test
    fun deleteRemovesOnlyRequestedRecord() {
        val first = PeriodRecord(id = "a", startEpochDay = 100, endEpochDay = 103)
        val second = PeriodRecord(id = "b", startEpochDay = 200, endEpochDay = 204)
        val result = PeriodRecordRules.delete(listOf(first, second), "a")

        result as PeriodRecordsResult.Success
        assertEquals(listOf(second), result.records)
        assertEquals(
            PeriodRecordsResult.Failure(PeriodRecordError.NOT_FOUND),
            PeriodRecordRules.delete(result.records, "a"),
        )
    }

    @Test
    fun ongoingPicksLatestOpenRecordWhenDataIsDirty() {
        val older = PeriodRecord(id = "old", startEpochDay = 100)
        val newer = PeriodRecord(id = "new", startEpochDay = 200)
        assertEquals("new", PeriodRecordRules.ongoing(listOf(older, newer))?.id)

        val finished = PeriodRecord(id = "a", startEpochDay = 100, endEpochDay = 102)
        assertNull(PeriodRecordRules.ongoing(listOf(finished)))
    }

    @Test
    fun sortedUsesLatestStartFirst() {
        val records = listOf(
            PeriodRecord(id = "1950", startEpochDay = 10, endEpochDay = 15),
            PeriodRecord(id = "2000", startEpochDay = 20, endEpochDay = 22),
            PeriodRecord(id = "2001", startEpochDay = 20, endEpochDay = 25),
        )
        assertEquals(listOf("2001", "2000", "1950"), PeriodRecordRules.sorted(records).map { it.id })
    }
}
