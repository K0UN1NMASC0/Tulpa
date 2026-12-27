package me.rerere.rikkahub.data.model

import kotlinx.serialization.Serializable

/** 一条独立的生理期记录。日期用 epoch day 存，避免时区和夏令时影响。 */
@Serializable
data class PeriodRecord(
    val id: String,
    val startEpochDay: Long,
    val endEpochDay: Long? = null,
) {
    val isOngoing: Boolean get() = endEpochDay == null
}

@Serializable
data class PeriodRecordFile(
    val version: Int = 1,
    val records: List<PeriodRecord> = emptyList(),
)

enum class PeriodRecordError {
    NOT_FOUND,
    END_BEFORE_START,
    ONGOING_EXISTS,
    OVERLAP,
}

sealed interface PeriodRecordsResult {
    data class Success(val records: List<PeriodRecord>) : PeriodRecordsResult
    data class Failure(val error: PeriodRecordError) : PeriodRecordsResult
}

/** 生理期记录的纯规则：不依赖 Android，可单测。 */
object PeriodRecordRules {
    fun sorted(records: List<PeriodRecord>): List<PeriodRecord> =
        records.sortedWith(
            compareByDescending<PeriodRecord> { it.startEpochDay }
                .thenByDescending { it.endEpochDay ?: Long.MAX_VALUE }
        )

    /** 当前进行中的记录（同一时间最多应只有一条，取开始日期最新的那条兜底）。 */
    fun ongoing(records: List<PeriodRecord>): PeriodRecord? =
        records.filter { it.endEpochDay == null }.maxByOrNull { it.startEpochDay }

    fun start(records: List<PeriodRecord>, startEpochDay: Long, id: String): PeriodRecordsResult {
        if (ongoing(records) != null) return PeriodRecordsResult.Failure(PeriodRecordError.ONGOING_EXISTS)
        val next = records + PeriodRecord(id = id, startEpochDay = startEpochDay)
        if (hasOverlap(next)) return PeriodRecordsResult.Failure(PeriodRecordError.OVERLAP)
        return PeriodRecordsResult.Success(sorted(next))
    }

    fun finish(records: List<PeriodRecord>, endEpochDay: Long): PeriodRecordsResult {
        val active = ongoing(records) ?: return PeriodRecordsResult.Failure(PeriodRecordError.NOT_FOUND)
        if (endEpochDay < active.startEpochDay) {
            return PeriodRecordsResult.Failure(PeriodRecordError.END_BEFORE_START)
        }
        val next = records.map { record ->
            if (record.id == active.id) record.copy(endEpochDay = endEpochDay) else record
        }
        if (hasOverlap(next)) return PeriodRecordsResult.Failure(PeriodRecordError.OVERLAP)
        return PeriodRecordsResult.Success(sorted(next))
    }

    /** 修改一条已有记录；可以把已结束的记录重新设为进行中（前提是没有别的进行中记录）。 */
    fun edit(records: List<PeriodRecord>, updated: PeriodRecord): PeriodRecordsResult {
        if (records.none { it.id == updated.id }) {
            return PeriodRecordsResult.Failure(PeriodRecordError.NOT_FOUND)
        }
        if (updated.endEpochDay != null && updated.endEpochDay < updated.startEpochDay) {
            return PeriodRecordsResult.Failure(PeriodRecordError.END_BEFORE_START)
        }
        val next = records.map { record -> if (record.id == updated.id) updated else record }
        if (next.count { it.endEpochDay == null } > 1) {
            return PeriodRecordsResult.Failure(PeriodRecordError.ONGOING_EXISTS)
        }
        if (hasOverlap(next)) return PeriodRecordsResult.Failure(PeriodRecordError.OVERLAP)
        return PeriodRecordsResult.Success(sorted(next))
    }

    fun delete(records: List<PeriodRecord>, id: String): PeriodRecordsResult {
        if (records.none { it.id == id }) {
            return PeriodRecordsResult.Failure(PeriodRecordError.NOT_FOUND)
        }
        return PeriodRecordsResult.Success(sorted(records.filterNot { it.id == id }))
    }

    private fun hasOverlap(records: List<PeriodRecord>): Boolean {
        val ordered = records.sortedBy { it.startEpochDay }
        for (index in 1 until ordered.size) {
            val previous = ordered[index - 1]
            val previousEnd = previous.endEpochDay ?: Long.MAX_VALUE
            if (ordered[index].startEpochDay <= previousEnd) return true
        }
        return false
    }
}
