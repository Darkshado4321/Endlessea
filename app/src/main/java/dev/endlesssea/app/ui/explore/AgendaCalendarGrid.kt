package dev.endlesssea.app.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.tracking.AiringSlot
import dev.endlesssea.app.ui.components.EsTonalCard
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

// §optimisation : DateTimeFormatter est immuable & thread-safe ; on les hoist
// en top-level pour éviter une allocation (ofPattern est coûteuse) à chaque
// recomposition de la grille.
private val MONTH_TITLE_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)
private val FULL_DATE_FMT = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
private val RANGE_FMT = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)

data class CalendarDayCell(
    val date: LocalDate,
    val inMonth: Boolean,
    val count: Int,
    val isToday: Boolean,
    val isSelected: Boolean,
)

fun buildMonthGrid(
    month: YearMonth,
    slots: List<AiringSlot>,
    today: LocalDate = LocalDate.now(),
    selected: LocalDate? = null,
    zone: ZoneId = ZoneId.systemDefault(),
): List<CalendarDayCell> {
    val countsByDate = slots.groupingBy { slot ->
        Instant.ofEpochSecond(slot.airingAtEpochSec).atZone(zone).toLocalDate()
    }.eachCount()

    val firstOfMonth = month.atDay(1)
    val lastOfMonth = month.atEndOfMonth()
    val gridStart = firstOfMonth.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val gridEnd = lastOfMonth.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

    val cells = mutableListOf<CalendarDayCell>()
    var cursor = gridStart
    while (!cursor.isAfter(gridEnd)) {
        cells += CalendarDayCell(
            date = cursor,
            inMonth = cursor.month == month.month && cursor.year == month.year,
            count = countsByDate[cursor] ?: 0,
            isToday = cursor == today,
            isSelected = cursor == selected,
        )
        cursor = cursor.plusDays(1)
    }
    return cells
}

fun filterSlotsForDate(
    slots: List<AiringSlot>,
    selectedDate: LocalDate?,
    zone: ZoneId = ZoneId.systemDefault(),
): List<AiringSlot> {
    if (selectedDate == null) return slots
    return slots.filter { slot ->
        Instant.ofEpochSecond(slot.airingAtEpochSec).atZone(zone).toLocalDate() == selectedDate
    }
}

@Composable
internal fun MonthlyScheduleCalendar(
    month: YearMonth,
    selectedDate: LocalDate?,
    slots: List<AiringSlot>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cells = buildMonthGrid(month = month, slots = slots, selected = selectedDate)
    val monthTitle = month.format(MONTH_TITLE_FMT)
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.FRENCH) else it.toString() }
    val weekdayLabels = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")

    EsTonalCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("agenda_monthly_calendar"),
        cornerRadius = 22.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onPreviousMonth,
                    modifier = Modifier.defaultMinSize(48.dp, 48.dp).testTag("agenda_prev_month"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = t("Mois précédent"),
                    )
                }
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(
                    onClick = onNextMonth,
                    modifier = Modifier.defaultMinSize(48.dp, 48.dp).testTag("agenda_next_month"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = t("Mois suivant"),
                    )
                }
            }

            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                weekdayLabels.forEach { day ->
                    Text(
                        text = day,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            cells.chunked(7).forEach { week ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    week.forEach { cell ->
                        val bgColor = when {
                            cell.isSelected -> MaterialTheme.colorScheme.primary
                            cell.isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            cell.count > 0 && cell.inMonth -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            else -> Color.Transparent
                        }
                        val fgColor = when {
                            cell.isSelected -> MaterialTheme.colorScheme.onPrimary
                            !cell.inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                            cell.isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bgColor)
                                .then(
                                    if (cell.isToday && !cell.isSelected) {
                                        Modifier.border(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                            RoundedCornerShape(12.dp),
                                        )
                                    } else Modifier,
                                )
                                .testTag("calendar_day_${cell.date}")
                                .clickable {
                                    onSelectDate(if (cell.isSelected) null else cell.date)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = cell.date.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (cell.isToday || cell.isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = fgColor,
                                )
                                if (cell.count > 0) {
                                    Spacer(Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (cell.isSelected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.primary,
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (selectedDate != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedDate.format(FULL_DATE_FMT)
                            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.FRENCH) else it.toString() },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(
                        onClick = { onSelectDate(null) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("calendar_clear_date"),
                    ) {
                        Text(t("Tout le mois"))
                    }
                }
            }
        }
    }
}

data class WeekDayCell(
    val date: LocalDate,
    val count: Int,
    val libraryCount: Int,
    val isToday: Boolean,
    val isSelected: Boolean,
)

fun buildWeekDays(
    anchorDate: LocalDate,
    slots: List<AiringSlot>,
    today: LocalDate = LocalDate.now(),
    selected: LocalDate? = null,
    zone: ZoneId = ZoneId.systemDefault(),
): List<WeekDayCell> {
    val weekStart = anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val grouped = slots.groupBy { slot ->
        Instant.ofEpochSecond(slot.airingAtEpochSec).atZone(zone).toLocalDate()
    }
    return (0L until 7L).map { offset ->
        val day = weekStart.plusDays(offset)
        val daySlots = grouped[day].orEmpty()
        WeekDayCell(
            date = day,
            count = daySlots.size,
            libraryCount = daySlots.count { it.fromLibrary },
            isToday = day == today,
            isSelected = day == selected,
        )
    }
}

@Composable
internal fun WeeklyScheduleStrip(
    anchorDate: LocalDate,
    selectedDate: LocalDate?,
    slots: List<AiringSlot>,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onSelectDate: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val weekCells = buildWeekDays(anchorDate = anchorDate, slots = slots, selected = selectedDate)
    val weekStart = weekCells.first().date
    val weekEnd = weekCells.last().date
    val rangeFmt = RANGE_FMT
    val weekTitle = "${weekStart.format(rangeFmt)} – ${weekEnd.format(rangeFmt)}"
    val shortLabels = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")

    EsTonalCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("agenda_weekly_strip"),
        cornerRadius = 22.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onPreviousWeek,
                    modifier = Modifier.defaultMinSize(48.dp, 48.dp).testTag("agenda_prev_week"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = t("Semaine précédente"),
                    )
                }
                Text(
                    text = weekTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(
                    onClick = onNextWeek,
                    modifier = Modifier.defaultMinSize(48.dp, 48.dp).testTag("agenda_next_week"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = t("Semaine suivante"),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                weekCells.forEachIndexed { index, cell ->
                    val bgColor = when {
                        cell.isSelected -> MaterialTheme.colorScheme.primary
                        cell.isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                        cell.count > 0 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
                        else -> Color.Transparent
                    }
                    val fgColor = when {
                        cell.isSelected -> MaterialTheme.colorScheme.onPrimary
                        cell.isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 60.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bgColor)
                            .then(
                                if (cell.isToday && !cell.isSelected) {
                                    Modifier.border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                        RoundedCornerShape(14.dp),
                                    )
                                } else Modifier,
                            )
                            .testTag("week_day_${cell.date}")
                            .clickable { onSelectDate(if (cell.isSelected) null else cell.date) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = shortLabels[index],
                            style = MaterialTheme.typography.labelSmall,
                            color = fgColor.copy(alpha = 0.78f),
                        )
                        Text(
                            text = cell.date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (cell.isToday || cell.isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = fgColor,
                        )
                        if (cell.count > 0) {
                            Text(
                                text = "${cell.count}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (cell.isSelected) MaterialTheme.colorScheme.onPrimary
                                else if (cell.libraryCount > 0) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            if (selectedDate != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedDate.format(FULL_DATE_FMT)
                            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.FRENCH) else it.toString() },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(
                        onClick = { onSelectDate(null) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("week_clear_date"),
                    ) {
                        Text(t("Toute la semaine"))
                    }
                }
            }
        }
    }
}
