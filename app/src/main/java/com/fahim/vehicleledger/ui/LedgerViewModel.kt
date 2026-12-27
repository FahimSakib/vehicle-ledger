package com.fahim.vehicleledger.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fahim.vehicleledger.data.AppLanguage
import com.fahim.vehicleledger.data.LedgerRepository
import com.fahim.vehicleledger.data.PreferencesRepository
import com.fahim.vehicleledger.data.backup.BackupManager
import com.fahim.vehicleledger.data.backup.ParsedBackup
import com.fahim.vehicleledger.data.local.DailyEntryEntity
import com.fahim.vehicleledger.data.local.VehicleSummaryRow
import com.fahim.vehicleledger.data.update.ReleaseInfo
import com.fahim.vehicleledger.data.update.UpdateChecker
import com.fahim.vehicleledger.data.update.UpdateState
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

sealed interface BackupStatus {
    data object Idle : BackupStatus
    data object Busy : BackupStatus
    data object Saved : BackupStatus
    data object Restored : BackupStatus
    data class Error(val message: String) : BackupStatus
}

class LedgerViewModel(
    private val ledgerRepo: LedgerRepository,
    private val prefsRepo: PreferencesRepository,
    private val updateChecker: UpdateChecker,
    private val backupManager: BackupManager
) : ViewModel() {

    private val _backupStatus = MutableStateFlow<BackupStatus>(BackupStatus.Idle)
    val backupStatus: StateFlow<BackupStatus> = _backupStatus.asStateFlow()

    private val _pendingImport = MutableStateFlow<ParsedBackup?>(null)
    val pendingImport: StateFlow<ParsedBackup?> = _pendingImport.asStateFlow()

    fun suggestedBackupFileName(): String = backupManager.suggestedFileName()

    fun exportBackupToUri(uri: Uri) {
        _backupStatus.value = BackupStatus.Busy
        viewModelScope.launch {
            try {
                flushAllPendingSavesNow()
                backupManager.writeBackupToUri(uri, language.value.code)
                _backupStatus.value = BackupStatus.Saved
            } catch (e: Exception) {
                _backupStatus.value = BackupStatus.Error(e.localizedMessage ?: "Export error")
            }
        }
    }

    fun shareBackup() {
        _backupStatus.value = BackupStatus.Busy
        viewModelScope.launch {
            try {
                flushAllPendingSavesNow()
                backupManager.shareBackup(language.value.code)
                _backupStatus.value = BackupStatus.Idle
            } catch (e: Exception) {
                _backupStatus.value = BackupStatus.Error(e.localizedMessage ?: "Share error")
            }
        }
    }

    fun prepareImportFromUri(uri: Uri) {
        _backupStatus.value = BackupStatus.Busy
        viewModelScope.launch {
            try {
                val parsed = backupManager.parseBackupFromUri(uri)
                _pendingImport.value = parsed
                _backupStatus.value = BackupStatus.Idle
            } catch (e: Exception) {
                _backupStatus.value = BackupStatus.Error(e.localizedMessage ?: "Invalid backup file")
            }
        }
    }

    fun confirmImport(replaceAll: Boolean) {
        val backup = _pendingImport.value ?: return
        _pendingImport.value = null
        _backupStatus.value = BackupStatus.Busy
        viewModelScope.launch {
            try {
                flushAllPendingSavesNow()
                backupManager.restoreBackup(backup, replaceAll = replaceAll)
                backup.languageCode?.let { code ->
                    prefsRepo.setLanguage(AppLanguage.fromCode(code))
                }
                _backupStatus.value = BackupStatus.Restored
            } catch (e: Exception) {
                _backupStatus.value = BackupStatus.Error(e.localizedMessage ?: "Import error")
            }
        }
    }

    fun cancelImport() {
        _pendingImport.value = null
    }

    fun clearBackupStatus() {
        _backupStatus.value = BackupStatus.Idle
    }

    private suspend fun flushAllPendingSavesNow() {
        val snapshot = pendingValues.values.toList()
        if (snapshot.isEmpty()) return
        pendingJobs.values.forEach { it.cancel() }
        pendingJobs.clear()
        pendingValues.clear()
        for (item in snapshot) {
            ledgerRepo.saveDailyEntry(item.vehicleId, item.dateEpochDay, item.cost, item.income)
        }
    }

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    fun checkForUpdate() {
        if (_updateState.value is UpdateState.Checking || _updateState.value is UpdateState.Downloading) return
        _updateState.value = UpdateState.Checking
        viewModelScope.launch {
            _updateState.value = updateChecker.checkForUpdate()
        }
    }

    fun downloadAndInstallUpdate(release: ReleaseInfo) {
        if (_updateState.value is UpdateState.Downloading) return
        _updateState.value = UpdateState.Downloading(release, 0f)
        viewModelScope.launch {
            try {
                val apkFile = updateChecker.downloadApk(release) { progress ->
                    _updateState.value = UpdateState.Downloading(release, progress)
                }
                if (updateChecker.canInstallPackages()) {
                    _updateState.value = UpdateState.ReadyToInstall(release, apkFile)
                    updateChecker.launchInstaller(apkFile)
                } else {
                    _updateState.value = UpdateState.PermissionRequired(release, apkFile)
                }
            } catch (e: Exception) {
                _updateState.value = UpdateState.Error(e.localizedMessage ?: "Download failed")
            }
        }
    }

    fun openInstallPermissionSettings() {
        updateChecker.openInstallPermissionSettings()
    }

    fun retryLaunchInstallerIfPermitted() {
        val state = _updateState.value
        if (state is UpdateState.PermissionRequired && updateChecker.canInstallPackages()) {
            _updateState.value = UpdateState.ReadyToInstall(state.release, state.apkFile)
            updateChecker.launchInstaller(state.apkFile)
        }
    }

    fun launchReadyInstaller() {
        val state = _updateState.value
        if (state is UpdateState.ReadyToInstall) {
            if (updateChecker.canInstallPackages()) {
                updateChecker.launchInstaller(state.apkFile)
            } else {
                _updateState.value = UpdateState.PermissionRequired(state.release, state.apkFile)
            }
        }
    }

    fun resetUpdateState() {
        if (_updateState.value !is UpdateState.Downloading) {
            _updateState.value = UpdateState.Idle
        }
    }

    val language: StateFlow<AppLanguage> = prefsRepo.languageFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppLanguage.EN)

    val activeVehicles: StateFlow<List<VehicleSummaryRow>> = ledgerRepo.observeActiveVehicles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val archivedVehicles: StateFlow<List<VehicleSummaryRow>> = ledgerRepo.observeArchivedVehicles()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val archivedCount: StateFlow<Int> = ledgerRepo.observeArchivedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    // Pending debounced cell writes: key = Pair(vehicleId, dateEpochDay), value = Pair(cost, income)
    private data class PendingEntry(val vehicleId: Long, val dateEpochDay: Long, val cost: Long, val income: Long)

    private val pendingJobs = ConcurrentHashMap<Pair<Long, Long>, Job>()
    private val pendingValues = ConcurrentHashMap<Pair<Long, Long>, PendingEntry>()

    fun refreshToday() {
        val now = LocalDate.now()
        if (_today.value != now) {
            _today.value = now
        }
    }

    fun toggleLanguage() {
        val next = if (language.value == AppLanguage.EN) AppLanguage.BN else AppLanguage.EN
        viewModelScope.launch {
            prefsRepo.setLanguage(next)
        }
    }

    fun observeVehicleSummary(vehicleId: Long): Flow<VehicleSummaryRow?> =
        ledgerRepo.observeVehicleSummary(vehicleId)

    fun observeEntries(vehicleId: Long): Flow<List<DailyEntryEntity>> =
        ledgerRepo.observeEntries(vehicleId)

    fun addVehicle(
        name: String,
        tokenNumber: String,
        note: String,
        openingCost: Long,
        openingIncome: Long
    ) {
        viewModelScope.launch {
            ledgerRepo.addVehicle(
                name = name,
                tokenNumber = tokenNumber,
                note = note,
                openingCost = openingCost,
                openingIncome = openingIncome,
                startDate = _today.value
            )
        }
    }

    fun updateVehicle(
        id: Long,
        name: String,
        tokenNumber: String,
        note: String,
        openingCost: Long,
        openingIncome: Long
    ) {
        viewModelScope.launch {
            ledgerRepo.updateVehicle(
                id = id,
                name = name,
                tokenNumber = tokenNumber,
                note = note,
                openingCost = openingCost,
                openingIncome = openingIncome
            )
        }
    }

    fun archiveVehicle(id: Long) {
        viewModelScope.launch {
            flushVehicleSaves(id)
            ledgerRepo.archiveVehicle(id)
        }
    }

    fun restoreVehicle(id: Long) {
        viewModelScope.launch {
            ledgerRepo.restoreVehicle(id)
        }
    }

    fun deleteVehiclePermanently(id: Long) {
        viewModelScope.launch {
            cancelVehiclePending(id)
            ledgerRepo.deleteVehiclePermanently(id)
        }
    }

    fun scheduleSaveCost(vehicleId: Long, dateEpochDay: Long, cost: Long, fallbackIncome: Long) {
        val key = vehicleId to dateEpochDay
        val income = pendingValues[key]?.income ?: fallbackIncome
        scheduleSaveEntry(vehicleId, dateEpochDay, cost, income)
    }

    fun scheduleSaveIncome(vehicleId: Long, dateEpochDay: Long, income: Long, fallbackCost: Long) {
        val key = vehicleId to dateEpochDay
        val cost = pendingValues[key]?.cost ?: fallbackCost
        scheduleSaveEntry(vehicleId, dateEpochDay, cost, income)
    }

    private fun scheduleSaveEntry(vehicleId: Long, dateEpochDay: Long, cost: Long, income: Long) {
        val key = vehicleId to dateEpochDay
        val entry = PendingEntry(vehicleId, dateEpochDay, cost, income)
        pendingValues[key] = entry
        pendingJobs[key]?.cancel()
        pendingJobs[key] = viewModelScope.launch {
            delay(280L)
            val latest = pendingValues.remove(key) ?: return@launch
            pendingJobs.remove(key)
            ledgerRepo.saveDailyEntry(latest.vehicleId, latest.dateEpochDay, latest.cost, latest.income)
        }
    }

    fun flushEntryNow(vehicleId: Long, dateEpochDay: Long) {
        val key = vehicleId to dateEpochDay
        pendingJobs.remove(key)?.cancel()
        val pending = pendingValues.remove(key) ?: return
        viewModelScope.launch {
            withContext(NonCancellable) {
                ledgerRepo.saveDailyEntry(pending.vehicleId, pending.dateEpochDay, pending.cost, pending.income)
            }
        }
    }

    fun flushAllPendingSaves() {
        val snapshot = pendingValues.values.toList()
        if (snapshot.isEmpty()) return
        pendingJobs.values.forEach { it.cancel() }
        pendingJobs.clear()
        pendingValues.clear()
        viewModelScope.launch {
            withContext(NonCancellable) {
                for (item in snapshot) {
                    ledgerRepo.saveDailyEntry(item.vehicleId, item.dateEpochDay, item.cost, item.income)
                }
            }
        }
    }

    private suspend fun flushVehicleSaves(vehicleId: Long) {
        val matchingKeys = pendingValues.keys.filter { it.first == vehicleId }
        for (key in matchingKeys) {
            pendingJobs.remove(key)?.cancel()
            val pending = pendingValues.remove(key) ?: continue
            ledgerRepo.saveDailyEntry(pending.vehicleId, pending.dateEpochDay, pending.cost, pending.income)
        }
    }

    private fun cancelVehiclePending(vehicleId: Long) {
        val matchingKeys = pendingJobs.keys.filter { it.first == vehicleId }
        for (key in matchingKeys) {
            pendingJobs.remove(key)?.cancel()
            pendingValues.remove(key)
        }
    }

    class Factory(
        private val ledgerRepo: LedgerRepository,
        private val prefsRepo: PreferencesRepository,
        private val updateChecker: UpdateChecker,
        private val backupManager: BackupManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LedgerViewModel(ledgerRepo, prefsRepo, updateChecker, backupManager) as T
        }
    }
}
