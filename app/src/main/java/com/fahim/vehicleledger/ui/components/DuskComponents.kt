package com.fahim.vehicleledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens

/**
 * Hallmark Dusk elevated plate: crisp border + subtle lit top edge in dark mode,
 * bone-well white plate in light mode.
 */
@Composable
fun DuskPlate(
    modifier: Modifier = Modifier,
    radius: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = DuskThemeTokens.colors
    val shape = RoundedCornerShape(radius)
    val baseModifier = modifier
        .clip(shape)
        .background(c.cardSurface)
        .border(1.dp, c.cardBorder, shape)
        .drawBehind {
            // Subtle lit top rim (signature Dusk smoked-glass edge)
            if (c.isDark) {
                drawLine(
                    color = c.cardTopHighlight,
                    start = Offset(radius.toPx() * 0.6f, 0.5f),
                    end = Offset(size.width - radius.toPx() * 0.6f, 0.5f),
                    strokeWidth = 1.dp.toPx()
                )
            }
        }
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Column(modifier = baseModifier, content = content)
}

/**
 * Small crisp hairline-outlined icon button (34dp visual, 40dp comfortable tap).
 */
@Composable
fun HairlineIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = DuskThemeTokens.colors.ink,
    borderColor: Color = DuskThemeTokens.colors.border,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Language pill toggle (EN <-> বাংলা) shared in top bars.
 */
@Composable
fun LanguagePill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = DuskThemeTokens.colors
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(999.dp))
            .border(1.dp, c.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                color = c.ink
            )
        )
    }
}

/**
 * Consistent summary bar order app-wide:
 *   Left: Net    |    Right: Cost  |  Due  |  Income
 * Matches the Excel sheet column order (Date | Cost | Due | Income) so the eye never flips.
 */
@Composable
fun LedgerSummaryBar(
    netLabel: String,
    netValue: String,
    costLabel: String,
    costValue: String,
    dueLabel: String,
    dueValue: String,
    incomeLabel: String,
    incomeValue: String,
    compact: Boolean = false,
    netValueColor: Color = DuskThemeTokens.colors.ink,
    modifier: Modifier = Modifier
) {
    val c = DuskThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(c.wellSurface)
            .drawBehind {
                drawLine(
                    color = c.border,
                    start = Offset(0f, size.height - 0.5f),
                    end = Offset(size.width, size.height - 0.5f),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(modifier = Modifier.padding(end = 8.dp)) {
            Text(
                text = netLabel,
                style = MaterialTheme.typography.labelSmall.copy(color = c.muted),
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = netValue,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (compact) 16.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = netValueColor,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                softWrap = false
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            SummaryMetric(label = costLabel, value = costValue, color = c.cost)
            SummaryMetric(label = dueLabel, value = dueValue, color = c.due)
            SummaryMetric(label = incomeLabel, value = incomeValue, color = c.income)
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    color: Color
) {
    val c = DuskThemeTokens.colors
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = c.muted),
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Single Due capsule shared across active and archived vehicle cards.
 * Always shown (Option 1 + B): Sage Green 29dp pill, soft faded Sage when due == 0.
 */
@Composable
fun DueCapsule(
    label: String,
    amountText: String,
    hasDue: Boolean,
    modifier: Modifier = Modifier
) {
    val c = DuskThemeTokens.colors
    val sage = c.dueCapsule
    val bgAlpha = when {
        hasDue && c.isDark -> 0.12f
        hasDue -> 0.09f
        c.isDark -> 0.06f
        else -> 0.04f
    }
    val borderAlpha = when {
        hasDue && c.isDark -> 0.38f
        hasDue -> 0.32f
        c.isDark -> 0.20f
        else -> 0.18f
    }
    val contentColor = if (hasDue) sage else sage.copy(alpha = 0.68f)

    Row(
        modifier = modifier
            .height(29.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(sage.copy(alpha = bgAlpha))
            .border(1.dp, sage.copy(alpha = borderAlpha), RoundedCornerShape(999.dp))
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                lineHeight = 14.sp,
                color = contentColor,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = amountText,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                lineHeight = 14.sp,
                color = contentColor,
                fontWeight = if (hasDue) FontWeight.Bold else FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}
