package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.ui.components.MediaPreviewSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen

const val ROUTE_HOME = "home"
const val ROUTE_LIBRARY = "library"

@Composable
fun LinkYarApp(
    viewModel: DownloaderViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val inspectionState by viewModel.inspectionState.collectAsStateWithLifecycle()
    val allDownloads by viewModel.allDownloads.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val filteredDownloads by viewModel.filteredDownloads.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val previewItem by viewModel.previewItem.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val completedCount = remember(allDownloads) {
        allDownloads.count { it.statusEnum == DownloadStatus.COMPLETED }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HOME

    val openDownload: (DownloadEntity) -> Unit = { item ->
        val intent = viewModel.repository.createViewIntent(item)
        if (intent != null) {
            runCatching { context.startActivity(intent) }
                .onFailure { viewModel.showMessage("برنامه‌ای برای باز کردن این نوع فایل یافت نشد.") }
        } else {
            viewModel.showMessage("فایل در حافظه یافت نشد.")
        }
    }

    val shareDownload: (DownloadEntity) -> Unit = { item ->
        val intent = viewModel.repository.createShareIntent(item)
        if (intent != null) {
            runCatching { context.startActivity(intent) }
                .onFailure { viewModel.showMessage("امکان اشتراک‌گذاری این فایل وجود ندارد.") }
        } else {
            viewModel.showMessage("فایل برای اشتراک‌گذاری در دسترس نیست.")
        }
    }

    val navigateToTab: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    Column {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outline
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_HOME,
                            onClick = { navigateToTab(ROUTE_HOME) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_HOME) Icons.Rounded.Link else Icons.Outlined.Link,
                                    contentDescription = "لینک جدید"
                                )
                            },
                            label = { Text("لینک جدید") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("nav_home_tab")
                        )
                        NavigationBarItem(
                            selected = currentRoute == ROUTE_LIBRARY,
                            onClick = { navigateToTab(ROUTE_LIBRARY) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (activeDownloads.isNotEmpty()) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ) {
                                                Text(activeDownloads.size.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (currentRoute == ROUTE_LIBRARY) Icons.Rounded.DownloadForOffline else Icons.Outlined.DownloadForOffline,
                                        contentDescription = "دانلودها"
                                    )
                                }
                            },
                            label = { Text("دانلودها") },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("nav_library_tab")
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
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                    ) {
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_HOME,
                            onClick = { navigateToTab(ROUTE_HOME) },
                            icon = {
                                Icon(
                                    imageVector = if (currentRoute == ROUTE_HOME) Icons.Rounded.Link else Icons.Outlined.Link,
                                    contentDescription = "لینک جدید"
                                )
                            },
                            label = { Text("لینک جدید") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("rail_home_tab")
                        )
                        NavigationRailItem(
                            selected = currentRoute == ROUTE_LIBRARY,
                            onClick = { navigateToTab(ROUTE_LIBRARY) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (activeDownloads.isNotEmpty()) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ) {
                                                Text(activeDownloads.size.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (currentRoute == ROUTE_LIBRARY) Icons.Rounded.DownloadForOffline else Icons.Outlined.DownloadForOffline,
                                        contentDescription = "دانلودها"
                                    )
                                }
                            },
                            label = { Text("دانلودها") },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("rail_library_tab")
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME
                    ) {
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                urlInput = urlInput,
                                inspectionState = inspectionState,
                                activeDownloads = activeDownloads,
                                completedCount = completedCount,
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = onToggleTheme,
                                onUrlChange = viewModel::onUrlInputChange,
                                onPasteAndAnalyze = viewModel::pasteAndAnalyze,
                                onClearInput = viewModel::clearInput,
                                onAnalyzeClick = viewModel::analyzeCurrentUrl,
                                onSelectMediaOption = viewModel::selectMediaOption,
                                onStartDownload = viewModel::startSelectedDownload,
                                onCancelDownload = viewModel::cancelDownload,
                                onOpenDownload = openDownload,
                                onShareDownload = shareDownload,
                                onDeleteDownload = viewModel::deleteDownload,
                                onOpenLibrary = { navigateToTab(ROUTE_LIBRARY) }
                            )
                        }

                        composable(ROUTE_LIBRARY) {
                            LibraryScreen(
                                downloads = filteredDownloads,
                                totalCount = allDownloads.size,
                                selectedFilter = selectedFilter,
                                searchQuery = searchQuery,
                                isDarkTheme = isDarkTheme,
                                onSelectFilter = viewModel::selectFilter,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onClearFinished = viewModel::clearFinishedDownloads,
                                onItemClick = viewModel::openPreview,
                                onCancelDownload = viewModel::cancelDownload,
                                onRetryDownload = viewModel::retryDownload,
                                onOpenDownload = openDownload,
                                onShareDownload = shareDownload,
                                onDeleteDownload = viewModel::deleteDownload,
                                onGoToHome = { navigateToTab(ROUTE_HOME) }
                            )
                        }
                    }
                }
            }
        }

        previewItem?.let { item ->
            BackHandler {
                viewModel.closePreview()
            }
            MediaPreviewSheet(
                item = item,
                onDismiss = viewModel::closePreview,
                onOpenExternal = { openDownload(item) },
                onShare = { shareDownload(item) },
                onDelete = { viewModel.deleteDownload(item) }
            )
        }
    }
}
