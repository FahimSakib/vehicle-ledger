package com.fahim.vehicleledger

import android.app.Application
import com.fahim.vehicleledger.data.LedgerRepository
import com.fahim.vehicleledger.data.PreferencesRepository
import com.fahim.vehicleledger.data.backup.BackupManager
import com.fahim.vehicleledger.data.local.LedgerDatabase
import com.fahim.vehicleledger.data.sync.NeonAuthClient
import com.fahim.vehicleledger.data.sync.SyncEngine
import com.fahim.vehicleledger.data.update.UpdateChecker

class AppContainer(application: Application) {
    private val database: LedgerDatabase by lazy {
        LedgerDatabase.getInstance(application)
    }
    val ledgerRepository: LedgerRepository by lazy {
        LedgerRepository(database.ledgerDao())
    }
    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepository(application)
    }
    val updateChecker: UpdateChecker by lazy {
        UpdateChecker(application)
    }
    val backupManager: BackupManager by lazy {
        BackupManager(application, database)
    }
    val authClient: NeonAuthClient by lazy {
        NeonAuthClient()
    }
    val syncEngine: SyncEngine by lazy {
        SyncEngine(
            context = application,
            database = database,
            prefsRepo = preferencesRepository,
            authClient = authClient
        )
    }
}

class VehicleLedgerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
