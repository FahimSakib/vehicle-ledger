package com.fahim.vehicleledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fahim.vehicleledger.BuildConfig
import com.fahim.vehicleledger.data.update.UpdateState
import com.fahim.vehicleledger.ui.i18n.AppStrings
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens

@Composable
fun UpdateDialog(
    strings: AppStrings,
    state: UpdateState,
    onCheck: () -> Unit,
    onDownloadAndInstall: (com.fahim.vehicleledger.data.update.ReleaseInfo) -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onInstallReady: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = DuskThemeTokens.colors

    Dialog(
        onDismissRequest = {
            if (state !is UpdateState.Downloading) onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.cardSurface)
                .border(1.dp, c.cardBorder, RoundedCornerShape(18.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.updateTitle,
                    style = MaterialTheme.typography.titleLarge.copy(color = c.ink)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(c.badgeBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "v${strings.formatRawDigits(BuildConfig.VERSION_NAME)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = c.badgeInk,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }

            when (state) {
                is UpdateState.Idle -> {
                    Text(
                        text = "${strings.currentVersionLabel}: v${strings.formatRawDigits(BuildConfig.VERSION_NAME)}",
                        style = MaterialTheme.typography.bodyMedium.copy(color = c.inkSecondary)
                    )
                }

                is UpdateState.Checking -> {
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
                            text = strings.checkingUpdate,
                            style = MaterialTheme.typography.bodyMedium.copy(color = c.inkSecondary)
                        )
                    }
                }

                is UpdateState.UpToDate -> {
                    Text(
                        text = strings.upToDate,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = c.income,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }

                is UpdateState.Available -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.wellSurface)
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${strings.updateAvailable}: ${state.release.tagName}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            if (state.release.isPrerelease) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(c.primary.copy(alpha = 0.16f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = strings.betaTag,
                                        style = MaterialTheme.typography.labelSmall.copy(color = c.primary)
                                    )
                                }
                            }
                        }
                        if (state.release.releaseNotes.isNotBlank()) {
                            Text(
                                text = state.release.releaseNotes,
                                style = MaterialTheme.typography.labelMedium.copy(color = c.muted)
                            )
                        }
                    }
                }

                is UpdateState.Downloading -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val pct = (state.progress * 100).toInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${strings.downloadingUpdate} (${state.release.tagName})",
                                style = MaterialTheme.typography.bodyMedium.copy(color = c.ink)
                            )
                            Text(
                                text = "${strings.formatDigits(pct.toLong())}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = c.primary,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                        LinearProgressIndicator(
                            progress = { state.progress },
                            color = c.primary,
                            trackColor = c.wellSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                }

                is UpdateState.PermissionRequired -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = strings.allowInstallTitle,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = c.cost,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = strings.allowInstallBody,
                            style = MaterialTheme.typography.labelMedium.copy(color = c.muted)
                        )
                    }
                }

                is UpdateState.ReadyToInstall -> {
                    Text(
                        text = "${state.release.tagName} ready.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = c.income)
                    )
                }

                is UpdateState.Error -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = strings.updateFailed,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = c.danger,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.labelSmall.copy(color = c.muted)
                        )
                    }
                }
            }

            Text(
                text = strings.updateDataSafeNote,
                style = MaterialTheme.typography.labelSmall.copy(color = c.muted)
            )

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state !is UpdateState.Downloading) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = strings.close,
                            color = c.muted,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                when (state) {
                    is UpdateState.Idle, is UpdateState.UpToDate -> {
                        Button(
                            onClick = onCheck,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.primary,
                                contentColor = c.onPrimary
                            )
                        ) {
                            Text(strings.checkForUpdate, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is UpdateState.Error -> {
                        Button(
                            onClick = onCheck,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.primary,
                                contentColor = c.onPrimary
                            )
                        ) {
                            Text(strings.retry, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is UpdateState.Available -> {
                        Button(
                            onClick = { onDownloadAndInstall(state.release) },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.primary,
                                contentColor = c.onPrimary
                            )
                        ) {
                            Text(strings.updateNow, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is UpdateState.PermissionRequired -> {
                        Button(
                            onClick = onOpenPermissionSettings,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.primary,
                                contentColor = c.onPrimary
                            )
                        ) {
                            Text(strings.openSettings, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is UpdateState.ReadyToInstall -> {
                        Button(
                            onClick = onInstallReady,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.primary,
                                contentColor = c.onPrimary
                            )
                        ) {
                            Text(strings.installNow, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is UpdateState.Checking, is UpdateState.Downloading -> Unit
                }
            }
        }
    }
}
