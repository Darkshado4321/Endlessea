package dev.endlesssea.app.ui.analytics

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.endlesssea.app.i18n.t
import dev.endlesssea.app.ui.downloads.DownloadsViewModel
import dev.endlesssea.app.ui.motion.LocalAppMotion
import kotlin.math.max

@Composable
internal fun StorageDonutChart(
    slices: List<StorageSlice>,
    centerValue: String,
    centerSubtitle: String,
    modifier: Modifier = Modifier,
) {
    val motion = LocalAppMotion.current
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(motion.duration(520)),
        label = "donutSweep",
    )

    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.surfaceVariant,
    )
    fun colorFor(role: StorageSliceRole): Color = when (role) {
        StorageSliceRole.COMPLETED_MEDIA -> palette[0]
        StorageSliceRole.INCOMPLETE_SEGMENTS -> palette[1]
        StorageSliceRole.SUBTITLES_AND_CACHE -> palette[2]
        StorageSliceRole.OTHER_DEVICE -> palette[3]
    }

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val totalBytes = slices.sumOf { it.bytes.coerceAtLeast(0L) }.coerceAtLeast(1L)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(146.dp)
                    .testTag("analytics_storage_donut"),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    val strokePx = 22.dp.toPx()
                    val diameter = size.minDimension - strokePx
                    val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                    val arcSize = Size(diameter, diameter)

                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx),
                    )

                    var startAngle = -90f
                    slices.forEach { slice ->
                        val ratio = slice.bytes.toFloat() / totalBytes.toFloat()
                        val rawSweep = (ratio * 360f) * animProgress
                        val gap = if (slices.size > 1 && rawSweep > 6f) 3f else 0f
                        if (rawSweep > 0.5f) {
                            drawArc(
                                color = colorFor(slice.role),
                                startAngle = startAngle,
                                sweepAngle = (rawSweep - gap).coerceAtLeast(1f),
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                        }
                        startAngle += rawSweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = centerValue,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = centerSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                slices.forEach { slice ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colorFor(slice.role)),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = t(slice.label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sizeText = if (slice.bytes <= 1L && slice.label == "Aucun média local") {
                                "0 Mo"
                            } else {
                                DownloadsViewModel.formatBytes(slice.bytes)
                            }
                            Text(
                                text = sizeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DownloadTrendChart(
    buckets: List<DailyDownloadStat>,
    mode: AnalyticsChartMode,
    modifier: Modifier = Modifier,
) {
    val motion = LocalAppMotion.current
    val animProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(motion.duration(460)),
        label = "trendChart",
    )

    val primary = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    val maxVal = max(
        buckets.maxOfOrNull { it.totalMegabytes } ?: 0f,
        buckets.maxOfOrNull { it.count.toFloat() } ?: 1f,
    ).coerceAtLeast(1f)
    val useMegabytes = (buckets.maxOfOrNull { it.totalMegabytes } ?: 0f) > 0f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .testTag("analytics_trend_canvas"),
        ) {
            if (buckets.isEmpty()) return@Canvas
            val leftPad = 8.dp.toPx()
            val rightPad = 8.dp.toPx()
            val topPad = 12.dp.toPx()
            val bottomPad = 10.dp.toPx()
            val chartW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            // 3 horizontal grid lines
            for (g in 0..2) {
                val y = topPad + chartH * (g / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + chartW, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            val values = buckets.map { if (useMegabytes) it.totalMegabytes else it.count.toFloat() }
            val topPeak = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
            val n = values.size

            if (mode == AnalyticsChartMode.BAR) {
                val slotW = chartW / n
                val barW = (slotW * 0.56f).coerceIn(4.dp.toPx(), 24.dp.toPx())
                values.forEachIndexed { idx, value ->
                    val ratio = (value / topPeak).coerceIn(0f, 1f) * animProgress
                    val barH = (chartH * ratio).coerceAtLeast(if (value > 0f) 4.dp.toPx() else 2.dp.toPx())
                    val x = leftPad + idx * slotW + (slotW - barW) / 2f
                    val y = topPad + chartH - barH
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(primary, primaryContainer)),
                        topLeft = Offset(x, y),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                }
            } else {
                val points = values.mapIndexed { idx, value ->
                    val x = if (n == 1) leftPad + chartW / 2f else leftPad + (idx.toFloat() / (n - 1)) * chartW
                    val ratio = (value / topPeak).coerceIn(0f, 1f) * animProgress
                    val y = topPad + chartH - (chartH * ratio)
                    Offset(x, y)
                }
                val linePath = Path().apply {
                    points.forEachIndexed { i, pt ->
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                }
                val fillPath = Path().apply {
                    points.forEachIndexed { i, pt ->
                        if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                    }
                    lineTo(points.last().x, topPad + chartH)
                    lineTo(points.first().x, topPad + chartH)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(primary.copy(alpha = 0.34f), primary.copy(alpha = 0.02f)),
                    ),
                )
                drawPath(
                    path = linePath,
                    color = primary,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
                if (points.size <= 16) {
                    points.forEach { pt ->
                        drawCircle(color = primary, radius = 4.dp.toPx(), center = pt)
                    }
                }
            }
        }

        if (buckets.isNotEmpty()) {
            val firstLabel = buckets.first().dayLabel
            val midLabel = buckets[buckets.size / 2].dayLabel
            val lastLabel = buckets.last().dayLabel
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(firstLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (buckets.size >= 5) {
                    Text(midLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(lastLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(2.dp))
        Text(
            text = if (useMegabytes) {
                t("Volume journalier (Mo) · Pic : %.1f Mo".format(maxVal))
            } else {
                t("Nombre de téléchargements par jour")
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
