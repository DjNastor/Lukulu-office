package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.ExportShareEvent
import com.example.ui.LukuluViewModel
import com.example.ui.components.LukuluTopBar
import com.example.ui.components.ShareAndClipboardHelper
import com.example.ui.components.TrackEditorDialog
import com.example.ui.navigation.CalendarRoute
import com.example.ui.navigation.CatalogRoute
import com.example.ui.navigation.DashboardRoute
import com.example.ui.navigation.EcosystemHubRoute
import com.example.ui.navigation.FormsRoute
import com.example.ui.navigation.InviteFollowUpRoute
import com.example.ui.navigation.ReleasePlannerRoute
import com.example.ui.navigation.RoyaltiesDealsRoute
import com.example.ui.navigation.SocialDeskRoute
import com.example.ui.screens.CalendarTasksScreen
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EcosystemHubScreen
import com.example.ui.screens.FormsDeskScreen
import com.example.ui.screens.InviteFollowUpScreen
import com.example.ui.screens.ReleasePlannerScreen
import com.example.ui.screens.RoyaltiesDealsScreen
import com.example.ui.screens.SocialDeskScreen
import com.example.ui.theme.CardSurfaceHigh
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.LukuluHQTheme
import com.example.ui.theme.NeonLime
import com.example.ui.theme.ObsidianBg

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as LukuluApplication
        setContent {
            LukuluHQTheme {
                val vm: LukuluViewModel = viewModel(factory = LukuluViewModel.Factory(app.repository))
                LukuluAppRoot(vm)
            }
        }
    }
}

private data class TopLevelTab(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    val tag: String
)

@Composable
private fun LukuluAppRoot(viewModel: LukuluViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val filteredTracks by viewModel.filteredTracks.collectAsStateWithLifecycle()
    val trackCount by viewModel.trackCount.collectAsStateWithLifecycle()
    val openTasksPreview by viewModel.openTasksPreview.collectAsStateWithLifecycle()
    val filteredTasks by viewModel.filteredTasks.collectAsStateWithLifecycle()
    val openTaskCount by viewModel.openTaskCount.collectAsStateWithLifecycle()
    val doneTaskCount by viewModel.doneTaskCount.collectAsStateWithLifecycle()
    val invites by viewModel.invites.collectAsStateWithLifecycle()
    val brandDeals by viewModel.brandDeals.collectAsStateWithLifecycle()
    val socialPosts by viewModel.socialPosts.collectAsStateWithLifecycle()
    val royaltyStatements by viewModel.royaltyStatements.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()

    val catalogSearch by viewModel.catalogSearch.collectAsStateWithLifecycle()
    val catalogStage by viewModel.catalogStageFilter.collectAsStateWithLifecycle()
    val catalogMissing by viewModel.catalogMissingOnly.collectAsStateWithLifecycle()
    val taskSearch by viewModel.taskSearch.collectAsStateWithLifecycle()
    val taskStatus by viewModel.taskStatusFilter.collectAsStateWithLifecycle()
    val taskOrg by viewModel.taskOrgFilter.collectAsStateWithLifecycle()

    var showQuickAddRelease by remember { mutableStateOf(false) }

    val backupPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { raw ->
                viewModel.restoreFullBackup(raw)
            } ?: Toast.makeText(context, "Unable to read selected JSON file", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.exportEvents.collect { evt ->
            when (evt) {
                is ExportShareEvent.ShareFile -> {
                    ShareAndClipboardHelper.shareExportFile(context, evt.fileName, evt.mimeType, evt.content)
                }
                is ExportShareEvent.ToastMessage -> {
                    snackbarHostState.showSnackbar(evt.text)
                }
            }
        }
    }

    val topTabs = listOf(
        TopLevelTab(DashboardRoute, "Dashboard", Icons.Default.Dashboard, "nav_dashboard"),
        TopLevelTab(CatalogRoute, "Catalog", Icons.Default.LibraryMusic, "nav_catalog"),
        TopLevelTab(CalendarRoute, "Calendar", Icons.Default.CalendarMonth, "nav_calendar"),
        TopLevelTab(FormsRoute, "Forms", Icons.Default.Assignment, "nav_forms")
    )

    val destination = backStackEntry?.destination
    val isTopLevel = destination?.let { d ->
        d.hasRoute<DashboardRoute>() || d.hasRoute<CatalogRoute>() ||
            d.hasRoute<CalendarRoute>() || d.hasRoute<FormsRoute>()
    } ?: true

    val screenTitle = when {
        destination?.hasRoute<ReleasePlannerRoute>() == true -> "Release Planner"
        destination?.hasRoute<SocialDeskRoute>() == true -> "Social Desk"
        destination?.hasRoute<InviteFollowUpRoute>() == true -> "Invite Follow-Up"
        destination?.hasRoute<RoyaltiesDealsRoute>() == true -> "Royalties & Deals"
        destination?.hasRoute<EcosystemHubRoute>() == true -> "Label Directory"
        else -> "LUKULU HQ"
    }

    val useRail = LocalConfiguration.current.screenWidthDp >= 600

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LukuluTopBar(
                currentTitle = screenTitle,
                canNavigateBack = !isTopLevel,
                onBack = { navController.popBackStack() },
                onExportBackup = { viewModel.exportFullBackup() },
                onNavigateWorkspace = { name ->
                    when (name) {
                        "Overview" -> navigateTopLevel(DashboardRoute)
                        "Catalog" -> navigateTopLevel(CatalogRoute)
                        "Calendar & Tasks" -> navigateTopLevel(CalendarRoute)
                        "Forms & Splits" -> navigateTopLevel(FormsRoute)
                        "Release Planner" -> navController.navigate(ReleasePlannerRoute)
                        "Social Desk" -> navController.navigate(SocialDeskRoute)
                        "Invite Follow-Up" -> navController.navigate(InviteFollowUpRoute)
                        "Royalties & Deals" -> navController.navigate(RoyaltiesDealsRoute)
                        "Label Directory & OSINT" -> navController.navigate(EcosystemHubRoute)
                    }
                }
            )
        },
        bottomBar = {
            if (!useRail && isTopLevel) {
                NavigationBar(
                    containerColor = ObsidianBg,
                    contentColor = InkPrimary
                ) {
                    topTabs.forEach { tab ->
                        val selected = destination?.hasRoute(tab.route::class) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopLevel(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    text = if (tab.route == CatalogRoute && trackCount > 0) "Catalog" else tab.label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Black,
                                selectedTextColor = NeonLime,
                                indicatorColor = NeonLime,
                                unselectedIconColor = InkMuted,
                                unselectedTextColor = InkMuted
                            ),
                            modifier = Modifier.testTag(tab.tag)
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
            if (useRail) {
                NavigationRail(
                    containerColor = ObsidianBg,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    topTabs.forEach { tab ->
                        val selected = destination?.hasRoute(tab.route::class) == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Color.Black,
                                selectedTextColor = NeonLime,
                                indicatorColor = NeonLime,
                                unselectedIconColor = InkMuted,
                                unselectedTextColor = InkMuted
                            )
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                if (isLoading && trackCount == 0) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = NeonLime)
                            Text(
                                text = "Loading 1,336 Lukulu catalog tracks...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkMuted,
                                modifier = Modifier.padding(top = 12.dp)
                            )
                        }
                    }
                } else {
                    NavHost(
                        navController = navController,
                        startDestination = DashboardRoute
                    ) {
                        composable<DashboardRoute> {
                            DashboardScreen(
                                trackCount = trackCount,
                                openTaskCount = openTaskCount,
                                openTasksPreview = openTasksPreview,
                                profile = profile,
                                onAddReleaseClick = { showQuickAddRelease = true },
                                onGenerateSchedule = { orgs, freq, start, end ->
                                    viewModel.generateReviewSchedule(orgs, freq, start, end)
                                },
                                onToggleTask = { viewModel.toggleTask(it) },
                                onExportIcs = { viewModel.exportTasksIcs() },
                                onOpenForms = { navigateTopLevel(FormsRoute) },
                                onOpenCalendar = { navigateTopLevel(CalendarRoute) },
                                onOpenReleasePlanner = { navController.navigate(ReleasePlannerRoute) },
                                onOpenSocialDesk = { navController.navigate(SocialDeskRoute) },
                                onOpenInviteFollowUp = { navController.navigate(InviteFollowUpRoute) },
                                onOpenRoyaltiesDeals = { navController.navigate(RoyaltiesDealsRoute) },
                                onOpenEcosystemHub = { navController.navigate(EcosystemHubRoute) },
                                onExportBackup = { viewModel.exportFullBackup() }
                            )
                        }
                        composable<CatalogRoute> {
                            CatalogScreen(
                                totalCount = trackCount,
                                tracks = filteredTracks,
                                searchQuery = catalogSearch,
                                stageFilter = catalogStage,
                                missingOnly = catalogMissing,
                                onSearchChange = { viewModel.catalogSearch.value = it },
                                onStageFilterChange = { viewModel.catalogStageFilter.value = it },
                                onMissingOnlyToggle = { viewModel.catalogMissingOnly.value = !catalogMissing },
                                onSaveTrack = { id, t, a, isrc, upc, genre, date, stage ->
                                    viewModel.saveTrack(id, t, a, isrc, upc, genre, date, stage)
                                },
                                onDeleteTrack = { viewModel.deleteTrack(it) }
                            )
                        }
                        composable<CalendarRoute> {
                            CalendarTasksScreen(
                                tasks = filteredTasks,
                                openCount = openTaskCount,
                                doneCount = doneTaskCount,
                                searchQuery = taskSearch,
                                statusFilter = taskStatus,
                                orgFilter = taskOrg,
                                onSearchChange = { viewModel.taskSearch.value = it },
                                onStatusFilterChange = { viewModel.taskStatusFilter.value = it },
                                onOrgFilterChange = { viewModel.taskOrgFilter.value = it },
                                onToggleTask = { viewModel.toggleTask(it) },
                                onDeleteTask = { viewModel.deleteTask(it) },
                                onAddTask = { t, d, o, n, org -> viewModel.addManualTask(t, d, o, n, org) },
                                onMarkBatchDone = { viewModel.markVisibleTasksDone(it) },
                                onExportIcs = { viewModel.exportTasksIcs() }
                            )
                        }
                        composable<FormsRoute> {
                            FormsDeskScreen(
                                tracks = tracks,
                                profile = profile,
                                parseSplits = { viewModel.parseSplits(it) },
                                parseRegistrations = { viewModel.parseRegistrations(it) },
                                onSaveSplitsAndRegs = { tr, sp, reg -> viewModel.saveTrackSplitsAndRegistrations(tr, sp, reg) },
                                onToggleChecklistItem = { viewModel.toggleChecklistItem(it) }
                            )
                        }
                        composable<ReleasePlannerRoute> {
                            ReleasePlannerScreen()
                        }
                        composable<SocialDeskRoute> {
                            SocialDeskScreen(
                                posts = socialPosts,
                                onTogglePost = { viewModel.toggleSocialPost(it) },
                                onAddPost = { d, p, f, t, c, v -> viewModel.addSocialPost(d, p, f, t, c, v) }
                            )
                        }
                        composable<InviteFollowUpRoute> {
                            InviteFollowUpScreen(
                                invites = invites,
                                onAddInvite = { n, p, d, s, no -> viewModel.addInvite(n, p, d, s, no) },
                                onUpdateStatus = { id, st -> viewModel.updateInviteStatus(id, st) },
                                onBulkFollowedUp = { viewModel.markInvitesFollowedUp(it) },
                                onDeleteInvite = { viewModel.deleteInvite(it) },
                                onExportCsv = { viewModel.exportInvitesCsv() },
                                onExportJson = { viewModel.exportInvitesJson() }
                            )
                        }
                        composable<RoyaltiesDealsRoute> {
                            RoyaltiesDealsScreen(
                                statements = royaltyStatements,
                                deals = brandDeals,
                                onUpsertDeal = { viewModel.upsertBrandDeal(it) }
                            )
                        }
                        composable<EcosystemHubRoute> {
                            EcosystemHubScreen(
                                profile = profile,
                                trackCount = trackCount,
                                openTaskCount = openTaskCount,
                                onToggleAutoCreate = { viewModel.toggleAutoCreate(it) },
                                onExportBackup = { viewModel.exportFullBackup() },
                                onImportBackupClick = {
                                    backupPicker.launch(arrayOf("application/json", "text/plain"))
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQuickAddRelease) {
        TrackEditorDialog(
            initialTrack = null,
            onDismiss = { showQuickAddRelease = false },
            onSave = { title, artist, isrc, upc, genre, date, stage ->
                viewModel.saveTrack(null, title, artist, isrc, upc, genre, date, stage)
                showQuickAddRelease = false
            }
        )
    }
}
