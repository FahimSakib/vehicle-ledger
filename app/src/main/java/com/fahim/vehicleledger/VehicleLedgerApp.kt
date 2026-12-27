package com.fahim.vehicleledger

import android.app.Application
import com.fahim.vehicleledger.data.LedgerRepository
import com.fahim.vehicleledger.data.PreferencesRepository
import com.fahim.vehicleledger.data.local.LedgerDatabase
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
}

class VehicleLedgerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
