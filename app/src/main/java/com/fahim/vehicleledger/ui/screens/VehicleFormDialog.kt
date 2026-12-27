package com.fahim.vehicleledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fahim.vehicleledger.data.local.VehicleSummaryRow
import com.fahim.vehicleledger.domain.MonthLogic
import com.fahim.vehicleledger.ui.components.LedgerIcons
import com.fahim.vehicleledger.ui.i18n.AppStrings
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens

@Composable
fun VehicleFormDialog(
    strings: AppStrings,
    existing: VehicleSummaryRow?,
    onDismiss: () -> Unit,
    onSave: (name: String, token: String, note: String, openingCost: Long, openingIncome: Long) -> Unit
) {
    val c = DuskThemeTokens.colors
    val isEditing = existing != null
    val openingLocked = existing?.hasDailyData == true

    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var token by remember(existing?.id) { mutableStateOf(existing?.tokenNumber.orEmpty()) }
    var note by remember(existing?.id) { mutableStateOf(existing?.note.orEmpty()) }
    var openingCostText by remember(existing?.id) {
        mutableStateOf(
            if (existing != null && existing.openingCost > 0L) existing.openingCost.toString() else ""
        )
    }
    var openingIncomeText by remember(existing?.id) {
        mutableStateOf(
            if (existing != null && existing.openingIncome > 0L) existing.openingIncome.toString() else ""
        )
    }
    var triedSubmit by remember { mutableStateOf(false) }

    val nameError = triedSubmit && name.isBlank()
    val tokenError = triedSubmit && token.isBlank()

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.primary,
        unfocusedBorderColor = c.border,
        disabledBorderColor = c.border,
        focusedTextColor = c.ink,
        unfocusedTextColor = c.ink,
        disabledTextColor = c.muted,
        focusedLabelColor = c.primary,
        unfocusedLabelColor = c.muted,
        disabledLabelColor = c.muted,
        focusedContainerColor = c.inputSurface,
        unfocusedContainerColor = c.inputSurface,
        disabledContainerColor = c.disabledBg,
        cursorColor = c.primary
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(c.cardSurface)
                .border(1.dp, c.cardBorder, RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isEditing) strings.editVehicle else strings.addVehicle,
                style = MaterialTheme.typography.titleLarge.copy(color = c.ink)
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(strings.nameLabel) },
                isError = nameError,
                supportingText = if (nameError) {
                    { Text(strings.requiredError) }
                } else null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text(strings.tokenLabel) },
                isError = tokenError,
                supportingText = if (tokenError) {
                    { Text(strings.requiredError) }
                } else null,
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(strings.noteLabel) },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Opening balance section (disabled completely once daily entries exist)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.wellSurface)
                    .border(1.dp, c.border, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (openingLocked) {
                        Icon(
                            imageVector = LedgerIcons.Lock,
                            contentDescription = null,
                            tint = c.muted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = strings.openingSectionLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (openingLocked) c.muted else c.inkSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                if (openingLocked) {
                    Text(
                        text = strings.openingLockedHint,
                        style = MaterialTheme.typography.labelSmall.copy(color = c.muted)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = openingCostText,
                        onValueChange = { openingCostText = MonthLogic.sanitizeDigits(it) },
                        label = { Text(strings.openingCostLabel) },
                        enabled = !openingLocked,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedTextField(
                        value = openingIncomeText,
                        onValueChange = { openingIncomeText = MonthLogic.sanitizeDigits(it) },
                        label = { Text(strings.openingIncomeLabel) },
                        enabled = !openingLocked,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = strings.cancel,
                        color = c.muted,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.size(8.dp))

                Button(
                    onClick = {
                        triedSubmit = true
                        if (name.isNotBlank() && token.isNotBlank()) {
                            onSave(
                                name.trim(),
                                token.trim(),
                                note.trim(),
                                MonthLogic.parseWholeAmount(openingCostText),
                                MonthLogic.parseWholeAmount(openingIncomeText)
                            )
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.primary,
                        contentColor = c.onPrimary
                    )
                ) {
                    Text(
                        text = strings.save,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
