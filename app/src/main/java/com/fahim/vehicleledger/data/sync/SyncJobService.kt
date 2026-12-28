package com.fahim.vehicleledger.data.sync

import android.app.job.JobParameters
import android.app.job.JobService
import com.fahim.vehicleledger.VehicleLedgerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * One-shot JobService scheduled strictly when dirty rows exist offline.
 * Wakes once network returns, pushes pending edits, pulls delta, then sleeps.
 */
class SyncJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val container = (application as VehicleLedgerApp).container
        runningJob = serviceScope.launch {
            var reschedule = false
            try {
                val prefs = container.preferencesRepository.getSyncPrefsOnce()
                val pending = container.ledgerRepository.getPendingSyncCountOnce()
                if (!prefs.isSignedIn || prefs.sessionExpired || prefs.pendingMergeCheck || pending == 0) {
                    reschedule = false
                } else {
                    val result = container.syncEngine.syncNow()
                    reschedule = result is SyncResult.Offline || result is SyncResult.Error
                }
            } catch (_: Exception) {
                reschedule = true
            } finally {
                jobFinished(params, reschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        runningJob?.cancel()
        return true
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
