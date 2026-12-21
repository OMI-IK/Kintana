package com.omik.myapplication.data.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.omik.myapplication.data.network.NetworkAccessPolicy
import java.util.concurrent.TimeUnit

/**
 * Vérifie en arrière-plan (toutes les 15 heures) si une nouvelle version est
 * publiée sur GitHub, et notifie l'utilisateur. Ne télécharge rien tout seul.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // Le worker peut tourner sur réseau mobile : ne rien faire si l'utilisateur
        // n'a autorisé que le Wi-Fi (la prochaine exécution réessaiera).
        val networkPolicy = NetworkAccessPolicy(applicationContext)
        if (!networkPolicy.hasAllowedNetwork()) return Result.success()
        val checker = UpdateChecker(applicationContext, networkPolicy)
        val info = (checker.check() as? UpdateCheckOutcome.Available)?.info
            ?: return Result.success()
        if (checker.shouldNotify(info)) {
            UpdateNotifier.notify(applicationContext, info)
            checker.markNotified(info)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "kintana_update_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(15, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
