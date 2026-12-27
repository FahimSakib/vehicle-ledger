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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fahim.vehicleledger.data.local.VehicleSummaryRow
import com.fahim.vehicleledger.ui.LedgerViewModel
import com.fahim.vehicleledger.ui.i18n.stringsFor
import com.fahim.vehicleledger.ui.screens.ArchiveScreen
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
    SHEET
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as VehicleLedgerApp).container

        setContent {
            VehicleLedgerTheme {
                val vm: LedgerViewModel = viewModel(
                    factory = LedgerViewModel.Factory(
                        ledgerRepo = container.ledgerRepository,
                        prefsRepo = container.preferencesRepository,
                        updateChecker = container.updateChecker,
                        backupManager = container.backupManager
                    )
                )
                VehicleLedgerRoot(vm)
            }
        }
    }
}

@Composable
private fun VehicleLedgerRoot(vm: LedgerViewModel) {
    val language by vm.language.collectAsState()
    val strings = remember(language) { stringsFor(language) }
    val activeVehicles by vm.activeVehicles.collectAsState()
    val archivedVehicles by vm.archivedVehicles.collectAsState()
    val archivedCount by vm.archivedCount.collectAsState()
    val today by vm.today.collectAsState()
    val updateState by vm.updateState.collectAsState()
    val backupStatus by vm.backupStatus.collectAsState()
    val pendingImport by vm.pendingImport.collectAsState()

    var currentRoute by rememberSaveable { mutableStateOf(Route.HOME) }
    var selectedVehicleId by rememberSaveable { mutableStateOf(-1L) }

    var showAddDialog by remember { mutableStateOf(false) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var editingVehicle by remember { mutableStateOf<VehicleSummaryRow?>(null) }

    // Refresh today's date on resume (handles midnight / end-of-month auto-expansion with zero cron)
    // and flush any debounced edits immediately on pause so zero keystrokes are ever lost.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    vm.refreshToday()
                    vm.retryLaunchInstallerIfPermitted()
                }
                Lifecycle.Event.ON_PAUSE -> vm.flushAllPendingSaves()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = currentRoute != Route.HOME) {
        vm.flushAllPendingSaves()
        currentRoute = Route.HOME
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        color = DuskThemeTokens.colors.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Crossfade(
                targetState = currentRoute,
                animationSpec = tween(durationMillis = 150),
                label = "route_fade"
            ) { route ->
                when (route) {
                    Route.HOME -> {
                        HomeScreen(
                            strings = strings,
                            vehicles = activeVehicles,
                            archivedCount = archivedCount,
                            onToggleLanguage = vm::toggleLanguage,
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
                            backupStatus = backupStatus,
                            pendingImport = pendingImport,
                            suggestedFileName = vm.suggestedBackupFileName(),
                            onBack = { currentRoute = Route.HOME },
                            onToggleLanguage = vm::toggleLanguage,
                            onOpenUpdates = { showUpdateDialog = true },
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
                                onCostChanged = { epochDay, newCost, fallbackIncome ->
                                    vm.scheduleSaveCost(currentVehicle.id, epochDay, newCost, fallbackIncome)
                                },
                                onIncomeChanged = { epochDay, newIncome, fallbackCost ->
                                    vm.scheduleSaveIncome(currentVehicle.id, epochDay, newIncome, fallbackCost)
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
