package com.fahim.vehicleledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahim.vehicleledger.data.SyncSessionPrefs
import com.fahim.vehicleledger.data.local.VehicleSummaryRow
import com.fahim.vehicleledger.ui.SyncUiState
import com.fahim.vehicleledger.ui.components.DuskPlate
import com.fahim.vehicleledger.ui.components.LedgerIcons
import com.fahim.vehicleledger.ui.components.LedgerSummaryBar
import com.fahim.vehicleledger.ui.i18n.AppStrings
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens

@Composable
fun HomeScreen(
    strings: AppStrings,
    vehicles: List<VehicleSummaryRow>,
    archivedCount: Int,
    syncPrefs: SyncSessionPrefs?,
    isOnline: Boolean,
    pendingSyncCount: Int,
    syncUiState: SyncUiState,
    onStatusPillClick: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddVehicle: () -> Unit,
    onOpenVehicle: (Long) -> Unit,
    onArchiveVehicle: (Long) -> Unit
) {
    val c = DuskThemeTokens.colors
    val totalCost = vehicles.sumOf { it.totalCost }
    val totalDue = vehicles.sumOf { it.totalDue }
    val totalIncome = vehicles.sumOf { it.totalIncome }
    val totalNet = totalIncome - totalCost
    var pendingArchive by remember { mutableStateOf<VehicleSummaryRow?>(null) }

    Scaffold(
        containerColor = c.background,
        topBar = {
            Column {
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.appTitle,
                        style = MaterialTheme.typography.titleLarge.copy(color = c.ink),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeaderSyncStatusPill(
                            strings = strings,
                            syncPrefs = syncPrefs,
                            isOnline = isOnline,
                            pendingSyncCount = pendingSyncCount,
                            syncUiState = syncUiState,
                            onClick = onStatusPillClick
                        )

                        ArchiveHeaderButton(
                            count = archivedCount,
                            label = strings.archiveTitle,
                            strings = strings,
                            onClick = onOpenArchive
                        )

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .border(1.dp, c.border, RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenSettings),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LedgerIcons.Settings,
                                contentDescription = strings.settingsTitle,
                                tint = c.ink,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                LedgerSummaryBar(
                    netLabel = strings.allTimeNet,
                    netValue = strings.formatMoney(totalNet),
                    costLabel = strings.totalCost,
                    costValue = strings.formatMoney(totalCost),
                    dueLabel = strings.totalDue,
                    dueValue = strings.formatMoney(totalDue),
                    incomeLabel = strings.totalIncome,
                    incomeValue = strings.formatMoney(totalIncome),
                    netValueColor = if (totalNet < 0) c.negative else c.ink
                )
            }
        },
        floatingActionButton = {
            if (vehicles.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onAddVehicle,
                    shape = RoundedCornerShape(999.dp),
                    containerColor = c.primary,
                    contentColor = c.onPrimary,
                    icon = {
                        Icon(
                            imageVector = LedgerIcons.Plus,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    text = {
                        Text(
                            text = strings.addVehicle,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        if (vehicles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.emptyVehiclesTitle,
                        style = MaterialTheme.typography.titleMedium.copy(color = c.ink)
                    )
                    Text(
                        text = strings.emptyVehiclesBody,
                        style = MaterialTheme.typography.bodyMedium.copy(color = c.muted),
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = onAddVehicle,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primary,
                            contentColor = c.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = LedgerIcons.Plus,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = strings.addVehicle,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 14.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = vehicles,
                    key = { it.id }
                ) { vehicle ->
                    VehicleCard(
                        strings = strings,
                        vehicle = vehicle,
                        onOpen = { onOpenVehicle(vehicle.id) },
                        onArchive = { pendingArchive = vehicle }
                    )
                }
            }
        }
    }

    pendingArchive?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingArchive = null },
            containerColor = c.cardSurface,
            titleContentColor = c.ink,
            textContentColor = c.inkSecondary,
            title = {
                Text(
                    text = strings.archiveDialogTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.wellSurface)
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Column {
                            Text(
                                text = target.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = target.tokenNumber,
                                style = MaterialTheme.typography.labelMedium.copy(color = c.muted)
                            )
                        }
                    }
                    Text(
                        text = strings.archiveDialogBody,
                        style = MaterialTheme.typography.bodyMedium.copy(color = c.muted)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingArchive = null }) {
                    Text(
                        text = strings.cancel,
                        color = c.inkSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onArchiveVehicle(target.id)
                        pendingArchive = null
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary
                    )
                ) {
                    Text(
                        text = strings.archive,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }
}

@Composable
private fun HeaderSyncStatusPill(
    strings: AppStrings,
    syncPrefs: SyncSessionPrefs?,
    isOnline: Boolean,
    pendingSyncCount: Int,
    syncUiState: SyncUiState,
    onClick: () -> Unit
) {
    val c = DuskThemeTokens.colors
    val isSignedIn = syncPrefs?.isSignedIn == true
    val isExpired = isSignedIn && (syncPrefs?.sessionExpired == true || syncUiState is SyncUiState.SessionExpired)
    val isSyncing = isSignedIn && syncUiState is SyncUiState.Syncing
    val isError = isSignedIn && syncUiState is SyncUiState.Error

    val label: String
    val dotColor: Color
    val textColor: Color
    when {
        !isSignedIn -> {
            label = strings.pillNoLogin
            dotColor = c.muted
            textColor = c.inkSecondary
        }
        isSyncing -> {
            label = strings.pillSyncing
            dotColor = c.primary
            textColor = c.primary
        }
        isExpired -> {
            label = strings.pillRelogin
            dotColor = c.danger
            textColor = c.danger
        }
        !isOnline || isError || pendingSyncCount > 0 -> {
            label = if (pendingSyncCount > 0) {
                strings.pillOfflineWaiting.format(strings.formatDigits(pendingSyncCount.toLong()))
            } else {
                strings.pillOffline
            }
            dotColor = c.cost
            textColor = c.cost
        }
        else -> {
            label = strings.pillOnline
            dotColor = c.income
            textColor = c.income
        }
    }

    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(c.wellSurface)
            .border(1.dp, c.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                    .size(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(dotColor)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = textColor,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ArchiveHeaderButton(
    count: Int,
    label: String,
    strings: AppStrings,
    onClick: () -> Unit
) {
    val c = DuskThemeTokens.colors
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(999.dp))
            .border(1.dp, c.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = LedgerIcons.Archive,
            contentDescription = label,
            tint = c.ink,
            modifier = Modifier.size(15.dp)
        )
        if (count > 0) {
            Text(
                text = strings.formatDigits(count.toLong()),
                style = MaterialTheme.typography.labelSmall.copy(
                    color = c.primary,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

/**
 * Vehicle card with NO avatar, clear visual separation, and consistent column order:
 *   Net (left)   |   Cost   |   Income (far right)
 * Only Archive action is available on Home (Delete lives strictly inside Archive).
 */
@Composable
private fun VehicleCard(
    strings: AppStrings,
    vehicle: VehicleSummaryRow,
    onOpen: () -> Unit,
    onArchive: () -> Unit
) {
    val c = DuskThemeTokens.colors
    DuskPlate(onClick = onOpen) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = vehicle.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = vehicle.tokenNumber,
                            style = MaterialTheme.typography.labelMedium.copy(color = c.muted),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (vehicle.note.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(c.badgeBg)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = vehicle.note,
                                    style = MaterialTheme.typography.labelSmall.copy(color = c.badgeInk),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Option 1: always show single Due capsule beside Archive (teal > 0, muted = 0)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    com.fahim.vehicleledger.ui.components.DueCapsule(
                        label = strings.due,
                        amountText = strings.formatMoney(vehicle.totalDue),
                        hasDue = vehicle.totalDue > 0L
                    )

                    // Archive only — never Delete on main list
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, c.border, RoundedCornerShape(10.dp))
                            .clickable(onClick = onArchive),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = LedgerIcons.Archive,
                            contentDescription = strings.archive,
                            tint = c.muted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                thickness = 1.dp,
                color = c.border
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = strings.net,
                        style = MaterialTheme.typography.labelSmall.copy(color = c.muted)
                    )
                    Text(
                        text = strings.formatMoney(vehicle.net),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (vehicle.net < 0) c.negative else c.ink,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = strings.cost,
                            style = MaterialTheme.typography.labelSmall.copy(color = c.muted)
                        )
                        Text(
                            text = strings.formatMoney(vehicle.totalCost),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = c.cost,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = strings.income,
                            style = MaterialTheme.typography.labelSmall.copy(color = c.muted)
                        )
                        Text(
                            text = strings.formatMoney(vehicle.totalIncome),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = c.income,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }
        }
    }
}
