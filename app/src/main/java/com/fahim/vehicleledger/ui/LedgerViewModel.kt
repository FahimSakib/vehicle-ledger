package com.fahim.vehicleledger.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fahim.vehicleledger.data.AppLanguage
import com.fahim.vehicleledger.data.LedgerRepository
import com.fahim.vehicleledger.data.PreferencesRepository
import com.fahim.vehicleledger.data.SyncSessionPrefs
import com.fahim.vehicleledger.data.ThemeMode
import com.fahim.vehicleledger.data.backup.BackupManager
import com.fahim.vehicleledger.data.backup.ParsedBackup
import com.fahim.vehicleledger.data.local.DailyEntryEntity
import com.fahim.vehicleledger.data.local.VehicleSummaryRow
import com.fahim.vehicleledger.data.sync.AuthResult
import com.fahim.vehicleledger.data.sync.CloudCheckResult
import com.fahim.vehicleledger.data.sync.NeonAuthClient
import com.fahim.vehicleledger.data.sync.SimpleAuthResult
import com.fahim.vehicleledger.data.sync.SyncEngine
import com.fahim.vehicleledger.data.sync.SyncResult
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

sealed interface SyncUiState {
    data object Idle : SyncUiState
    data object Syncing : SyncUiState
    data class Synced(val syncedAtMillis: Long) : SyncUiState
    data class Offline(val pendingCount: Int) : SyncUiState
    data class SessionExpired(val pendingCount: Int) : SyncUiState
    data class Error(val message: String, val pendingCount: Int) : SyncUiState
}

enum class AuthMode {
    SIGN_IN,
    SIGN_UP,
    VERIFY_OTP,
    FORGOT_REQUEST,
    FORGOT_RESET
}

data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val email: String = "",
    val busy: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

sealed interface LogoutDialogState {
    data object Hidden : LogoutDialogState
    data object SyncingBeforeLogout : LogoutDialogState
    data object ReadySynced : LogoutDialogState
    data class FailedUnsynced(val pendingCount: Int, val message: String? = null) : LogoutDialogState
}

class LedgerViewModel(
    private val appContext: Context,
    private val ledgerRepo: LedgerRepository,
    private val prefsRepo: PreferencesRepository,
    private val updateChecker: UpdateChecker,
    private val backupManager: BackupManager,
    private val authClient: NeonAuthClient,
    private val syncEngine: SyncEngine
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
                onLocalDataChanged()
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

    // ---- Cloud Sync & Auth state ----
    val themeMode: StateFlow<ThemeMode> = prefsRepo.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            prefsRepo.setThemeMode(mode)
        }
    }

    val syncPrefs: StateFlow<SyncSessionPrefs?> = prefsRepo.syncPrefsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val pendingSyncCount: StateFlow<Int> = ledgerRepo.observePendingSyncCount()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentlyOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val wasOffline = !_isOnline.value
            _isOnline.value = true
            if (wasOffline) {
                triggerSyncNow()
            }
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentlyOnline()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val wasOffline = !_isOnline.value
            _isOnline.value = validated
            if (wasOffline && validated) {
                triggerSyncNow()
            }
        }
    }

    init {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        }
    }

    override fun onCleared() {
        runCatching {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        }
        super.onCleared()
    }

    private fun checkCurrentlyOnline(): Boolean {
        val cm = connectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private val _syncUiState = MutableStateFlow<SyncUiState>(SyncUiState.Idle)
    val syncUiState: StateFlow<SyncUiState> = _syncUiState.asStateFlow()

    private val _authUiState = MutableStateFlow(AuthUiState())
    val authUiState: StateFlow<AuthUiState> = _authUiState.asStateFlow()

    private val _showMergeDialog = MutableStateFlow(false)
    val showMergeDialog: StateFlow<Boolean> = _showMergeDialog.asStateFlow()

    private val _logoutDialogState = MutableStateFlow<LogoutDialogState>(LogoutDialogState.Hidden)
    val logoutDialogState: StateFlow<LogoutDialogState> = _logoutDialogState.asStateFlow()

    private val _authCompletedEvent = MutableStateFlow(false)
    val authCompletedEvent: StateFlow<Boolean> = _authCompletedEvent.asStateFlow()

    private var debouncedSyncJob: Job? = null

    fun consumeAuthCompletedEvent() {
        _authCompletedEvent.value = false
    }

    fun setAuthMode(mode: AuthMode, prefillEmail: String? = null) {
        _authUiState.value = AuthUiState(
            mode = mode,
            email = prefillEmail ?: _authUiState.value.email,
            busy = false,
            errorMessage = null,
            infoMessage = null
        )
    }

    fun prepareAuthForSessionExpiry() {
        val email = syncPrefs.value?.email.orEmpty()
        setAuthMode(AuthMode.SIGN_IN, prefillEmail = email)
    }

    fun continueOffline(dontShowAgain: Boolean) {
        viewModelScope.launch {
            prefsRepo.setOfflineSkipped(dontShowAgain)
            _authCompletedEvent.value = true
        }
    }

    fun signIn(email: String, password: String) {
        _authUiState.value = _authUiState.value.copy(
            email = email,
            busy = true,
            errorMessage = null,
            infoMessage = null
        )
        viewModelScope.launch {
            when (val res = authClient.signIn(email, password)) {
                is AuthResult.SignedIn -> handleSignedIn(res)
                is AuthResult.NeedsVerification -> {
                    authClient.resendVerificationOtp(res.email)
                    _authUiState.value = AuthUiState(
                        mode = AuthMode.VERIFY_OTP,
                        email = res.email,
                        infoMessage = if (language.value == AppLanguage.BN) {
                            "আপনার ইমেইলে ভেরিফিকেশন কোড পাঠানো হয়েছে।"
                        } else {
                            "Verification code sent to your email."
                        }
                    )
                }
                is AuthResult.Offline -> {
                    _authUiState.value = _authUiState.value.copy(
                        busy = false,
                        errorMessage = if (language.value == AppLanguage.BN) {
                            "ইন্টারনেট নেই। অনলাইনে এসে আবার চেষ্টা করুন।"
                        } else {
                            "No internet connection. Try again when online."
                        }
                    )
                }
                is AuthResult.Error -> {
                    _authUiState.value = _authUiState.value.copy(
                        busy = false,
                        errorMessage = res.message
                    )
                }
                is AuthResult.OtpVerified -> {
                    _authUiState.value = _authUiState.value.copy(busy = false)
                }
            }
        }
    }

    fun signUp(email: String, password: String) {
        _authUiState.value = _authUiState.value.copy(
            email = email,
            busy = true,
            errorMessage = null,
            infoMessage = null
        )
        viewModelScope.launch {
            when (val res = authClient.signUp(email, password)) {
                is AuthResult.SignedIn -> handleSignedIn(res)
                is AuthResult.NeedsVerification -> {
                    _authUiState.value = AuthUiState(
                        mode = AuthMode.VERIFY_OTP,
                        email = res.email,
                        infoMessage = if (language.value == AppLanguage.BN) {
                            "আপনার ইমেইলে ৬ সংখ্যার কোড পাঠানো হয়েছে।"
                        } else {
                            "6-digit code sent to your email."
                        }
                    )
                }
                is AuthResult.Offline -> {
                    _authUiState.value = _authUiState.value.copy(
                        busy = false,
                        errorMessage = if (language.value == AppLanguage.BN) {
                            "ইন্টারনেট নেই। অনলাইনে এসে আবার চেষ্টা করুন।"
                        } else {
                            "No internet connection. Try again when online."
                        }
                    )
                }
                is AuthResult.Error -> {
                    _authUiState.value = _authUiState.value.copy(
                        busy = false,
                        errorMessage = res.message
                    )
                }
                is AuthResult.OtpVerified -> {
                    _authUiState.value = _authUiState.value.copy(busy = false)
                }
            }
        }
    }

    fun verifyEmailOtp(email: String, otp: String) {
        _authUiState.value = _authUiState.value.copy(busy = true, errorMessage = null, infoMessage = null)
        viewModelScope.launch {
            when (val res = authClient.verifyEmailOtp(email, otp)) {
                is AuthResult.SignedIn -> handleSignedIn(res)
                is AuthResult.OtpVerified -> {
                    _authUiState.value = AuthUiState(
                        mode = AuthMode.SIGN_IN,
                        email = email,
                        infoMessage = if (language.value == AppLanguage.BN) {
                            "ইমেইল ভেরিফাই হয়েছে। এখন সাইন ইন করুন।"
                        } else {
                            "Email verified. Sign in to continue."
                        }
                    )
                }
                is AuthResult.Offline -> {
                    _authUiState.value = _authUiState.value.copy(
                        busy = false,
                        errorMessage = if (language.value == AppLanguage.BN) {
                            "ইন্টারনেট নেই। অনলাইনে এসে আবার চেষ্টা করুন।"
                        } else {
                            "No internet connection. Try again when online."
                        }
                    )
                }
                is AuthResult.Error -> {
                    _authUiState.value = _authUiState.value.copy(busy = false, errorMessage = res.message)
                }
                is AuthResult.NeedsVerification -> {
                    _authUiState.value = _authUiState.value.copy(busy = false)
                }
            }
        }
    }

    fun resendVerificationOtp(email: String) {
        _authUiState.value = _authUiState.value.copy(busy = true, errorMessage = null, infoMessage = null)
        viewModelScope.launch {
            when (val res = authClient.resendVerificationOtp(email)) {
                is SimpleAuthResult.Ok -> {
                    _authUiState.value = _authUiState.value.copy(
                        busy = false,
                        infoMessage = if (language.value == AppLanguage.BN) {
                            "নতুন কোড পাঠানো হয়েছে।"
                        } else {
                            "New verification code sent."
                        }
                    )
                }
                is SimpleAuthResult.Offline -> {
                    _authUiState.value = _authUiState.value.copy(
                        busy = false,
                        errorMessage = if (language.value == AppLanguage.BN) {
                            "ইন্টারনেট নেই।"
                        } else {
                            "No internet connection."
                        }
                    )
                }
                is SimpleAuthResult.Error -> {
                    _authUiState.value = _authUiState.value.copy(busy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun requestPasswordReset(email: String) {
        _authUiState.value = _authUiState.value.copy(
            email = email,
            busy = true,
            errorMessage = null,
            infoMessage = null
        )
        viewModelScope.launch {
            when (val res = authClient.requestPasswordReset(email)) {
                is SimpleAuthResult.Ok -> {
                    _authUiState.value = AuthUiState(
                        mode = AuthMode.FORGOT_RESET,
                        email = email,
                        infoMessage = if (language.value == AppLanguage.BN) {
                            "আপনার ইমেইলে ৬ সংখ্যার কোড পাঠানো হয়েছে।"
                        } else {
                            "6-digit reset code sent to your email."
                        }
                    )
                }
                is SimpleAuthResult.Offline -> {
                    _authUiState.value = _authUiState.value.copy(
                        busy = false,
                        errorMessage = if (language.value == AppLanguage.BN) {
                            "ইন্টারনেট নেই।"
                        } else {
                            "No internet connection."
                        }
                    )
                }
                is SimpleAuthResult.Error -> {
                    _authUiState.value = _authUiState.value.copy(busy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun resetPassword(email: String, otp: String, newPassword: String) {
        _authUiState.value = _authUiState.value.copy(busy = true, errorMessage = null, infoMessage = null)
        viewModelScope.launch {
            when (val res = authClient.resetPassword(email, otp, newPassword)) {
                is SimpleAuthResult.Ok -> {
                    _authUiState.value = AuthUiState(
                        mode = AuthMode.SIGN_IN,
                        email = email,
                        infoMessage = if (language.value == AppLanguage.BN) {
                            "পাসওয়ার্ড বদলানো হয়েছে। নতুন পাসওয়ার্ড দিয়ে সাইন ইন করুন।"
                        } else {
                            "Password updated. Sign in with your new password."
                        }
                    )
                }
                is SimpleAuthResult.Offline -> {
                    _authUiState.value = _authUiState.value.copy(
                        busy = false,
                        errorMessage = if (language.value == AppLanguage.BN) {
                            "ইন্টারনেট নেই।"
                        } else {
                            "No internet connection."
                        }
                    )
                }
                is SimpleAuthResult.Error -> {
                    _authUiState.value = _authUiState.value.copy(busy = false, errorMessage = res.message)
                }
            }
        }
    }

    private suspend fun handleSignedIn(res: AuthResult.SignedIn) {
        val prev = prefsRepo.getSyncPrefsOnce()
        val sameAccountReauth = !prev.email.isNullOrBlank() && prev.email.equals(res.email, ignoreCase = true)
        val hasLocal = ledgerRepo.hasLocalVehicles()
        val needsMergeCheck = hasLocal && !sameAccountReauth

        prefsRepo.saveAuthSession(
            email = res.email,
            userId = res.userId,
            sessionCookie = res.sessionCookie,
            jwt = res.jwt,
            jwtExpiresAtMillis = res.jwtExpiresAtMillis,
            pendingMergeCheck = needsMergeCheck
        )

        _authUiState.value = AuthUiState(mode = AuthMode.SIGN_IN, email = res.email, busy = false)
        _authCompletedEvent.value = true

        if (needsMergeCheck) {
            when (syncEngine.checkCloudHasVehicles()) {
                is CloudCheckResult.HasData -> {
                    _showMergeDialog.value = true
                }
                is CloudCheckResult.Empty -> {
                    prefsRepo.setPendingMergeCheck(false)
                    triggerSyncNow()
                }
                is CloudCheckResult.Offline -> {
                    _syncUiState.value = SyncUiState.Offline(ledgerRepo.getPendingSyncCountOnce())
                }
                is CloudCheckResult.SessionExpired -> {
                    _syncUiState.value = SyncUiState.SessionExpired(ledgerRepo.getPendingSyncCountOnce())
                }
                is CloudCheckResult.Error -> {
                    _syncUiState.value = SyncUiState.Offline(ledgerRepo.getPendingSyncCountOnce())
                }
            }
        } else {
            triggerSyncNow()
        }
    }

    fun resolveMerge(mergeBoth: Boolean) {
        _showMergeDialog.value = false
        _syncUiState.value = SyncUiState.Syncing
        viewModelScope.launch {
            applySyncResult(syncEngine.resolveInitialMerge(mergeBoth))
        }
    }

    fun cancelMergeSignOut() {
        _showMergeDialog.value = false
        viewModelScope.launch {
            val cookie = prefsRepo.getSyncPrefsOnce().sessionCookie
            authClient.signOut(cookie)
            SyncEngine.cancelBackgroundPush(appContext)
            prefsRepo.clearAuthSession()
            _syncUiState.value = SyncUiState.Idle
        }
    }

    fun triggerSyncNow() {
        viewModelScope.launch {
            val prefs = prefsRepo.getSyncPrefsOnce()
            if (!prefs.isSignedIn) return@launch
            if (prefs.pendingMergeCheck) {
                if (syncEngine.checkCloudHasVehicles() is CloudCheckResult.HasData) {
                    _showMergeDialog.value = true
                } else {
                    prefsRepo.setPendingMergeCheck(false)
                    _syncUiState.value = SyncUiState.Syncing
                    applySyncResult(syncEngine.syncNow())
                }
                return@launch
            }
            if (prefs.sessionExpired) {
                _syncUiState.value = SyncUiState.SessionExpired(ledgerRepo.getPendingSyncCountOnce())
                return@launch
            }
            _syncUiState.value = SyncUiState.Syncing
            applySyncResult(syncEngine.syncNow())
        }
    }

    private fun applySyncResult(result: SyncResult) {
        _syncUiState.value = when (result) {
            is SyncResult.Skipped -> SyncUiState.Idle
            is SyncResult.MergeRequired -> SyncUiState.Idle
            is SyncResult.Synced -> SyncUiState.Synced(result.syncedAtMillis)
            is SyncResult.Offline -> SyncUiState.Offline(result.pendingCount)
            is SyncResult.SessionExpired -> SyncUiState.SessionExpired(result.pendingCount)
            is SyncResult.Error -> SyncUiState.Error(result.message, result.pendingCount)
        }
    }

    private suspend fun schedulePushIfEligible() {
        val prefs = prefsRepo.getSyncPrefsOnce()
        if (!prefs.isSignedIn || prefs.sessionExpired || prefs.pendingMergeCheck) return
        SyncEngine.scheduleBackgroundPush(appContext)
    }

    private fun onLocalDataChanged(debounceMs: Long = 1_200L) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                schedulePushIfEligible()
            }
            val prefs = prefsRepo.getSyncPrefsOnce()
            if (!prefs.isSignedIn || prefs.sessionExpired || prefs.pendingMergeCheck) return@launch
            debouncedSyncJob?.cancel()
            debouncedSyncJob = viewModelScope.launch {
                delay(debounceMs)
                _syncUiState.value = SyncUiState.Syncing
                applySyncResult(syncEngine.syncNow())
            }
        }
    }

    fun requestLogout() {
        viewModelScope.launch {
            flushAllPendingSavesNow()
            val pending = ledgerRepo.getPendingSyncCountOnce()
            if (pending == 0) {
                _logoutDialogState.value = LogoutDialogState.ReadySynced
                return@launch
            }
            _logoutDialogState.value = LogoutDialogState.SyncingBeforeLogout
            when (val res = syncEngine.syncNow()) {
                is SyncResult.Synced -> {
                    _syncUiState.value = SyncUiState.Synced(res.syncedAtMillis)
                    _logoutDialogState.value = LogoutDialogState.ReadySynced
                }
                is SyncResult.Offline -> {
                    _syncUiState.value = SyncUiState.Offline(res.pendingCount)
                    _logoutDialogState.value = LogoutDialogState.FailedUnsynced(res.pendingCount)
                }
                is SyncResult.SessionExpired -> {
                    _syncUiState.value = SyncUiState.SessionExpired(res.pendingCount)
                    _logoutDialogState.value = LogoutDialogState.FailedUnsynced(res.pendingCount)
                }
                is SyncResult.Error -> {
                    _syncUiState.value = SyncUiState.Error(res.message, res.pendingCount)
                    _logoutDialogState.value = LogoutDialogState.FailedUnsynced(res.pendingCount, res.message)
                }
                is SyncResult.Skipped, is SyncResult.MergeRequired -> {
                    _logoutDialogState.value = LogoutDialogState.ReadySynced
                }
            }
        }
    }

    fun dismissLogoutDialog() {
        if (_logoutDialogState.value !is LogoutDialogState.SyncingBeforeLogout) {
            _logoutDialogState.value = LogoutDialogState.Hidden
        }
    }

    fun confirmLogout() {
        _logoutDialogState.value = LogoutDialogState.Hidden
        viewModelScope.launch {
            val cookie = prefsRepo.getSyncPrefsOnce().sessionCookie
            debouncedSyncJob?.cancel()
            SyncEngine.cancelBackgroundPush(appContext)
            ledgerRepo.clearAllLocalData()
            prefsRepo.clearAuthSession()
            _syncUiState.value = SyncUiState.Idle
            _showMergeDialog.value = false
            // Best-effort remote revoke without delaying offline logout UI
            launch(NonCancellable) {
                authClient.signOut(cookie)
            }
        }
    }

    private suspend fun flushAllPendingSavesNow() {
        val snapshot = pendingValues.values.toList()
        if (snapshot.isEmpty()) return
        pendingJobs.values.forEach { it.cancel() }
        pendingJobs.clear()
        pendingValues.clear()
        var changed = false
        for (item in snapshot) {
            if (ledgerRepo.saveDailyEntry(item.vehicleId, item.dateEpochDay, item.cost, item.due, item.income)) {
                changed = true
            }
        }
        if (changed) onLocalDataChanged(debounceMs = 2_000L)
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

    // Pending debounced cell writes: key = Pair(vehicleId, dateEpochDay)
    private data class PendingEntry(
        val vehicleId: Long,
        val dateEpochDay: Long,
        val cost: Long,
        val due: Long,
        val income: Long
    )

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
            onLocalDataChanged()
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
            onLocalDataChanged()
        }
    }

    fun archiveVehicle(id: Long) {
        viewModelScope.launch {
            flushVehicleSaves(id)
            ledgerRepo.archiveVehicle(id)
            onLocalDataChanged()
        }
    }

    fun restoreVehicle(id: Long) {
        viewModelScope.launch {
            ledgerRepo.restoreVehicle(id)
            onLocalDataChanged()
        }
    }

    fun deleteVehiclePermanently(id: Long) {
        viewModelScope.launch {
            cancelVehiclePending(id)
            ledgerRepo.deleteVehiclePermanently(id)
            onLocalDataChanged()
        }
    }

    fun scheduleSaveCost(
        vehicleId: Long,
        dateEpochDay: Long,
        cost: Long,
        fallbackDue: Long,
        fallbackIncome: Long
    ) {
        val key = vehicleId to dateEpochDay
        val existing = pendingValues[key]
        val due = existing?.due ?: fallbackDue
        val income = existing?.income ?: fallbackIncome
        scheduleSaveEntry(vehicleId, dateEpochDay, cost, due, income)
    }

    fun scheduleSaveDue(
        vehicleId: Long,
        dateEpochDay: Long,
        due: Long,
        fallbackCost: Long,
        fallbackIncome: Long
    ) {
        val key = vehicleId to dateEpochDay
        val existing = pendingValues[key]
        val cost = existing?.cost ?: fallbackCost
        val income = existing?.income ?: fallbackIncome
        scheduleSaveEntry(vehicleId, dateEpochDay, cost, due, income)
    }

    fun scheduleSaveIncome(
        vehicleId: Long,
        dateEpochDay: Long,
        income: Long,
        fallbackCost: Long,
        fallbackDue: Long
    ) {
        val key = vehicleId to dateEpochDay
        val existing = pendingValues[key]
        val cost = existing?.cost ?: fallbackCost
        val due = existing?.due ?: fallbackDue
        scheduleSaveEntry(vehicleId, dateEpochDay, cost, due, income)
    }

    private fun scheduleSaveEntry(
        vehicleId: Long,
        dateEpochDay: Long,
        cost: Long,
        due: Long,
        income: Long
    ) {
        val key = vehicleId to dateEpochDay
        val entry = PendingEntry(vehicleId, dateEpochDay, cost, due, income)
        pendingValues[key] = entry
        pendingJobs[key]?.cancel()
        pendingJobs[key] = viewModelScope.launch {
            delay(280L)
            val latest = pendingValues.remove(key) ?: return@launch
            pendingJobs.remove(key)
            if (ledgerRepo.saveDailyEntry(latest.vehicleId, latest.dateEpochDay, latest.cost, latest.due, latest.income)) {
                onLocalDataChanged(debounceMs = 2_500L)
            }
        }
    }

    fun flushEntryNow(vehicleId: Long, dateEpochDay: Long) {
        val key = vehicleId to dateEpochDay
        pendingJobs.remove(key)?.cancel()
        val pending = pendingValues.remove(key) ?: return
        viewModelScope.launch {
            withContext(NonCancellable) {
                if (ledgerRepo.saveDailyEntry(pending.vehicleId, pending.dateEpochDay, pending.cost, pending.due, pending.income)) {
                    schedulePushIfEligible()
                    onLocalDataChanged(debounceMs = 2_000L)
                }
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
                var changed = false
                for (item in snapshot) {
                    if (ledgerRepo.saveDailyEntry(item.vehicleId, item.dateEpochDay, item.cost, item.due, item.income)) {
                        changed = true
                    }
                }
                if (changed) {
                    schedulePushIfEligible()
                    onLocalDataChanged(debounceMs = 2_000L)
                }
            }
        }
    }

    private suspend fun flushVehicleSaves(vehicleId: Long) {
        val matchingKeys = pendingValues.keys.filter { it.first == vehicleId }
        for (key in matchingKeys) {
            pendingJobs.remove(key)?.cancel()
            val pending = pendingValues.remove(key) ?: continue
            ledgerRepo.saveDailyEntry(pending.vehicleId, pending.dateEpochDay, pending.cost, pending.due, pending.income)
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
        private val appContext: Context,
        private val ledgerRepo: LedgerRepository,
        private val prefsRepo: PreferencesRepository,
        private val updateChecker: UpdateChecker,
        private val backupManager: BackupManager,
        private val authClient: NeonAuthClient,
        private val syncEngine: SyncEngine
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LedgerViewModel(
                appContext = appContext,
                ledgerRepo = ledgerRepo,
                prefsRepo = prefsRepo,
                updateChecker = updateChecker,
                backupManager = backupManager,
                authClient = authClient,
                syncEngine = syncEngine
            ) as T
        }
    }
}
