@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.endlesssea.app.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val PLAYER_SHEET_TABS = listOf(
    "Décodeur & HDR",
    "Upscale & FX",
    "Fluidité & Ambient",
    "Audio & Paroles",
    "HUD & Config",
)

@Composable
internal fun PlayerMoreSheet(
    viewModel: PlayerViewModel,
    initialTab: Int = 0,
    videoRotation: Int,
    onRotationRestored: (Int) -> Unit,
    onOpenButtonCustomizer: () -> Unit,
    onCaptureScreenshot: () -> Unit,
    onOpenFraming: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onOpenSkipEditor: () -> Unit,
    onOpenExternalPlayer: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, PLAYER_SHEET_TABS.lastIndex)) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.88f)
                .padding(bottom = 20.dp),
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 16.dp,
            ) {
                PLAYER_SHEET_TABS.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, maxLines = 1, softWrap = false) },
                    )
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                when (selectedTab) {
                    0 -> PlayerDecoderHdrTab(viewModel, videoRotation, onRotationRestored)
                    1 -> PlayerUpscaleFxTab(viewModel)
                    2 -> PlayerFlowAmbientTab(viewModel)
                    3 -> PlayerAudioLyricsTab(viewModel)
                    4 -> PlayerHudConfigTab(
                        viewModel = viewModel,
                        onOpenButtonCustomizer = { onDismiss(); onOpenButtonCustomizer() },
                        onCaptureScreenshot = onCaptureScreenshot,
                        onOpenFraming = { onDismiss(); onOpenFraming() },
                        onOpenPlaylist = { onDismiss(); onOpenPlaylist() },
                        onOpenSkipEditor = { onDismiss(); onOpenSkipEditor() },
                        onOpenExternalPlayer = { onDismiss(); onOpenExternalPlayer() },
                    )
                }
            }
        }
    }
}
