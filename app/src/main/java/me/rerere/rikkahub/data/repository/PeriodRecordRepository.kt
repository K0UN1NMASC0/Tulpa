package me.rerere.rikkahub.data.repository

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.rerere.rikkahub.data.model.PeriodRecord
import me.rerere.rikkahub.data.model.PeriodRecordFile
import me.rerere.rikkahub.data.model.PeriodRecordRules
import me.rerere.rikkahub.data.model.PeriodRecordsResult
import java.io.File
import java.util.UUID

private const val TAG = "PeriodRecordRepository"

/**
 * 生理期记录独立存在 filesDir/period_records.json，不写聊天数据库、不写长期记忆。
 * 文件写入走临时文件 + rename，避免写到一半损坏原记录。
 */
class PeriodRecordRepository(context: Context) {
    companion object {
        const val FILE_NAME = "period_records.json"
    }

    private val file = File(context.applicationContext.filesDir, FILE_NAME)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }
    private val mutex = Mutex()
    private var loaded = false

    private val _records = MutableStateFlow<List<PeriodRecord>>(emptyList())
    val records: StateFlow<List<PeriodRecord>> = _records.asStateFlow()

    suspend fun refresh() = withContext(Dispatchers.IO) {
        mutex.withLock {
            _records.value = readFile()
            loaded = true
        }
    }

    suspend fun start(startEpochDay: Long, id: String = UUID.randomUUID().toString()): PeriodRecordsResult =
        mutate { PeriodRecordRules.start(it, startEpochDay, id) }

    suspend fun finish(endEpochDay: Long): PeriodRecordsResult =
        mutate { PeriodRecordRules.finish(it, endEpochDay) }

    suspend fun update(record: PeriodRecord): PeriodRecordsResult =
        mutate { PeriodRecordRules.edit(it, record) }

    suspend fun delete(id: String): PeriodRecordsResult =
        mutate { PeriodRecordRules.delete(it, id) }

    private suspend fun mutate(
        transform: (List<PeriodRecord>) -> PeriodRecordsResult,
    ): PeriodRecordsResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            val result = transform(_records.value)
            if (result is PeriodRecordsResult.Success) {
                writeFile(result.records)
                _records.value = result.records
            }
            result
        }
    }

    private fun ensureLoadedLocked() {
        if (!loaded) {
            _records.value = readFile()
            loaded = true
        }
    }

    private fun readFile(): List<PeriodRecord> {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<PeriodRecordFile>(file.readText()).records
        }.onFailure {
            Log.e(TAG, "Failed to read $FILE_NAME", it)
        }.getOrNull()?.let(PeriodRecordRules::sorted) ?: emptyList()
    }

    private fun writeFile(records: List<PeriodRecord>) {
        file.parentFile?.mkdirs()
        val payload = json.encodeToString(PeriodRecordFile(records = records))
        val tempFile = File(file.parentFile, "$FILE_NAME.tmp")
        tempFile.writeText(payload)
        if (!tempFile.renameTo(file)) {
            file.writeText(payload)
            tempFile.delete()
        }
    }
}
