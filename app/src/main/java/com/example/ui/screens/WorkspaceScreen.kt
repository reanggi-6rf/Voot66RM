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
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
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
import com.example.ui.ToolkitViewModel
import com.example.ui.WorkspaceTab
import com.example.ui.screens.workspace.DiagnosticsPanel
import com.example.ui.screens.workspace.FileManagerPanel
import com.example.ui.screens.workspace.LearningCenterPanel
import com.example.ui.screens.workspace.NotesAndDbPanel
import com.example.ui.screens.workspace.ReportsAndHistoryPanel
import com.example.ui.screens.workspace.SettingsPanel

@Composable
fun WorkspaceScreen(
    viewModel: ToolkitViewModel,
    onRunCommandInTerminal: (String) -> Unit,
    onOpenBrowserUrl: (String) -> Unit = {},
    onOpenJsRunner: (String) -> Unit = {}
) {
    val selectedTab by viewModel.selectedWorkspaceTab.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WorkspaceTab.entries.forEach { tab ->
                val icon = when (tab) {
                    WorkspaceTab.FILES -> Icons.Rounded.FolderOpen
                    WorkspaceTab.NOTES -> Icons.Rounded.Storage
                    WorkspaceTab.REPORTS -> Icons.Rounded.Description
                    WorkspaceTab.LEARN -> Icons.Rounded.School
                    WorkspaceTab.LOGS -> Icons.Rounded.BugReport
                    WorkspaceTab.SETTINGS -> Icons.Rounded.Settings
                }
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { viewModel.selectWorkspaceTab(tab) },
                    modifier = Modifier.testTag("workspace_tab_${tab.name.lowercase()}"),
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
            WorkspaceTab.FILES -> FileManagerPanel(
                viewModel = viewModel,
                onOpenBrowserUrl = onOpenBrowserUrl,
                onOpenJsRunner = onOpenJsRunner
            )
            WorkspaceTab.NOTES -> NotesAndDbPanel(
                viewModel = viewModel,
                onRunCommandInTerminal = onRunCommandInTerminal
            )
            WorkspaceTab.REPORTS -> ReportsAndHistoryPanel(viewModel)
            WorkspaceTab.LEARN -> LearningCenterPanel(onRunCommandInTerminal = onRunCommandInTerminal)
            WorkspaceTab.LOGS -> DiagnosticsPanel(viewModel)
            WorkspaceTab.SETTINGS -> SettingsPanel(viewModel)
        }
    }
}
