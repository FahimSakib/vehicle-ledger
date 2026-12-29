package com.fahim.vehicleledger

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fahim.vehicleledger.data.ThemeMode
import com.fahim.vehicleledger.data.local.VehicleSummaryRow
import com.fahim.vehicleledger.ui.AuthMode
import com.fahim.vehicleledger.ui.LedgerViewModel
import com.fahim.vehicleledger.ui.SyncUiState
import com.fahim.vehicleledger.ui.i18n.stringsFor
import com.fahim.vehicleledger.ui.screens.ArchiveScreen
import com.fahim.vehicleledger.ui.screens.AuthScreen
import com.fahim.vehicleledger.ui.screens.HomeScreen
import com.fahim.vehicleledger.ui.screens.SettingsScreen
import com.fahim.vehicleledger.ui.screens.UpdateDialog
import com.fahim.vehicleledger.ui.screens.VehicleFormDialog
import com.fahim.vehicleledger.ui.screens.VehicleSheetScreen
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens
import com.fahim.vehicleledger.ui.theme.VehicleLedgerTheme

private enum class Route {
    HOME,
    ARCHIVE,
    SETTINGS,
    SHEET,
    AUTH
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as VehicleLedgerApp).container

        setContent {
            val vm: LedgerViewModel = viewModel(
                factory = LedgerViewModel.Factory(
                    appContext = applicationContext,
                    ledgerRepo = container.ledgerRepository,
                    prefsRepo = container.preferencesRepository,
                    updateChecker = container.updateChecker,
                    backupManager = container.backupManager,
                    authClient = container.authClient,
                    syncEngine = container.syncEngine
                )
            )
            val themeMode by vm.themeMode.collectAsState()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            VehicleLedgerTheme(darkTheme = darkTheme) {
                VehicleLedgerRoot(vm)
            }
        }
    }
}

@Composable
private fun VehicleLedgerRoot(vm: LedgerViewModel) {
    val language by vm.language.collectAsState()
    val themeMode by vm.themeMode.collectAsState()
    val strings = remember(language) { stringsFor(language) }
    val activeVehicles by vm.activeVehicles.collectAsState()
    val archivedVehicles by vm.archivedVehicles.collectAsState()
    val archivedCount by vm.archivedCount.collectAsState()
    val today by vm.today.collectAsState()
    val updateState by vm.updateState.collectAsState()
    val backupStatus by vm.backupStatus.collectAsState()
    val pendingImport by vm.pendingImport.collectAsState()
    val syncPrefs by vm.syncPrefs.collectAsState()
    val isOnline by vm.isOnline.collectAsState()
    val pendingSyncCount by vm.pendingSyncCount.collectAsState()
    val syncUiState by vm.syncUiState.collectAsState()
    val authUiState by vm.authUiState.collectAsState()
    val showMergeDialog by vm.showMergeDialog.collectAsState()
    val logoutDialogState by vm.logoutDialogState.collectAsState()
    val authCompletedEvent by vm.authCompletedEvent.collectAsState()

    var currentRoute by rememberSaveable { mutableStateOf(Route.HOME) }
    var authFromSettings by rememberSaveable { mutableStateOf(false) }
    var initialRouteResolved by rememberSaveable { mutableStateOf(false) }
    var selectedVehicleId by rememberSaveable { mutableStateOf(-1L) }

    var showAddDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var editingVehicle by remember { mutableStateOf<VehicleSummaryRow?>(null) }

    // Wait for DataStore before choosing first screen so signed-in users never see an Auth flash
    LaunchedEffect(syncPrefs) {
        val prefs = syncPrefs ?: return@LaunchedEffect
        if (!initialRouteResolved) {
            initialRouteResolved = true
            if (!prefs.isSignedIn && !prefs.offlineSkipped) {
                authFromSettings = false
                currentRoute = Route.AUTH
            }
        }
    }

    LaunchedEffect(authCompletedEvent) {
        if (authCompletedEvent) {
            vm.consumeAuthCompletedEvent()
            currentRoute = if (authFromSettings) Route.SETTINGS else Route.HOME
            authFromSettings = false
        }
    }

    // Refresh today's date on resume (handles midnight / end-of-month auto-expansion with zero cron),
    // trigger silent cloud sync if signed in, and flush debounced edits immediately on pause.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    vm.refreshToday()
                    vm.retryLaunchInstallerIfPermitted()
                    vm.triggerSyncNow()
                }
                Lifecycle.Event.ON_PAUSE -> vm.flushAllPendingSaves()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val c = DuskThemeTokens.colors

    BackHandler(enabled = currentRoute != Route.HOME && !(currentRoute == Route.AUTH && !authFromSettings)) {
        vm.flushAllPendingSaves()
        currentRoute = when {
            currentRoute == Route.AUTH && authFromSettings -> Route.SETTINGS
            else -> Route.HOME
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        color = c.background
    ) {
        if (!initialRouteResolved) {
            Box(modifier = Modifier.fillMaxSize())
        } else Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(
                targetState = currentRoute,
                animationSpec = tween(durationMillis = 150),
                label = "route_fade"
            ) { route ->
                when (route) {
                    Route.AUTH -> {
                        AuthScreen(
                            strings = strings,
                            state = authUiState,
                            showBackButton = authFromSettings,
                            onBack = {
                                currentRoute = Route.SETTINGS
                                authFromSettings = false
                            },
                            onToggleLanguage = vm::toggleLanguage,
                            onSwitchMode = { mode -> vm.setAuthMode(mode) },
                            onSignIn = vm::signIn,
                            onSignUp = vm::signUp,
                            onVerifyOtp = vm::verifyEmailOtp,
                            onResendOtp = vm::resendVerificationOtp,
                            onRequestPasswordReset = vm::requestPasswordReset,
                            onResetPassword = vm::resetPassword,
                            onContinueOffline = vm::continueOffline
                        )
                    }

                    Route.HOME -> {
                        HomeScreen(
                            strings = strings,
                            vehicles = activeVehicles,
                            archivedCount = archivedCount,
                            syncPrefs = syncPrefs,
                            isOnline = isOnline,
                            pendingSyncCount = pendingSyncCount,
                            syncUiState = syncUiState,
                            onStatusPillClick = {
                                val prefs = syncPrefs
                                val expired = prefs?.isSignedIn == true &&
                                    (prefs.sessionExpired || syncUiState is SyncUiState.SessionExpired)
                                when {
                                    prefs?.isSignedIn != true -> {
                                        vm.setAuthMode(AuthMode.SIGN_IN)
                                        authFromSettings = false
                                        currentRoute = Route.AUTH
                                    }
                                    expired -> {
                                        vm.prepareAuthForSessionExpiry()
                                        authFromSettings = false
                                        currentRoute = Route.AUTH
                                    }
                                    else -> currentRoute = Route.SETTINGS
                                }
                            },
                            onOpenArchive = { currentRoute = Route.ARCHIVE },
                            onOpenSettings = { currentRoute = Route.SETTINGS },
                            onAddVehicle = { showAddDialog = true },
                            onOpenVehicle = { id ->
                                selectedVehicleId = id
                                currentRoute = Route.SHEET
                            },
                            onArchiveVehicle = vm::archiveVehicle
                        )
                    }

                    Route.ARCHIVE -> {
                        ArchiveScreen(
                            strings = strings,
                            archivedVehicles = archivedVehicles,
                            onBack = { currentRoute = Route.HOME },
                            onRestore = vm::restoreVehicle,
                            onDeletePermanently = vm::deleteVehiclePermanently
                        )
                    }

                    Route.SETTINGS -> {
                        SettingsScreen(
                            strings = strings,
                            currentLanguage = language,
                            currentThemeMode = themeMode,
                            backupStatus = backupStatus,
                            pendingImport = pendingImport,
                            suggestedFileName = vm.suggestedBackupFileName(),
                            syncPrefs = syncPrefs,
                            pendingSyncCount = pendingSyncCount,
                            syncUiState = syncUiState,
                            logoutDialogState = logoutDialogState,
                            onBack = { currentRoute = Route.HOME },
                            onToggleLanguage = vm::toggleLanguage,
                            onSelectThemeMode = vm::setThemeMode,
                            onOpenUpdates = { showUpdateDialog = true },
                            onOpenAuth = { reauth ->
                                if (reauth) vm.prepareAuthForSessionExpiry()
                                else vm.setAuthMode(AuthMode.SIGN_IN)
                                authFromSettings = true
                                currentRoute = Route.AUTH
                            },
                            onSyncNow = vm::triggerSyncNow,
                            onRequestLogout = vm::requestLogout,
                            onConfirmLogout = vm::confirmLogout,
                            onDismissLogoutDialog = vm::dismissLogoutDialog,
                            onExportToUri = vm::exportBackupToUri,
                            onShareBackup = vm::shareBackup,
                            onPickImportUri = vm::prepareImportFromUri,
                            onConfirmImport = vm::confirmImport,
                            onCancelImport = vm::cancelImport,
                            onClearBackupStatus = vm::clearBackupStatus
                        )
                    }

                    Route.SHEET -> {
                        val vehicleFlow = remember(selectedVehicleId) {
                            vm.observeVehicleSummary(selectedVehicleId)
                        }
                        val entriesFlow = remember(selectedVehicleId) {
                            vm.observeEntries(selectedVehicleId)
                        }
                        val vehicle by vehicleFlow.collectAsState(initial = null)
                        val entries by entriesFlow.collectAsState(initial = emptyList())

                        val currentVehicle = vehicle
                        if (currentVehicle != null) {
                            VehicleSheetScreen(
                                strings = strings,
                                vehicle = currentVehicle,
                                entries = entries,
                                today = today,
                                onBack = { currentRoute = Route.HOME },
                                onEditVehicle = { editingVehicle = currentVehicle },
                                onCostChanged = { epochDay, newCost, fallbackDue, fallbackIncome ->
                                    vm.scheduleSaveCost(currentVehicle.id, epochDay, newCost, fallbackDue, fallbackIncome)
                                },
                                onDueChanged = { epochDay, newDue, fallbackCost, fallbackIncome ->
                                    vm.scheduleSaveDue(currentVehicle.id, epochDay, newDue, fallbackCost, fallbackIncome)
                                },
                                onIncomeChanged = { epochDay, newIncome, fallbackCost, fallbackDue ->
                                    vm.scheduleSaveIncome(currentVehicle.id, epochDay, newIncome, fallbackCost, fallbackDue)
                                },
                                onCellFocusLost = { epochDay ->
                                    vm.flushEntryNow(currentVehicle.id, epochDay)
                                },
                                onFlushAll = vm::flushAllPendingSaves
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMergeDialog) {
        AlertDialog(
            onDismissRequest = vm::cancelMergeSignOut,
            containerColor = c.cardSurface,
            titleContentColor = c.ink,
            textContentColor = c.inkSecondary,
            title = {
                Text(
                    text = strings.mergeDialogTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.mergeDialogBody,
                        style = MaterialTheme.typography.bodyMedium.copy(color = c.muted)
                    )
                    TextButton(
                        onClick = { vm.resolveMerge(mergeBoth = false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = strings.useCloudOnly,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = vm::cancelMergeSignOut) {
                    Text(strings.cancel, color = c.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = { vm.resolveMerge(mergeBoth = true) },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary
                    )
                ) {
                    Text(strings.mergeBoth, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    if (showAddDialog) {
        VehicleFormDialog(
            strings = strings,
            existing = null,
            onDismiss = { showAddDialog = false },
            onSave = { name, token, note, openingCost, openingIncome ->
                vm.addVehicle(name, token, note, openingCost, openingIncome)
                showAddDialog = false
            }
        )
    }

    editingVehicle?.let { target ->
        VehicleFormDialog(
            strings = strings,
            existing = target,
            onDismiss = { editingVehicle = null },
            onSave = { name, token, note, openingCost, openingIncome ->
                vm.updateVehicle(target.id, name, token, note, openingCost, openingIncome)
                editingVehicle = null
            }
        )
    }

    if (showUpdateDialog) {
        UpdateDialog(
            strings = strings,
            state = updateState,
            onCheck = vm::checkForUpdate,
            onDownloadAndInstall = vm::downloadAndInstallUpdate,
            onOpenPermissionSettings = vm::openInstallPermissionSettings,
            onInstallReady = vm::launchReadyInstaller,
            onDismiss = {
                showUpdateDialog = false
                vm.resetUpdateState()
            }
        )
    }
}
