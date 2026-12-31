package me.rerere.rikkahub.ui.pages.period

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.rikkahub.data.model.PeriodRecord
import me.rerere.rikkahub.data.model.PeriodRecordError
import me.rerere.rikkahub.data.model.PeriodRecordRules
import me.rerere.rikkahub.data.model.PeriodRecordsResult
import me.rerere.rikkahub.ui.components.ai.TablerIcons
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.context.withUiMood
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Composable
fun PeriodTrackerPage(vm: PeriodTrackerVM = koinViewModel()) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val records = vm.records.collectAsStateWithLifecycle().value
    val loading = vm.loading.collectAsStateWithLifecycle().value
    val today = LocalDate.now().toEpochDay()
    val ongoing = PeriodRecordRules.ongoing(records)
    var editing by remember { mutableStateOf<PeriodRecord?>(null) }
    var deleting by remember { mutableStateOf<PeriodRecord?>(null) }

    LaunchedEffect(vm) {
        vm.messages.collect {
            snackbarHostState.showSnackbar(it.withUiMood(it.contains("失败")))
        }
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                navigationIcon = { BackButton() },
                title = { Text("生理期记录") },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "status") {
                PeriodStatusCard(
                    ongoing = ongoing,
                    today = today,
                    loading = loading,
                    onStart = vm::startToday,
                    onFinish = vm::finishToday,
                )
            }
            if (records.isNotEmpty()) {
                item(key = "header") {
                    Text(
                        text = "记录",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 4.dp, top = 12.dp),
                    )
                }
                items(records, key = { it.id }) { record ->
                    PeriodRecordCard(
                        record = record,
                        today = today,
                        onClick = { editing = record },
                        onDelete = { deleting = record },
                    )
                }
            } else if (!loading) {
                item(key = "empty") {
                    Text(
                        text = "还没有记录。点上面的按钮，记下这次开始。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 12.dp),
                    )
                }
            }
        }
    }

    editing?.let { target ->
        EditRecordDialog(
            record = target,
            allRecords = records,
            onDismiss = { editing = null },
            onSave = { updated ->
                vm.updateRecord(updated)
                editing = null
            },
        )
    }
    deleting?.let { target ->
        DeleteRecordDialog(
            onDismiss = { deleting = null },
            onConfirm = {
                vm.deleteRecord(target)
                deleting = null
            },
        )
    }
}

@Composable
private fun PeriodStatusCard(
    ongoing: PeriodRecord?,
    today: Long,
    loading: Boolean,
    onStart: () -> Unit,
    onFinish: () -> Unit,
) {
    val todayYear = LocalDate.ofEpochDay(today).year
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = TablerIcons.CalendarHeart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("生理期", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(14.dp))
            when {
                loading -> {
                    Text("正在读取…", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }

                ongoing != null -> {
                    val days = (today - ongoing.startEpochDay).coerceAtLeast(0L) + 1
                    Text("第 $days 天", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${formatDate(ongoing.startEpochDay, todayYear)}开始",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                else -> {
                    Text("现在没有进行中的记录", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text("开始了就点下面，结束了再点一下。", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { if (ongoing != null) onFinish() else onStart() },
                enabled = !loading,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(if (ongoing != null) "结束了" else "开始了", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "独立保存，不会写进聊天或长期记忆。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun PeriodRecordCard(
    record: PeriodRecord,
    today: Long,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val todayYear = LocalDate.ofEpochDay(today).year
    val start = LocalDate.ofEpochDay(record.startEpochDay)
    val end = record.endEpochDay?.let(LocalDate::ofEpochDay)
    val lastDay = record.endEpochDay ?: today
    val dayCount = ChronoUnit.DAYS.between(start, LocalDate.ofEpochDay(lastDay)).coerceAtLeast(0L) + 1

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${formatDate(record.startEpochDay, todayYear)} — ${end?.let { formatDate(it.toEpochDay(), todayYear) } ?: "现在"}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (record.isOngoing) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "进行中 · 第 $dayCount 天",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            text = "共 $dayCount 天",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            IconButton(onClick = onClick) {
                Icon(
                    imageVector = TablerIcons.Pencil,
                    contentDescription = "修改",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = TablerIcons.Trash,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private enum class DateField { START, END }

@Composable
private fun EditRecordDialog(
    record: PeriodRecord,
    allRecords: List<PeriodRecord>,
    onDismiss: () -> Unit,
    onSave: (PeriodRecord) -> Unit,
) {
    var startEpochDay by remember(record.id) { mutableLongStateOf(record.startEpochDay) }
    var isOngoing by remember(record.id) { mutableStateOf(record.isOngoing) }
    var endEpochDay by remember(record.id) {
        mutableLongStateOf(record.endEpochDay ?: maxOf(record.startEpochDay, LocalDate.now().toEpochDay()))
    }
    var pickerTarget by remember { mutableStateOf<DateField?>(null) }

    val candidate = record.copy(
        startEpochDay = startEpochDay,
        endEpochDay = if (isOngoing) null else endEpochDay,
    )
    val validation = PeriodRecordRules.edit(allRecords, candidate)
    val error = (validation as? PeriodRecordsResult.Failure)?.error

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改记录") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { pickerTarget = DateField.START },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("开始日期", modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                    Text(formatDateWithYear(startEpochDay), fontWeight = FontWeight.SemiBold)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("还在进行中", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "还没结束就保持打开",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = isOngoing,
                        onCheckedChange = { checked ->
                            isOngoing = checked
                            if (!checked) {
                                endEpochDay = maxOf(endEpochDay, startEpochDay, LocalDate.now().toEpochDay())
                            }
                        },
                    )
                }
                if (!isOngoing) {
                    OutlinedButton(
                        onClick = { pickerTarget = DateField.END },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("结束日期", modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                        Text(formatDateWithYear(endEpochDay), fontWeight = FontWeight.SemiBold)
                    }
                }
                if (error != null) {
                    Text(
                        text = errorText(error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(candidate) },
                enabled = error == null,
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )

    val target = pickerTarget
    if (target != null) {
        val initialEpochDay = when (target) {
            DateField.START -> startEpochDay
            DateField.END -> endEpochDay
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = epochDayToPickerMillis(initialEpochDay),
        )
        DatePickerDialog(
            onDismissRequest = { pickerTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = pickerMillisToEpochDay(millis)
                            when (target) {
                                DateField.START -> startEpochDay = picked
                                DateField.END -> endEpochDay = picked
                            }
                        }
                        pickerTarget = null
                    },
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { pickerTarget = null }) {
                    Text("取消")
                }
            },
        ) {
            DatePicker(state = datePickerState, showModeToggle = false)
        }
    }
}

@Composable
private fun DeleteRecordDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除这条记录？") },
        text = { Text("删除后不能恢复。".withUiMood(warning = true)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

private fun errorText(error: PeriodRecordError): String = when (error) {
    PeriodRecordError.NOT_FOUND -> "这条记录已经不在了"
    PeriodRecordError.END_BEFORE_START -> "结束日期不能早于开始日期"
    PeriodRecordError.ONGOING_EXISTS -> "已经有一条进行中的记录了"
    PeriodRecordError.OVERLAP -> "这个日期和另一条记录重叠了"
}

private fun epochDayToPickerMillis(epochDay: Long): Long =
    LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun pickerMillisToEpochDay(millis: Long): Long =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()

private fun formatDate(epochDay: Long, todayYear: Int): String {
    val date = LocalDate.ofEpochDay(epochDay)
    val yearPrefix = if (date.year == todayYear) "" else "${date.year}年"
    return "$yearPrefix${date.monthValue}月${date.dayOfMonth}日"
}

private fun formatDateWithYear(epochDay: Long): String {
    val date = LocalDate.ofEpochDay(epochDay)
    return "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
}
