package com.thangkieu.purrlook.work

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.thangkieu.purrlook.data.Stocks
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.data.Transit
import com.thangkieu.purrlook.data.WeatherData
import com.thangkieu.purrlook.widgets.Widgets
import java.util.concurrent.TimeUnit

/** What a refresh fetches, and so which widgets it redraws. A stock refresh leaves the bus and photo widgets alone. */
enum class Kind(val key: String) {
    Stocks("stocks"),
    Buses("buses"),
    Weather("weather"),
    All("all");

    val stocks get() = this == Stocks || this == All
    val buses get() = this == Buses || this == All
    val weather get() = this == Weather || this == All

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: All
    }
}

/** Fetches prices and/or arrivals, then redraws only the widgets that show them. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Refresh.live) return Result.success()
        val kind = Kind.of(inputData.getString(KEY_KIND))
        try {
            if (kind.stocks) runCatching { Stocks.refresh(applicationContext) }
            if (kind.buses) runCatching { Transit.refresh(applicationContext) }
            if (kind.weather) runCatching { WeatherData.refresh(applicationContext) }
        } finally {
            // Clear the spinner on ↻ even when a fetch failed.
            runCatching { Refresh.done(applicationContext, kind) }
        }
        Widgets.redraw(applicationContext, kind)
        return Result.success()
    }

    companion object {
        const val KEY_KIND = "kind"
    }
}

object Refresh {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Off only in the on-device tests, so a live fetch never replaces the sample data they check. */
    @Volatile internal var live = true

    /** A spinner shows on ↻ for at most this long, in case the refresh never ran. */
    const val BUSY_MS = 60_000L

    /**
     * Every 15 minutes, the shortest Android allows. The phone may stretch this when it's saving battery.
     * This one fetches stocks, buses and weather but leaves the photo widgets alone.
     */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES).setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun now(context: Context, kind: Kind) {
        val request = OneTimeWorkRequestBuilder<RefreshWorker>()
            .setConstraints(online)
            .setInputData(workDataOf(RefreshWorker.KEY_KIND to kind.key))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("refresh-now-${kind.key}", ExistingWorkPolicy.REPLACE, request)
    }

    /**
     * A tap on ↻: show the spinner on that kind of widget, then fetch. With no connection the fetch waits
     * for one, so no spinner then: it would spin until the phone is back online.
     */
    suspend fun tap(context: Context, kind: Kind) {
        if (isOnline(context)) busy(context, kind)
        now(context, kind)
    }

    /** Shows the spinner on ↻ of the widgets for [kind]. */
    suspend fun busy(context: Context, kind: Kind) {
        val at = System.currentTimeMillis()
        Store.update(context) { it.copy(refreshing = it.refreshing + kinds(kind).associateWith { at }) }
        Widgets.redraw(context, kind)
    }

    /** Takes the spinner away. */
    suspend fun done(context: Context, kind: Kind) {
        Store.update(context) { it.copy(refreshing = it.refreshing - kinds(kind).toSet()) }
    }

    private fun kinds(kind: Kind) = when (kind) {
        Kind.All -> listOf(Kind.Stocks.key, Kind.Buses.key, Kind.Weather.key)
        else -> listOf(kind.key)
    }

    private fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
