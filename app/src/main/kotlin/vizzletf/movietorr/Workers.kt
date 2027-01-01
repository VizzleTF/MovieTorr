package vizzletf.movietorr

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Looks for what is waited for, twice a day. */
class CheckWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        if ((applicationContext as MovieTorr).watcher.check()) Result.success() else Result.retry()

    companion object {
        fun schedule(context: Context, isNeeded: Boolean) = repeat(context, CheckWorker::class.java, 12 * 60, isNeeded)
    }
}

/** Sends what waits for TorrServer. Nothing tells when the phone is back in the home network, so it asks often. */
class SendWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        try {
            (applicationContext as MovieTorr).sender.flush()
        } catch (_: IOException) {
            // the next run tries again
        }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context, isNeeded: Boolean) = repeat(context, SendWorker::class.java, 15, isNeeded)
    }
}

private fun repeat(context: Context, worker: Class<out ListenableWorker>, minutes: Long, isNeeded: Boolean) {
    val manager = WorkManager.getInstance(context)
    if (!isNeeded) {
        manager.cancelUniqueWork(worker.simpleName)
        return
    }
    val request = PeriodicWorkRequest.Builder(worker, minutes, TimeUnit.MINUTES)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    manager.enqueueUniquePeriodicWork(worker.simpleName, ExistingPeriodicWorkPolicy.KEEP, request)
}
