package com.fahim.vehicleledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fahim.vehicleledger.data.local.DailyEntryEntity
import com.fahim.vehicleledger.data.local.VehicleSummaryRow
import com.fahim.vehicleledger.domain.DayRow
import com.fahim.vehicleledger.domain.MonthLogic
import com.fahim.vehicleledger.domain.MonthSection
import com.fahim.vehicleledger.ui.components.HairlineIconButton
import com.fahim.vehicleledger.ui.components.LedgerIcons
import com.fahim.vehicleledger.ui.components.LedgerSummaryBar
import com.fahim.vehicleledger.ui.i18n.AppStrings
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos
import java.time.LocalDate
import java.time.YearMonth

private sealed interface SheetItem {
    val key: String

    data class MonthHeader(val section: MonthSection, val expanded: Boolean) : SheetItem {
        override val key = "mh-${section.yearMonth}"
    }

    data class ColumnHeader(val yearMonth: YearMonth) : SheetItem {
        override val key = "ch-$yearMonth"
    }

    data class EntryRow(
        val row: DayRow,
        val monthCost: Long,
        val monthDue: Long,
        val monthIncome: Long
    ) : SheetItem {
        override val key = "r-${row.date.toEpochDay()}"
    }

    data class MonthSubtotal(val section: MonthSection) : SheetItem {
        override val key = "ms-${section.yearMonth}"
    }
}

/**
 * Full-height Excel-style ledger screen:
 * - No footer button or wasted chrome; fills screen edge-to-edge.
 * - No Opening Balance banner (belongs inside Edit Vehicle dialog).
 * - Consistent order everywhere: Net | Cost | Due | Income, columns Date | Cost | Due | Income.
 * - Single-state Expand all / Collapse all toggle (current month always stays expanded).
 * - Auto-scrolls directly to Today on first open + Today jump button anytime.
 * - Debounced auto-save on input, immediate flush on focus loss or leaving screen.
 */
@Composable
fun VehicleSheetScreen(
    strings: AppStrings,
    vehicle: VehicleSummaryRow,
    entries: List<DailyEntryEntity>,
    today: LocalDate,
    onBack: () -> Unit,
    onEditVehicle: () -> Unit,
    onCostChanged: (dateEpochDay: Long, newCost: Long, fallbackDue: Long, fallbackIncome: Long) -> Unit,
    onDueChanged: (dateEpochDay: Long, newDue: Long, fallbackCost: Long, fallbackIncome: Long) -> Unit,
    onIncomeChanged: (dateEpochDay: Long, newIncome: Long, fallbackCost: Long, fallbackDue: Long) -> Unit,
    onCellFocusLost: (dateEpochDay: Long) -> Unit,
    onFlushAll: () -> Unit
) {
    val c = DuskThemeTokens.colors
    val coroutineScope = rememberCoroutineScope()

    DisposableEffect(vehicle.id) {
        onDispose { onFlushAll() }
    }

    val entryMap = remember(entries) {
        entries.associateBy { it.dateEpochDay }
    }

    val startDate = remember(vehicle.startDateEpochDay) {
        LocalDate.ofEpochDay(vehicle.startDateEpochDay)
    }

    val sections = remember(startDate, today, entryMap) {
        MonthLogic.buildMonthSections(
            startDate = startDate,
            today = today,
            entries = entryMap
        )
    }

    // Track expansion for NON-current months. Current month is always expanded by spec.
    val expandedNonCurrent = remember(vehicle.id) { mutableStateMapOf<YearMonth, Boolean>() }
    val nonCurrentMonths = remember(sections) {
        sections.filterNot { it.isCurrentMonth }.map { it.yearMonth }
    }
    val hasNonCurrent = nonCurrentMonths.isNotEmpty()
    val allNonCurrentExpanded = hasNonCurrent && nonCurrentMonths.all { expandedNonCurrent[it] == true }

    // Flatten visible sections into LazyColumn items
    val flatItems = remember(sections, expandedNonCurrent.toMap()) {
        val list = ArrayList<SheetItem>(sections.size * 4 + 35)
        for (section in sections) {
            val isExpanded = section.isCurrentMonth || (expandedNonCurrent[section.yearMonth] == true)
            list.add(SheetItem.MonthHeader(section, isExpanded))
            if (isExpanded) {
                list.add(SheetItem.ColumnHeader(section.yearMonth))
                for (row in section.rows) {
                    list.add(SheetItem.EntryRow(row, section.totalCost, section.totalDue, section.totalIncome))
                }
                list.add(SheetItem.MonthSubtotal(section))
            }
        }
        list
    }

    val todayIndex = remember(flatItems) {
        flatItems.indexOfFirst { it is SheetItem.EntryRow && it.row.isToday }
    }

    val listState = rememberLazyListState()
    var didInitialScroll by remember(vehicle.id) { mutableStateOf(false) }
    var selectedEpochDay by remember(vehicle.id, today) { mutableStateOf(today.toEpochDay()) }
    var pendingFocusToday by remember(vehicle.id) { mutableStateOf(false) }

    LaunchedEffect(vehicle.id, todayIndex) {
        if (!didInitialScroll && todayIndex >= 0) {
            selectedEpochDay = today.toEpochDay()
            val target = (todayIndex - 2).coerceAtLeast(0)
            listState.scrollToItem(target)
            didInitialScroll = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top Bar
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
                    onFlushAll()
                    onBack()
                }
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = vehicle.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = c.ink,
                        fontWeight = FontWeight.Bold
                    ),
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

            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, c.border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onEditVehicle)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = LedgerIcons.Edit,
                    contentDescription = strings.edit,
                    tint = c.ink,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = strings.edit,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = c.ink,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        // Summary bar — exact same order as Home and columns: Net | Cost | Due | Income
        LedgerSummaryBar(
            netLabel = strings.net,
            netValue = strings.formatMoney(vehicle.net),
            costLabel = strings.cost,
            costValue = strings.formatMoney(vehicle.totalCost),
            dueLabel = strings.due,
            dueValue = strings.formatMoney(vehicle.totalDue),
            incomeLabel = strings.income,
            incomeValue = strings.formatMoney(vehicle.totalIncome),
            compact = true,
            netValueColor = if (vehicle.net < 0) c.negative else c.ink
        )

        // Utility strip: Single-state Expand/Collapse toggle + Today jump pill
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
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (hasNonCurrent) {
                Text(
                    text = if (allNonCurrentExpanded) strings.collapseAll else strings.expandAll,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = c.primary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val targetState = !allNonCurrentExpanded
                            nonCurrentMonths.forEach { ym ->
                                expandedNonCurrent[ym] = targetState
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            } else {
                Text(
                    text = strings.formatMonthYear(sections.firstOrNull()?.yearMonth ?: YearMonth.from(today)),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = c.muted,
                        fontWeight = FontWeight.Medium
                    )
                )
            }

            if (todayIndex >= 0) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selectedEpochDay == today.toEpochDay()) c.badgeBg else Color.Transparent)
                        .border(1.dp, if (selectedEpochDay == today.toEpochDay()) c.primary else c.border, RoundedCornerShape(999.dp))
                        .clickable {
                            selectedEpochDay = today.toEpochDay()
                            pendingFocusToday = true
                            coroutineScope.launch {
                                listState.animateScrollToItem((todayIndex - 2).coerceAtLeast(0))
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = LedgerIcons.Target,
                        contentDescription = null,
                        tint = if (selectedEpochDay == today.toEpochDay()) c.primary else c.ink,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = strings.today,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (selectedEpochDay == today.toEpochDay()) c.primary else c.ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }

        // Full-height Excel-style scrollable ledger
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            items(
                count = flatItems.size,
                key = { flatItems[it].key },
                contentType = { flatItems[it]::class.simpleName }
            ) { index ->
                when (val item = flatItems[index]) {
                    is SheetItem.MonthHeader -> {
                        MonthHeaderRow(
                            strings = strings,
                            section = item.section,
                            expanded = item.expanded,
                            collapsible = !item.section.isCurrentMonth,
                            onToggle = {
                                if (!item.section.isCurrentMonth) {
                                    expandedNonCurrent[item.section.yearMonth] = !item.expanded
                                }
                            }
                        )
                    }

                    is SheetItem.ColumnHeader -> {
                        SheetColumnHeader(strings = strings)
                    }

                    is SheetItem.EntryRow -> {
                        val epochDay = item.row.date.toEpochDay()
                        ExcelEntryRow(
                            strings = strings,
                            row = item.row,
                            isSelected = selectedEpochDay == epochDay,
                            requestFocusOnCost = item.row.isToday && pendingFocusToday,
                            onFocusHandled = { pendingFocusToday = false },
                            onSelect = { selectedEpochDay = epochDay },
                            onCostChange = { newCost ->
                                onCostChanged(epochDay, newCost, item.row.due, item.row.income)
                            },
                            onDueChange = { newDue ->
                                onDueChanged(epochDay, newDue, item.row.cost, item.row.income)
                            },
                            onIncomeChange = { newIncome ->
                                onIncomeChanged(epochDay, newIncome, item.row.cost, item.row.due)
                            },
                            onBlur = {
                                onCellFocusLost(epochDay)
                            }
                        )
                    }

                    is SheetItem.MonthSubtotal -> {
                        MonthSubtotalRow(
                            strings = strings,
                            section = item.section
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthHeaderRow(
    strings: AppStrings,
    section: MonthSection,
    expanded: Boolean,
    collapsible: Boolean,
    onToggle: () -> Unit
) {
    val c = DuskThemeTokens.colors
    val bg = if (section.isCurrentMonth) c.wellSurface else c.cardInset

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .let { if (collapsible) it.clickable(onClick = onToggle) else it }
            .drawBehind {
                drawLine(
                    color = c.border,
                    start = Offset(0f, size.height - 0.5f),
                    end = Offset(size.width, size.height - 0.5f),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (expanded) LedgerIcons.ChevronDown else LedgerIcons.ChevronRight,
                contentDescription = null,
                tint = if (section.isCurrentMonth) c.ink else c.muted,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = strings.formatMonthYear(section.yearMonth),
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = c.ink,
                    fontWeight = if (section.isCurrentMonth) FontWeight.Bold else FontWeight.SemiBold
                )
            )
        }

        // Consistent order: Cost / Due / Income
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = strings.formatMoney(section.totalCost),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = c.cost,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
            Text(
                text = strings.formatMoney(section.totalDue),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = c.due,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
            Text(
                text = strings.formatMoney(section.totalIncome),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = c.income,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

@Composable
private fun SheetColumnHeader(strings: AppStrings) {
    val c = DuskThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(c.headerSurface)
            .drawBehind {
                drawLine(
                    color = c.border,
                    start = Offset(0f, size.height - 0.5f),
                    end = Offset(size.width, size.height - 0.5f),
                    strokeWidth = 1.dp.toPx()
                )
            }
    ) {
        Text(
            text = strings.date,
            style = MaterialTheme.typography.labelMedium.copy(
                color = c.muted,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            modifier = Modifier
                .weight(0.95f)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )
        CellDivider()
        Text(
            text = strings.cost,
            style = MaterialTheme.typography.labelMedium.copy(
                color = c.cost,
                fontWeight = FontWeight.SemiBold
            ),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        )
        CellDivider()
        Text(
            text = strings.due,
            style = MaterialTheme.typography.labelMedium.copy(
                color = c.due,
                fontWeight = FontWeight.SemiBold
            ),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        )
        CellDivider()
        Text(
            text = strings.income,
            style = MaterialTheme.typography.labelMedium.copy(
                color = c.income,
                fontWeight = FontWeight.SemiBold
            ),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ExcelEntryRow(
    strings: AppStrings,
    row: DayRow,
    isSelected: Boolean,
    requestFocusOnCost: Boolean,
    onFocusHandled: () -> Unit,
    onSelect: () -> Unit,
    onCostChange: (Long) -> Unit,
    onDueChange: (Long) -> Unit,
    onIncomeChange: (Long) -> Unit,
    onBlur: () -> Unit
) {
    val c = DuskThemeTokens.colors
    val rowBg = when {
        row.isToday -> c.todayWash
        isSelected -> c.primary.copy(alpha = 0.08f)
        else -> c.cardSurface
    }
    val dateBg = when {
        row.isToday -> c.todayWash
        isSelected -> c.primary.copy(alpha = 0.08f)
        else -> c.cardInset
    }
    val costFocusRequester = remember { FocusRequester() }

    LaunchedEffect(requestFocusOnCost) {
        if (requestFocusOnCost) {
            withFrameNanos { }
            runCatching { costFocusRequester.requestFocus() }
            onFocusHandled()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .background(rowBg)
            .clickable(onClick = {
                onSelect()
                runCatching { costFocusRequester.requestFocus() }
            })
            .drawBehind {
                if (row.isToday || isSelected) {
                    drawRect(
                        color = c.todayRail,
                        topLeft = Offset.Zero,
                        size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height)
                    )
                }
                if (row.isToday) {
                    // Crisp top + bottom selection ring so Today stands out clearly on OLED dark screens
                    val ringColor = c.primary.copy(alpha = 0.72f)
                    drawLine(
                        color = ringColor,
                        start = Offset(0f, 0.5f),
                        end = Offset(size.width, 0.5f),
                        strokeWidth = 1.2.dp.toPx()
                    )
                    drawLine(
                        color = ringColor,
                        start = Offset(0f, size.height - 0.5f),
                        end = Offset(size.width, size.height - 0.5f),
                        strokeWidth = 1.2.dp.toPx()
                    )
                } else {
                    drawLine(
                        color = c.border,
                        start = Offset(0f, size.height - 0.5f),
                        end = Offset(size.width, size.height - 0.5f),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Non-editable Date cell (stacks date + Today label cleanly inside 4-column layout)
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .background(dateBg)
                .padding(start = 10.dp, end = 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = strings.formatDayShort(row.date),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 14.sp,
                    color = if (row.isToday || isSelected) c.ink else c.muted,
                    fontWeight = if (row.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                softWrap = false
            )
            if (row.isToday) {
                Text(
                    text = strings.today,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        color = c.primary,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        CellDivider()

        // Cost editable cell
        AmountCell(
            strings = strings,
            amount = row.cost,
            accentColor = c.cost,
            imeAction = ImeAction.Next,
            onFocused = onSelect,
            onAmountChange = onCostChange,
            onBlur = onBlur,
            focusRequester = costFocusRequester,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        CellDivider()

        // Due editable cell
        AmountCell(
            strings = strings,
            amount = row.due,
            accentColor = c.due,
            imeAction = ImeAction.Next,
            onFocused = onSelect,
            onAmountChange = onDueChange,
            onBlur = onBlur,
            focusRequester = null,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )

        CellDivider()

        // Income editable cell
        AmountCell(
            strings = strings,
            amount = row.income,
            accentColor = c.income,
            imeAction = ImeAction.Done,
            onFocused = onSelect,
            onAmountChange = onIncomeChange,
            onBlur = onBlur,
            focusRequester = null,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun AmountCell(
    strings: AppStrings,
    amount: Long,
    accentColor: Color,
    imeAction: ImeAction,
    onFocused: () -> Unit,
    onAmountChange: (Long) -> Unit,
    onBlur: () -> Unit,
    focusRequester: FocusRequester?,
    modifier: Modifier = Modifier
) {
    val c = DuskThemeTokens.colors
    var isFocused by remember { mutableStateOf(false) }
    var fieldValue by remember {
        val initial = if (amount > 0L) strings.formatDigits(amount) else ""
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }

    // Sync from DB/language ONLY when cell is not actively focused (prevents cursor jumps during autosave)
    LaunchedEffect(amount, isFocused, strings.language) {
        if (!isFocused) {
            val formatted = if (amount > 0L) strings.formatDigits(amount) else ""
            if (fieldValue.text != formatted) {
                fieldValue = TextFieldValue(formatted, TextRange(formatted.length))
            }
        }
    }

    Box(
        modifier = modifier
            .let {
                if (isFocused) {
                    it.background(c.primary.copy(alpha = 0.08f))
                } else {
                    it
                }
            }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        BasicTextField(
            value = fieldValue,
            onValueChange = { incoming ->
                val sanitized = MonthLogic.sanitizeDigits(incoming.text)
                fieldValue = TextFieldValue(sanitized, TextRange(sanitized.length))
                onAmountChange(MonthLogic.parseWholeAmount(sanitized))
            },
            singleLine = true,
            textStyle = TextStyle(
                color = if (fieldValue.text.isEmpty()) c.muted else accentColor,
                fontSize = 12.5.sp,
                fontWeight = if (fieldValue.text.isEmpty()) FontWeight.Normal else FontWeight.SemiBold,
                textAlign = TextAlign.End,
                fontFeatureSettings = "tnum"
            ),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = imeAction
            ),
            cursorBrush = SolidColor(c.primary),
            modifier = Modifier
                .fillMaxWidth()
                .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }
                .onFocusChanged { focusState ->
                    val gained = focusState.isFocused
                    if (!isFocused && gained) {
                        onFocused()
                        // Switch to clean ASCII digits once on focus for effortless editing
                        val raw = if (amount > 0L) amount.toString() else ""
                        fieldValue = TextFieldValue(raw, TextRange(raw.length))
                    } else if (isFocused && !gained) {
                        onBlur()
                    }
                    isFocused = gained
                },
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (fieldValue.text.isEmpty() && !isFocused) {
                        Text(
                            text = "—",
                            color = c.muted.copy(alpha = 0.55f),
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.End
                        )
                    }
                    innerTextField()
                }
            }
        )
    }
}

@Composable
private fun MonthSubtotalRow(
    strings: AppStrings,
    section: MonthSection
) {
    val c = DuskThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(c.wellSurface)
            .drawBehind {
                drawLine(
                    color = c.border,
                    start = Offset(0f, size.height - 0.5f),
                    end = Offset(size.width, size.height - 0.5f),
                    strokeWidth = 1.dp.toPx()
                )
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = strings.monthTotal,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                color = c.ink,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .weight(0.95f)
                .padding(horizontal = 10.dp, vertical = 10.dp)
        )
        CellDivider()
        Text(
            text = strings.formatMoney(section.totalCost),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                color = c.cost,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 10.dp)
        )
        CellDivider()
        Text(
            text = strings.formatMoney(section.totalDue),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                color = c.due,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 10.dp)
        )
        CellDivider()
        Text(
            text = strings.formatMoney(section.totalIncome),
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                color = c.income,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 10.dp)
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
private fun CellDivider() {
    val c = DuskThemeTokens.colors
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(c.border)
    )
}
