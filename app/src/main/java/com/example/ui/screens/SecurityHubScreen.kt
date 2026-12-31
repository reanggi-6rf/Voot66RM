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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Wifi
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
import com.example.ui.SecurityToolTab
import com.example.ui.ToolkitViewModel
import com.example.ui.components.LegalAuditBanner
import com.example.ui.screens.security.AppSecurityPanel
import com.example.ui.screens.security.DeviceAuditPanel
import com.example.ui.screens.security.DnsLookupPanel
import com.example.ui.screens.security.HashPasswordPanel
import com.example.ui.screens.security.LanScannerPanel
import com.example.ui.screens.security.NetLabPanel
import com.example.ui.screens.security.NetworkInfoPanel
import com.example.ui.screens.security.PortCheckerPanel
import com.example.ui.screens.security.UrlSecurityPanel
import com.example.ui.screens.security.WifiInfoPanel

@Composable
fun SecurityHubScreen(viewModel: ToolkitViewModel) {
    val selectedTab by viewModel.selectedSecurityTab.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            LegalAuditBanner()
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SecurityToolTab.entries.forEach { tab ->
                val icon = when (tab) {
                    SecurityToolTab.DEVICE -> Icons.Rounded.PhoneAndroid
                    SecurityToolTab.NETWORK -> Icons.Rounded.Lan
                    SecurityToolTab.NET_LAB -> Icons.Rounded.NetworkPing
                    SecurityToolTab.DNS -> Icons.Rounded.Dns
                    SecurityToolTab.PORTS -> Icons.Rounded.Hub
                    SecurityToolTab.URL -> Icons.Rounded.Http
                    SecurityToolTab.WIFI -> Icons.Rounded.Wifi
                    SecurityToolTab.APPS -> Icons.Rounded.Apps
                    SecurityToolTab.LAN -> Icons.Rounded.Radar
                    SecurityToolTab.HASH_PW -> Icons.Rounded.Fingerprint
                }
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { viewModel.selectSecurityTab(tab) },
                    modifier = Modifier.testTag("security_tab_${tab.name.lowercase()}"),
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
            SecurityToolTab.DEVICE -> DeviceAuditPanel(viewModel)
            SecurityToolTab.NETWORK -> NetworkInfoPanel(viewModel)
            SecurityToolTab.NET_LAB -> NetLabPanel(viewModel)
            SecurityToolTab.DNS -> DnsLookupPanel(viewModel)
            SecurityToolTab.PORTS -> PortCheckerPanel(viewModel)
            SecurityToolTab.URL -> UrlSecurityPanel(viewModel)
            SecurityToolTab.WIFI -> WifiInfoPanel(viewModel)
            SecurityToolTab.APPS -> AppSecurityPanel(viewModel)
            SecurityToolTab.LAN -> LanScannerPanel(viewModel)
            SecurityToolTab.HASH_PW -> HashPasswordPanel(viewModel)
        }
    }
}
