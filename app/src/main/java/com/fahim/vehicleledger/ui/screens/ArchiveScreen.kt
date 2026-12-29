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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahim.vehicleledger.data.local.VehicleSummaryRow
import com.fahim.vehicleledger.ui.components.DuskPlate
import com.fahim.vehicleledger.ui.components.HairlineIconButton
import com.fahim.vehicleledger.ui.components.LedgerIcons
import com.fahim.vehicleledger.ui.i18n.AppStrings
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens

@Composable
fun ArchiveScreen(
    strings: AppStrings,
    archivedVehicles: List<VehicleSummaryRow>,
    onBack: () -> Unit,
    onRestore: (Long) -> Unit,
    onDeletePermanently: (Long) -> Unit
) {
    val c = DuskThemeTokens.colors
    var pendingDelete by remember { mutableStateOf<VehicleSummaryRow?>(null) }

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
                    onClick = onBack
                )
                Column {
                    Text(
                        text = strings.archiveTitle,
                        style = MaterialTheme.typography.titleLarge.copy(color = c.ink)
                    )
                }
            }
        }
    ) { innerPadding ->
        if (archivedVehicles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = strings.emptyArchiveTitle,
                        style = MaterialTheme.typography.titleMedium.copy(color = c.ink)
                    )
                    Text(
                        text = strings.emptyArchiveBody,
                        style = MaterialTheme.typography.bodyMedium.copy(color = c.muted),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    items = archivedVehicles,
                    key = { it.id }
                ) { vehicle ->
                    ArchivedVehicleCard(
                        strings = strings,
                        vehicle = vehicle,
                        onRestore = { onRestore(vehicle.id) },
                        onRequestDelete = { pendingDelete = vehicle }
                    )
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = c.cardSurface,
            titleContentColor = c.ink,
            textContentColor = c.inkSecondary,
            title = {
                Text(
                    text = strings.deleteDialogTitle,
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
                        text = strings.deleteDialogBody,
                        style = MaterialTheme.typography.bodyMedium.copy(color = c.muted)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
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
                        onDeletePermanently(target.id)
                        pendingDelete = null
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.danger,
                        contentColor = c.cardSurface
                    )
                ) {
                    Text(
                        text = strings.deletePermanently,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }
}

@Composable
private fun ArchivedVehicleCard(
    strings: AppStrings,
    vehicle: VehicleSummaryRow,
    onRestore: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val c = DuskThemeTokens.colors
    DuskPlate {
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
                        style = MaterialTheme.typography.titleMedium.copy(color = c.ink),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = vehicle.tokenNumber,
                        style = MaterialTheme.typography.labelMedium.copy(color = c.muted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                com.fahim.vehicleledger.ui.components.DueCapsule(
                    label = strings.due,
                    amountText = strings.formatMoney(vehicle.totalDue),
                    hasDue = vehicle.totalDue > 0L
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = c.border
            )

            // Consistent order: Net | Cost | Income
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
                            fontSize = 16.sp,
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

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, c.border, RoundedCornerShape(10.dp))
                        .clickable(onClick = onRestore),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = LedgerIcons.Restore,
                        contentDescription = null,
                        tint = c.ink,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = strings.restore,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = c.ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.dangerContainer)
                        .border(1.dp, c.danger.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onRequestDelete),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = LedgerIcons.Trash,
                        contentDescription = null,
                        tint = c.danger,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = strings.delete,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = c.danger,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}
