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
import com.fahim.vehicleledger.data.backup.ParsedBackup
import com.fahim.vehicleledger.ui.BackupStatus
import com.fahim.vehicleledger.ui.components.DuskPlate
import com.fahim.vehicleledger.ui.components.HairlineIconButton
import com.fahim.vehicleledger.ui.components.LedgerIcons
import com.fahim.vehicleledger.ui.i18n.AppStrings
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens

@Composable
fun SettingsScreen(
    strings: AppStrings,
    currentLanguage: AppLanguage,
    backupStatus: BackupStatus,
    pendingImport: ParsedBackup?,
    suggestedFileName: String,
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenUpdates: () -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Section 1: Data Backup (Export / Share to Drive / Import)
            DuskPlate {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = strings.backupSectionTitle,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        text = strings.backupSectionBody,
                        style = MaterialTheme.typography.bodyMedium.copy(color = c.muted)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.primary)
                                .clickable(enabled = backupStatus !is BackupStatus.Busy) {
                                    exportLauncher.launch(suggestedFileName)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = LedgerIcons.Download,
                                contentDescription = null,
                                tint = c.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = strings.exportBackup,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.onPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                .clickable(enabled = backupStatus !is BackupStatus.Busy) {
                                    onShareBackup()
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = LedgerIcons.Share,
                                contentDescription = null,
                                tint = c.ink,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = strings.shareBackup,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.wellSurface)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .clickable(enabled = backupStatus !is BackupStatus.Busy) {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = LedgerIcons.Upload,
                            contentDescription = null,
                            tint = c.ink,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = strings.importBackup,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = c.ink,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }

                    when (backupStatus) {
                        is BackupStatus.Busy -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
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
                                )
                            )
                        }

                        is BackupStatus.Restored -> {
                            Text(
                                text = strings.backupRestoredMsg,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.income,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }

                        is BackupStatus.Error -> {
                            Text(
                                text = "${strings.backupFailedMsg}: ${backupStatus.message}",
                                style = MaterialTheme.typography.labelMedium.copy(color = c.danger)
                            )
                        }

                        is BackupStatus.Idle -> Unit
                    }
                }
            }

            // Section 2: App Updates
            DuskPlate(onClick = onOpenUpdates) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = strings.updateTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = c.ink,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "${strings.currentVersionLabel}: v${strings.formatRawDigits(BuildConfig.VERSION_NAME)}",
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
                            text = strings.checkForUpdate,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = c.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            // Section 3: Language
            DuskPlate(onClick = onToggleLanguage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = strings.languageSectionTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = c.ink,
                                fontWeight = FontWeight.SemiBold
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
}
