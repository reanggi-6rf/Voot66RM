package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MiniPcTab
import com.example.ui.ToolkitViewModel
import com.example.ui.screens.minipc.AlarmsPanel
import com.example.ui.screens.minipc.ApkInstallerPanel
import com.example.ui.screens.minipc.CalcAndCryptoPanel
import com.example.ui.screens.minipc.GalleryPanel
import com.example.ui.screens.minipc.GitClonePanel
import com.example.ui.screens.minipc.HardwarePanel
import com.example.ui.screens.minipc.MediaPlayerPanel
import com.example.ui.screens.minipc.MiniBrowserPanel
import com.example.ui.screens.minipc.MiniServerPanel
import com.example.ui.screens.minipc.RunnersPanel
import com.example.ui.screens.minipc.SocketChatPanel

@Composable
fun MiniPcHubScreen(
    viewModel: ToolkitViewModel,
    onOpenFolderInFiles: (String) -> Unit
) {
    val selectedTab by viewModel.selectedMiniPcTab.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniPcTab.entries.forEach { tab ->
                val icon = when (tab) {
                    MiniPcTab.BROWSER -> Icons.Rounded.Language
                    MiniPcTab.RUNNERS -> Icons.Rounded.Code
                    MiniPcTab.GIT -> Icons.Rounded.CloudDownload
                    MiniPcTab.CALC_CRYPTO -> Icons.Rounded.Calculate
                    MiniPcTab.HARDWARE -> Icons.Rounded.Sensors
                    MiniPcTab.MEDIA -> Icons.Rounded.MusicNote
                    MiniPcTab.GALLERY -> Icons.Rounded.PhotoLibrary
                    MiniPcTab.ALARMS -> Icons.Rounded.Alarm
                    MiniPcTab.SERVER -> Icons.Rounded.Dns
                    MiniPcTab.SOCKET -> Icons.Rounded.Chat
                    MiniPcTab.APK -> Icons.Rounded.Android
                }
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { viewModel.selectMiniPcTab(tab) },
                    modifier = Modifier.testTag("minipc_tab_${tab.name.lowercase()}"),
                    label = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                    leadingIcon = { Icon(icon, contentDescription = null) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }

        when (selectedTab) {
            MiniPcTab.BROWSER -> MiniBrowserPanel(viewModel)
            MiniPcTab.RUNNERS -> RunnersPanel(viewModel)
            MiniPcTab.GIT -> GitClonePanel(viewModel, onOpenRepoInFiles = onOpenFolderInFiles)
            MiniPcTab.CALC_CRYPTO -> CalcAndCryptoPanel(viewModel)
            MiniPcTab.HARDWARE -> HardwarePanel(viewModel)
            MiniPcTab.MEDIA -> MediaPlayerPanel(viewModel)
            MiniPcTab.GALLERY -> GalleryPanel(viewModel)
            MiniPcTab.ALARMS -> AlarmsPanel(viewModel)
            MiniPcTab.SERVER -> MiniServerPanel(
                viewModel = viewModel,
                onOpenInBrowser = { url ->
                    viewModel.queueBrowserUrl(url)
                    viewModel.selectMiniPcTab(MiniPcTab.BROWSER)
                }
            )
            MiniPcTab.SOCKET -> SocketChatPanel(viewModel)
            MiniPcTab.APK -> ApkInstallerPanel(viewModel)
        }
    }
}
