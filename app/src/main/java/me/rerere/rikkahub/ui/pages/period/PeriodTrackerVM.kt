package me.rerere.rikkahub.ui.pages.period

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.model.PeriodRecord
import me.rerere.rikkahub.data.model.PeriodRecordError
import me.rerere.rikkahub.data.model.PeriodRecordsResult
import me.rerere.rikkahub.data.repository.PeriodRecordRepository
import java.time.LocalDate

class PeriodTrackerVM(
    private val repository: PeriodRecordRepository,
) : ViewModel() {
    val records = repository.records

    private val _loading = MutableStateFlow(true)
    val loading = _loading.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    init {
        viewModelScope.launch {
            runCatching { repository.refresh() }
                .onFailure {
                    Log.e(TAG, "Failed to load period records", it)
                    _messages.trySend("读取记录失败")
                }
            _loading.value = false
        }
    }

    fun startToday() = mutate("已记录：今天开始") {
        repository.start(LocalDate.now().toEpochDay())
    }

    fun finishToday() = mutate("已记录：今天结束") {
        repository.finish(LocalDate.now().toEpochDay())
    }

    fun updateRecord(record: PeriodRecord) = mutate("已保存") {
        repository.update(record)
    }

    fun deleteRecord(record: PeriodRecord) = mutate("已删除") {
        repository.delete(record.id)
    }

    private fun mutate(successMessage: String, block: suspend () -> PeriodRecordsResult) {
        viewModelScope.launch {
            val result = runCatching { block() }.getOrElse { error ->
                Log.e(TAG, "Failed to save period records", error)
                _messages.send("保存失败，请再试一次")
                return@launch
            }
            when (result) {
                is PeriodRecordsResult.Success -> _messages.send(successMessage)
                is PeriodRecordsResult.Failure -> _messages.send(messageFor(result.error))
            }
        }
    }

    private fun messageFor(error: PeriodRecordError): String = when (error) {
        PeriodRecordError.NOT_FOUND -> "这条记录已经不在了"
        PeriodRecordError.END_BEFORE_START -> "结束日期不能早于开始日期"
        PeriodRecordError.ONGOING_EXISTS -> "已经有一条进行中的记录了"
        PeriodRecordError.OVERLAP -> "日期和另一条记录重叠了"
    }

    companion object {
        private const val TAG = "PeriodTrackerVM"
    }
}
