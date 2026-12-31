package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.di.AppContainer
import com.example.ui.MiniPcTab
import com.example.ui.ToolkitViewModel
import com.example.ui.WorkspaceTab
import com.example.ui.navigation.Routes
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MiniPcHubScreen
import com.example.ui.screens.SecurityHubScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.HackerToolkitTheme

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    private val appContainer by lazy { AppContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: ToolkitViewModel = viewModel(
                factory = ToolkitViewModel.Factory(appContainer)
            )
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            HackerToolkitTheme(
                darkTheme = settings.darkTheme,
                accentCyanHex = settings.accentPreset.hex
            ) {
                HackerToolkitApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HackerToolkitApp(viewModel: ToolkitViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.DASHBOARD
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val destinations = remember {
        listOf(
            NavDestination(
                route = Routes.DASHBOARD,
                label = "Dashboard",
                selectedIcon = Icons.Rounded.Dashboard,
                unselectedIcon = Icons.Outlined.Dashboard,
                testTag = "nav_dashboard"
            ),
            NavDestination(
                route = Routes.TERMINAL,
                label = "Terminal",
                selectedIcon = Icons.Rounded.Terminal,
                unselectedIcon = Icons.Outlined.Terminal,
                testTag = "nav_terminal"
            ),
            NavDestination(
                route = Routes.SECURITY,
                label = "Security",
                selectedIcon = Icons.Rounded.Security,
                unselectedIcon = Icons.Outlined.Security,
                testTag = "nav_security"
            ),
            NavDestination(
                route = Routes.MINIPC,
                label = "Mini PC",
                selectedIcon = Icons.Rounded.Computer,
                unselectedIcon = Icons.Outlined.Computer,
                testTag = "nav_minipc"
            ),
            NavDestination(
                route = Routes.WORKSPACE,
                label = "Workspace",
                selectedIcon = Icons.Rounded.FolderCopy,
                unselectedIcon = Icons.Outlined.FolderCopy,
                testTag = "nav_workspace"
            )
        )
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val title = when (currentRoute) {
        Routes.TERMINAL -> "Terminal & Linux Shell"
        Routes.SECURITY -> "Security Engine"
        Routes.MINIPC -> "Mini Computer"
        Routes.WORKSPACE -> "Workspace & Database"
        else -> "Hacker Toolkit"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.DASHBOARD,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 960.dp),
                        enterTransition = { fadeIn() },
                        exitTransition = { fadeOut() }
                    ) {
                        composable(Routes.DASHBOARD) {
                            DashboardScreen(
                                viewModel = viewModel,
                                onOpenTerminal = { navigateTo(Routes.TERMINAL) },
                                onOpenSecurityTool = { tab ->
                                    viewModel.selectSecurityTab(tab)
                                    navigateTo(Routes.SECURITY)
                                },
                                onOpenMiniPcTool = { tab ->
                                    viewModel.selectMiniPcTab(tab)
                                    navigateTo(Routes.MINIPC)
                                },
                                onOpenWorkspaceTab = { tab ->
                                    viewModel.selectWorkspaceTab(tab)
                                    navigateTo(Routes.WORKSPACE)
                                }
                            )
                        }
                        composable(Routes.TERMINAL) {
                            TerminalScreen(viewModel = viewModel)
                        }
                        composable(Routes.SECURITY) {
                            SecurityHubScreen(viewModel = viewModel)
                        }
                        composable(Routes.MINIPC) {
                            MiniPcHubScreen(
                                viewModel = viewModel,
                                onOpenFolderInFiles = { path ->
                                    viewModel.navigateToDirectory(path)
                                    viewModel.selectWorkspaceTab(WorkspaceTab.FILES)
                                    navigateTo(Routes.WORKSPACE)
                                }
                            )
                        }
                        composable(Routes.WORKSPACE) {
                            WorkspaceScreen(
                                viewModel = viewModel,
                                onRunCommandInTerminal = { cmd ->
                                    navigateTo(Routes.TERMINAL)
                                    viewModel.executeTerminalCommand(cmd)
                                },
                                onOpenBrowserUrl = { url ->
                                    viewModel.queueBrowserUrl(url)
                                    viewModel.selectMiniPcTab(MiniPcTab.BROWSER)
                                    navigateTo(Routes.MINIPC)
                                },
                                onOpenJsRunner = { code ->
                                    viewModel.queueJsCode(code)
                                    viewModel.selectMiniPcTab(MiniPcTab.RUNNERS)
                                    navigateTo(Routes.MINIPC)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
