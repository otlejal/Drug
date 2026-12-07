package com.example.hellocompose.triggers

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Периодическая проверка событий раз в 15 минут (минимум WorkManager). */
object TriggerScheduler {

    private const val PERIODIC_WORK = "event-trigger-check"
    private const val NOW_WORK = "event-trigger-now"

    fun sync(context: Context, enabled: Boolean) {
        if (enabled) ensure(context) else cancel(context)
    }

    fun ensure(context: Context) {
        val request = PeriodicWorkRequestBuilder<TriggerWorker>(15, TimeUnit.MINUTES)
            .setInitialDelay(1, TimeUnit.MINUTES)
            .addTag(PERIODIC_WORK)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun runNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<TriggerWorker>()
            .setInputData(
                Data.Builder().putBoolean(TriggerWorker.KEY_FORCE, true).build()
            )
            .addTag(NOW_WORK)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            NOW_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK)
    }
}
