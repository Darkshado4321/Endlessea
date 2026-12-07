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
import dev.endlesssea.app.ui.components.GlassCard
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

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
    val monthTitle = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH))
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.FRENCH) else it.toString() }
    val weekdayLabels = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")

    GlassCard(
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
                            !cell.inMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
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
                        text = selectedDate.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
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
