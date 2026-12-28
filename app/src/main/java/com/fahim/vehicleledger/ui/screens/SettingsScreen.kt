package com.fahim.vehicleledger.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fahim.vehicleledger.BuildConfig
import com.fahim.vehicleledger.data.AppLanguage
import com.fahim.vehicleledger.data.SyncSessionPrefs
import com.fahim.vehicleledger.data.ThemeMode
import com.fahim.vehicleledger.data.backup.ParsedBackup
import com.fahim.vehicleledger.ui.BackupStatus
import com.fahim.vehicleledger.ui.LogoutDialogState
import com.fahim.vehicleledger.ui.SyncUiState
import com.fahim.vehicleledger.ui.components.DuskPlate
import com.fahim.vehicleledger.ui.components.HairlineIconButton
import com.fahim.vehicleledger.ui.components.LedgerIcons
import com.fahim.vehicleledger.ui.i18n.AppStrings
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(
    strings: AppStrings,
    currentLanguage: AppLanguage,
    currentThemeMode: ThemeMode,
    backupStatus: BackupStatus,
    pendingImport: ParsedBackup?,
    suggestedFileName: String,
    syncPrefs: SyncSessionPrefs?,
    pendingSyncCount: Int,
    syncUiState: SyncUiState,
    logoutDialogState: LogoutDialogState,
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenAuth: (reauth: Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onRequestLogout: () -> Unit,
    onConfirmLogout: () -> Unit,
    onDismissLogoutDialog: () -> Unit,
    onExportToUri: (android.net.Uri) -> Unit,
    onShareBackup: () -> Unit,
    onPickImportUri: (android.net.Uri) -> Unit,
    onConfirmImport: (replaceAll: Boolean) -> Unit,
    onCancelImport: () -> Unit,
    onClearBackupStatus: () -> Unit
) {
    val c = DuskThemeTokens.colors

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportToUri(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickImportUri(uri)
    }

    Scaffold(
        containerColor = c.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.headerSurface)
                    .drawBehind {
                        drawLine(
                            color = c.border,
                            start = Offset(0f, size.height - 0.5f),
                            end = Offset(size.width, size.height - 0.5f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HairlineIconButton(
                    icon = LedgerIcons.Back,
                    contentDescription = strings.backContentDesc,
                    onClick = {
                        onClearBackupStatus()
                        onBack()
                    }
                )
                Text(
                    text = strings.settingsTitle,
                    style = MaterialTheme.typography.titleLarge.copy(color = c.ink)
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Cloud sync (single primary CTA on the entire Settings page)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionLabel(strings.sectionSync)
                DuskPlate {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val isSignedIn = syncPrefs?.isSignedIn == true
                        val isExpired = isSignedIn && (syncPrefs?.sessionExpired == true || syncUiState is SyncUiState.SessionExpired)
                        val isSyncing = syncUiState is SyncUiState.Syncing
                        val isOffline = syncUiState is SyncUiState.Offline
                        val isError = syncUiState is SyncUiState.Error

                        val statusColor = when {
                            !isSignedIn -> c.muted
                            isExpired -> c.danger
                            isOffline || isError || pendingSyncCount > 0 -> c.cost
                            else -> c.income
                        }
                        val statusBg = when {
                            !isSignedIn -> c.wellSurface
                            isExpired -> c.dangerContainer
                            isOffline || isError || pendingSyncCount > 0 -> c.wellSurface
                            else -> c.badgeBg
                        }
                        val statusText = when {
                            !isSignedIn -> strings.cloudStatusSignedOut
                            isSyncing -> strings.cloudStatusSyncing
                            isExpired -> strings.cloudStatusExpired
                            isError || isOffline || pendingSyncCount > 0 -> {
                                if (pendingSyncCount > 0) {
                                    strings.cloudStatusOfflineWaiting.format(strings.formatDigits(pendingSyncCount.toLong()))
                                } else if (isError) {
                                    strings.cloudStatusError
                                } else {
                                    strings.cloudStatusOffline
                                }
                            }
                            (syncPrefs?.lastSyncedAtMillis ?: 0L) > 0L -> strings.syncedShort
                            else -> strings.cloudStatusSyncedNever
                        }

                        // Row 1: Title + inline status badge. Row 2: full email (never truncates).
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = LedgerIcons.Cloud,
                                        contentDescription = null,
                                        tint = if (isExpired) c.danger else c.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = strings.cloudSyncTitle,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            color = c.ink,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }

                                if (isSignedIn) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(statusBg)
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        if (isSyncing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(10.dp),
                                                strokeWidth = 1.6.dp,
                                                color = c.primary
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(statusColor)
                                            )
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = statusColor,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            if (isSignedIn) {
                                Text(
                                    text = syncPrefs?.email.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium.copy(color = c.muted),
                                    modifier = Modifier.padding(start = 26.dp)
                                )
                            } else {
                                Text(
                                    text = strings.cloudSyncSignedOutBody,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = c.muted),
                                    modifier = Modifier.padding(start = 26.dp)
                                )
                            }
                        }

                        if (!isSignedIn) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.primary)
                                    .clickable { onOpenAuth(false) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = strings.signIn,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = c.onPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isExpired) c.danger else c.primary)
                                        .clickable(enabled = !isSyncing) {
                                            if (isExpired) onOpenAuth(true) else onSyncNow()
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = LedgerIcons.Sync,
                                        contentDescription = null,
                                        tint = c.onPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(
                                        text = if (isExpired) strings.signInAgainBtn else strings.syncNow,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = c.onPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                        .clickable(enabled = !isSyncing) { onRequestLogout() },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = strings.logOut,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = c.inkSecondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Backup (quiet tappable rows with inset dividers + chevrons)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionLabel(strings.sectionBackup)
                DuskPlate {
                    val enabled = backupStatus !is BackupStatus.Busy
                    SettingsActionRow(
                        icon = LedgerIcons.Download,
                        title = strings.exportBackup,
                        subtitle = strings.exportBackupSub,
                        enabled = enabled,
                        onClick = { exportLauncher.launch(suggestedFileName) }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 54.dp, end = 14.dp),
                        thickness = 1.dp,
                        color = c.border
                    )
                    SettingsActionRow(
                        icon = LedgerIcons.Share,
                        title = strings.shareBackup,
                        subtitle = strings.shareBackupSub,
                        enabled = enabled,
                        onClick = onShareBackup
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 54.dp, end = 14.dp),
                        thickness = 1.dp,
                        color = c.border
                    )
                    SettingsActionRow(
                        icon = LedgerIcons.Upload,
                        title = strings.importBackup,
                        subtitle = strings.importBackupSub,
                        enabled = enabled,
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                    )
                }

                when (backupStatus) {
                    is BackupStatus.Busy -> {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = c.primary
                            )
                        }
                    }
                    is BackupStatus.Saved -> {
                        Text(
                            text = strings.backupSavedMsg,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = c.income,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    is BackupStatus.Restored -> {
                        Text(
                            text = strings.backupRestoredMsg,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = c.income,
                                fontWeight = FontWeight.SemiBold
                            ),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    is BackupStatus.Error -> {
                        Text(
                            text = "${strings.backupFailedMsg}: ${backupStatus.message}",
                            style = MaterialTheme.typography.labelMedium.copy(color = c.danger),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    is BackupStatus.Idle -> Unit
                }
            }

            // Section 3: App (Theme + Language + Updates grouped cleanly with balanced right controls)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionLabel(strings.sectionApp)
                DuskPlate {
                    // Theme row (System default / Light / Dark, local only)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.themeTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                            )
                            Text(
                                text = when (currentThemeMode) {
                                    ThemeMode.SYSTEM -> strings.themeFollowSystem
                                    ThemeMode.LIGHT -> strings.themeLight
                                    ThemeMode.DARK -> strings.themeDark
                                },
                                style = MaterialTheme.typography.labelMedium.copy(color = c.muted)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(c.wellSurface)
                                .border(1.dp, c.border, RoundedCornerShape(999.dp))
                                .padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ThemeSegmentChip(
                                selected = currentThemeMode == ThemeMode.SYSTEM,
                                label = "A",
                                icon = null,
                                contentDesc = strings.themeFollowSystem,
                                onClick = { onSelectThemeMode(ThemeMode.SYSTEM) }
                            )
                            ThemeSegmentChip(
                                selected = currentThemeMode == ThemeMode.LIGHT,
                                label = null,
                                icon = LedgerIcons.Sun,
                                contentDesc = strings.themeLight,
                                onClick = { onSelectThemeMode(ThemeMode.LIGHT) }
                            )
                            ThemeSegmentChip(
                                selected = currentThemeMode == ThemeMode.DARK,
                                label = null,
                                icon = LedgerIcons.Moon,
                                contentDesc = strings.themeDark,
                                onClick = { onSelectThemeMode(ThemeMode.DARK) }
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        thickness = 1.dp,
                        color = c.border
                    )

                    // Language row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onToggleLanguage)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.languageSectionTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                            )
                            Text(
                                text = if (currentLanguage == AppLanguage.BN) "বাংলা" else "English",
                                style = MaterialTheme.typography.labelMedium.copy(color = c.muted)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .border(1.dp, c.border, RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = strings.langToggleShort,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        thickness = 1.dp,
                        color = c.border
                    )

                    // App updates row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenUpdates)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.updateTitle,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                            )
                            Text(
                                text = "v${strings.formatRawDigits(BuildConfig.VERSION_NAME)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.muted,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .border(1.dp, c.border, RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = strings.checkShort,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    pendingImport?.let { backup ->
        AlertDialog(
            onDismissRequest = onCancelImport,
            containerColor = c.cardSurface,
            titleContentColor = c.ink,
            textContentColor = c.inkSecondary,
            title = {
                Text(
                    text = strings.importDialogTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.importDialogSummary.format(
                            strings.formatDigits(backup.vehicles.size.toLong()),
                            strings.formatDigits(backup.totalEntries.toLong())
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(color = c.ink)
                    )
                    TextButton(
                        onClick = { onConfirmImport(false) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = strings.importMerge,
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onCancelImport) {
                    Text(strings.cancel, color = c.muted)
                }
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmImport(true) },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary
                    )
                ) {
                    Text(strings.importReplace, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    when (val logoutState = logoutDialogState) {
        is LogoutDialogState.Hidden -> Unit
        is LogoutDialogState.SyncingBeforeLogout -> {
            AlertDialog(
                onDismissRequest = {},
                containerColor = c.cardSurface,
                titleContentColor = c.ink,
                textContentColor = c.inkSecondary,
                title = {
                    Text(
                        text = strings.logoutDialogTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = c.primary
                        )
                        Text(
                            text = strings.logoutSyncingBody,
                            style = MaterialTheme.typography.bodyMedium.copy(color = c.muted)
                        )
                    }
                },
                confirmButton = {}
            )
        }
        is LogoutDialogState.ReadySynced -> {
            AlertDialog(
                onDismissRequest = onDismissLogoutDialog,
                containerColor = c.cardSurface,
                titleContentColor = c.ink,
                textContentColor = c.inkSecondary,
                title = {
                    Text(
                        text = strings.logoutDialogTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = strings.logoutSyncedBody,
                            style = MaterialTheme.typography.bodyMedium.copy(color = c.ink)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                .clickable { exportLauncher.launch(suggestedFileName) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = LedgerIcons.Download,
                                contentDescription = null,
                                tint = c.ink,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = strings.saveBackupJson,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismissLogoutDialog) {
                        Text(strings.cancel, color = c.muted)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onConfirmLogout,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primary,
                            contentColor = c.onPrimary
                        )
                    ) {
                        Text(strings.logOut, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }
        is LogoutDialogState.FailedUnsynced -> {
            AlertDialog(
                onDismissRequest = onDismissLogoutDialog,
                containerColor = c.cardSurface,
                titleContentColor = c.ink,
                textContentColor = c.inkSecondary,
                title = {
                    Text(
                        text = strings.logoutDialogTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = strings.logoutUnsyncedBody.format(
                                strings.formatDigits(logoutState.pendingCount.toLong())
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(color = c.danger)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                .clickable { exportLauncher.launch(suggestedFileName) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = LedgerIcons.Download,
                                contentDescription = null,
                                tint = c.ink,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = strings.saveBackupJson,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.wellSurface)
                                .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                .clickable { onRequestLogout() },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = strings.retrySync,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismissLogoutDialog) {
                        Text(strings.cancel, color = c.muted)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onConfirmLogout,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.danger,
                            contentColor = c.onPrimary
                        )
                    ) {
                        Text(strings.logOutAnyway, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    val c = DuskThemeTokens.colors
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            color = c.muted,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        ),
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val c = DuskThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.wellSurface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = c.inkSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = c.ink,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium.copy(color = c.muted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = LedgerIcons.ChevronRight,
            contentDescription = null,
            tint = c.muted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun ThemeSegmentChip(
    selected: Boolean,
    label: String?,
    icon: ImageVector?,
    contentDesc: String,
    onClick: () -> Unit
) {
    val c = DuskThemeTokens.colors
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) c.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (selected) c.onPrimary else c.muted,
                modifier = Modifier.size(14.dp)
            )
        } else if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (selected) c.onPrimary else c.muted,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}
