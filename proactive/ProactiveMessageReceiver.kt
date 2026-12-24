package me.rerere.rikkahub.data.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

class ProactiveMessageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "ProactiveMessageReceiver triggered, action=${intent.action}")
        when (intent.action) {
            ACTION_PROACTIVE_MESSAGE -> enqueueNow(context, force = false)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                if (prefs.getBoolean(KEY_ENABLED, false)) {
                    val settings = context.getSharedPreferences("proactive_settings", Context.MODE_PRIVATE)
                    val interval = settings.getInt("proactive_interval", 180)
                    schedule(context, interval, interval)
                }
            }
        }
    }

    companion object {
        const val TAG = "ProactiveReceiver"
        const val ACTION_PROACTIVE_MESSAGE = "me.rerere.rikkahub.PROACTIVE_MESSAGE"
        const val PREFS_NAME = "proactive_prefs"
        const val KEY_ENABLED = "enabled"
        const val KEY_MIN_INTERVAL = "min_interval"
        const val KEY_MAX_INTERVAL = "max_interval"
        private const val UNIQUE_PERIODIC = "proactive_periodic"
        private const val UNIQUE_NOW = "proactive_now"
        private const val WORK_TAG = "proactive"
        private const val REQUEST_CODE = 10001
        private const val MIN_INTERVAL_MINUTES = 15

        fun schedule(context: Context, minMinutes: Int, maxMinutes: Int) {
            val enabled = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false)
            cancelLegacyAlarm(context)
            if (!enabled) {
                WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_PERIODIC)
                Log.d(TAG, "Proactive messaging disabled; periodic work not scheduled")
                return
            }
            // WorkManager 最短周期为 15 分钟；真正的发送间隔由 Worker 内的
            // ProactiveScheduler 按「基础间隔 / 回复节奏」决定，这里只负责定期检查到期事件。
            val interval = MIN_INTERVAL_MINUTES.toLong()
            val request = PeriodicWorkRequestBuilder<ProactiveMessageWorker>(interval, TimeUnit.MINUTES)
                .setInitialDelay(interval, TimeUnit.MINUTES)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .addTag(WORK_TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putInt(KEY_MIN_INTERVAL, minMinutes)
                .putInt(KEY_MAX_INTERVAL, maxMinutes)
                .apply()
            Log.d(TAG, "Scheduled periodic proactive check every $interval minutes (base interval=${minMinutes}m)")
        }

        fun enqueueNow(context: Context, force: Boolean) {
            val request = OneTimeWorkRequestBuilder<ProactiveMessageWorker>()
                .setInputData(workDataOf("force" to force))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .addTag(WORK_TAG)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NOW, ExistingWorkPolicy.REPLACE, request)
            Log.d(TAG, "Enqueued one-time proactive worker (force=$force)")
        }

        fun cancel(context: Context) {
            cancelLegacyAlarm(context)
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_PERIODIC)
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NOW)
            WorkManager.getInstance(context).cancelAllWorkByTag(WORK_TAG)
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, false)
                .apply()
            val store = ProactiveStateStore(context)
            val state = store.load()
            store.save(state.copy(runningLeaseUntil = 0L))
            Log.d(TAG, "Cancelled proactive work")
        }

        /** 只取消排队中的一次性巡检任务（普通回复成功时调用），不影响周期任务。 */
        fun cancelNow(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NOW)
        }

        private fun cancelLegacyAlarm(context: Context) {
            try {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val intent = Intent(context, ProactiveMessageReceiver::class.java).apply {
                    action = ACTION_PROACTIVE_MESSAGE
                }
                val pending = PendingIntent.getBroadcast(
                    context,
                    REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
                )
                pending?.let { alarmManager.cancel(it) }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to cancel legacy alarm: ${e.message}")
            }
        }
    }
}
