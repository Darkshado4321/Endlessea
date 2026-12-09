package dev.endlesssea.app.ui.analytics

import dev.endlesssea.app.ui.common.safeLaunch

import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.endlesssea.core.model.DownloadStatus
import dev.endlesssea.data.db.DownloadTaskEntity
import dev.endlesssea.data.db.DownloadsDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

enum class AnalyticsChartMode {
    BAR,
    LINE,
}

enum class StorageSliceRole {
    COMPLETED_MEDIA,
    INCOMPLETE_SEGMENTS,
    SUBTITLES_AND_CACHE,
    OTHER_DEVICE,
}

data class StorageSlice(
    val label: String,
    val bytes: Long,
    val role: StorageSliceRole,
)

data class DailyDownloadStat(
    val dayLabel: String,
    val dayStartMs: Long,
    val count: Int,
    val totalMegabytes: Float,
)

data class ServerUsageStat(
    val server: String,
    val count: Int,
    val totalBytes: Long,
)

data class LocalAnalyticsUiState(
    val loading: Boolean = true,
    val windowDays: Int = 7,
    val chartMode: AnalyticsChartMode = AnalyticsChartMode.BAR,
    val storageSlices: List<StorageSlice> = emptyList(),
    val freeDeviceBytes: Long = 0L,
    val totalDeviceBytes: Long = 0L,
    val appUsedBytes: Long = 0L,
    val trendBuckets: List<DailyDownloadStat> = emptyList(),
    val selectedPeriodTotalCount: Int = 0,
    val selectedPeriodTotalMb: Float = 0f,
    val totalCompletedCount: Int = 0,
    val successRatePct: Int = 100,
    val topServers: List<ServerUsageStat> = emptyList(),
)

@HiltViewModel
class LocalAnalyticsViewModel @Inject constructor(
    private val downloadsDao: DownloadsDao,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private var cachedTasks: List<DownloadTaskEntity> = emptyList()
    private val _uiState = MutableStateFlow(LocalAnalyticsUiState())
    val uiState: StateFlow<LocalAnalyticsUiState> = _uiState

    init {
        refresh()
    }

    fun setWindowDays(days: Int) {
        val safeDays = days.coerceIn(7, 30)
        val buckets = computeDownloadTrendBuckets(cachedTasks, safeDays)
        _uiState.update {
            it.copy(
                windowDays = safeDays,
                trendBuckets = buckets,
                selectedPeriodTotalCount = buckets.sumOf { b -> b.count },
                selectedPeriodTotalMb = buckets.sumOf { b -> b.totalMegabytes.toDouble() }.toFloat(),
            )
        }
    }

    fun toggleChartMode() {
        _uiState.update {
            val next = if (it.chartMode == AnalyticsChartMode.BAR) AnalyticsChartMode.LINE else AnalyticsChartMode.BAR
            it.copy(chartMode = next)
        }
    }

    fun refresh() {
        safeLaunch {
            _uiState.update { it.copy(loading = true) }
            val tasks = withContext(Dispatchers.IO) {
                runCatching { downloadsDao.observeAllOrdered().first() }.getOrDefault(emptyList())
            }
            cachedTasks = tasks

            val diskStats = withContext(Dispatchers.IO) { computeDiskStats(tasks) }
            val windowDays = _uiState.value.windowDays
            val buckets = computeDownloadTrendBuckets(tasks, windowDays)
            val completedCount = tasks.count { it.status == DownloadStatus.COMPLETED.name }
            val topServers = tasks
                .filter { it.status == DownloadStatus.COMPLETED.name || it.totalBytes > 0L }
                .groupBy { it.server.ifBlank { "Direct" } }
                .map { (srv, list) ->
                    ServerUsageStat(
                        server = srv,
                        count = list.size,
                        totalBytes = list.sumOf { it.totalBytes.coerceAtLeast(0L) },
                    )
                }
                .sortedByDescending { it.totalBytes.coerceAtLeast(it.count.toLong()) }
                .take(5)

            _uiState.update {
                it.copy(
                    loading = false,
                    storageSlices = diskStats.slices,
                    freeDeviceBytes = diskStats.freeBytes,
                    totalDeviceBytes = diskStats.totalBytes,
                    appUsedBytes = diskStats.appUsedBytes,
                    trendBuckets = buckets,
                    selectedPeriodTotalCount = buckets.sumOf { b -> b.count },
                    selectedPeriodTotalMb = buckets.sumOf { b -> b.totalMegabytes.toDouble() }.toFloat(),
                    totalCompletedCount = completedCount,
                    successRatePct = computeSuccessRatePct(tasks),
                    topServers = topServers,
                )
            }
        }
    }

    private data class DiskMetrics(
        val slices: List<StorageSlice>,
        val freeBytes: Long,
        val totalBytes: Long,
        val appUsedBytes: Long,
    )

    private fun computeDiskStats(tasks: List<DownloadTaskEntity>): DiskMetrics {
        val targetRoot = context.getExternalFilesDir(null) ?: context.filesDir ?: Environment.getDataDirectory()
        val statFs = runCatching { StatFs(targetRoot.absolutePath) }.getOrNull()
        val totalDevice = statFs?.totalBytes ?: 0L
        val freeDevice = statFs?.availableBytes ?: 0L

        val completedMediaBytes = tasks
            .filter { it.status == DownloadStatus.COMPLETED.name }
            .sumOf { it.totalBytes.coerceAtLeast(0L) }

        val tempDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "EndlessSea")
        val partialBytes = folderSize(tempDir) { f ->
            f.name.endsWith(".part", true) || f.parentFile?.name == "download_segments"
        }.coerceAtLeast(0L)

        val subtitlesDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "subtitles")
        val subsAndCacheBytes = (folderSize(subtitlesDir) + folderSize(context.cacheDir)).coerceAtLeast(0L)

        val appTotal = completedMediaBytes + partialBytes + subsAndCacheBytes
        val otherUsed = (totalDevice - freeDevice - appTotal).coerceAtLeast(0L)

        val slices = buildList {
            if (completedMediaBytes > 0L) add(StorageSlice("Vidéos terminées", completedMediaBytes, StorageSliceRole.COMPLETED_MEDIA))
            if (partialBytes > 0L) add(StorageSlice("Segments / .part", partialBytes, StorageSliceRole.INCOMPLETE_SEGMENTS))
            if (subsAndCacheBytes > 0L) add(StorageSlice("Sous-titres & cache", subsAndCacheBytes, StorageSliceRole.SUBTITLES_AND_CACHE))
            if (otherUsed > 0L) add(StorageSlice("Système & autres", otherUsed, StorageSliceRole.OTHER_DEVICE))
        }.ifEmpty {
            listOf(StorageSlice("Aucun média local", 1L, StorageSliceRole.OTHER_DEVICE))
        }

        return DiskMetrics(
            slices = slices,
            freeBytes = freeDevice,
            totalBytes = totalDevice,
            appUsedBytes = appTotal,
        )
    }

    private fun folderSize(dir: File?, filter: (File) -> Boolean = { true }): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile && filter(file)) {
                total += file.length().coerceAtLeast(0L)
            }
        }
        return total
    }

    companion object {
        fun computeDownloadTrendBuckets(
            tasks: List<DownloadTaskEntity>,
            windowDays: Int,
            nowMs: Long = System.currentTimeMillis(),
        ): List<DailyDownloadStat> {
            val safeDays = windowDays.coerceIn(1, 90)
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, -(safeDays - 1))
            }
            val fmt = SimpleDateFormat("dd/MM", Locale.FRANCE)
            val dayStarts = LongArray(safeDays) { idx ->
                val start = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, 1)
                start
            }
            val dayMs = 24L * 60L * 60L * 1000L

            return dayStarts.map { start ->
                val end = start + dayMs
                val dayTasks = tasks.filter { task ->
                    val ts = if (task.status == DownloadStatus.COMPLETED.name && task.updatedAt > 0L) {
                        task.updatedAt
                    } else {
                        task.createdAt
                    }
                    ts in start until end
                }
                val bytes = dayTasks.sumOf { it.totalBytes.coerceAtLeast(0L) }
                DailyDownloadStat(
                    dayLabel = fmt.format(Date(start)),
                    dayStartMs = start,
                    count = dayTasks.size,
                    totalMegabytes = (bytes / (1024f * 1024f)),
                )
            }
        }

        fun computeSuccessRatePct(tasks: List<DownloadTaskEntity>): Int {
            val terminal = tasks.filter {
                it.status == DownloadStatus.COMPLETED.name || it.status == DownloadStatus.FAILED.name
            }
            if (terminal.isEmpty()) return 100
            val ok = terminal.count { it.status == DownloadStatus.COMPLETED.name }
            return ((ok * 100f) / terminal.size).toInt().coerceIn(0, 100)
        }
    }
}
