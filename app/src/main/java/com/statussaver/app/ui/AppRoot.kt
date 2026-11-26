package com.statussaver.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.statussaver.app.data.Sharing
import com.statussaver.app.data.StatusItem

private enum class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    RECENT("Recent", Icons.Outlined.PhotoLibrary, Icons.Filled.PhotoLibrary),
    SAVED("Saved", Icons.Outlined.BookmarkBorder, Icons.Filled.Bookmark),
    SETTINGS("Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
}

private data class ViewerArgs(val items: List<StatusItem>, val index: Int, val savedTab: Boolean)

@Composable
fun AppRoot(vm: StatusViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableIntStateOf(Tab.RECENT.ordinal) }
    var viewer by remember { mutableStateOf<ViewerArgs?>(null) }
    var recentSelection by remember { mutableStateOf(emptySet<String>()) }
    var savedSelection by remember { mutableStateOf(emptySet<String>()) }
    val recentGrid = rememberLazyGridState()
    val savedGrid = rememberLazyGridState()

    // Statuses change while the app is in the background, so rescan whenever we come back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) {
        vm.onFolderPicked(it)
    }
    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.refresh() }
    // After one denial, Android may stop showing the dialog, so the banner sends people to settings.
    var savedAccessDenied by rememberSaveable { mutableStateOf(false) }
    val savedAccessRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        savedAccessDenied = !vm.repo.hasFullSavedAccess()
        vm.refresh()
    }
    val requestSavedAccess: () -> Unit = {
        if (savedAccessDenied) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            )
        } else {
            savedAccessRequest.launch(vm.repo.savedAccessPermissions())
        }
    }

    val requestAccess: () -> Unit = {
        if (vm.repo.usesFolderGrant) folderPicker.launch(vm.repo.initialPickerUri(state.app))
        else permissionRequest.launch(vm.repo.legacyPermissions())
    }

    BackHandler(enabled = viewer == null && tab != Tab.RECENT.ordinal) { tab = Tab.RECENT.ordinal }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        val selected = tab == t.ordinal
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                tab = t.ordinal
                                recentSelection = emptySet()
                                savedSelection = emptySet()
                            },
                            icon = { Icon(if (selected) t.selectedIcon else t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            },
        ) { padding ->
            val modifier = Modifier.padding(padding)
            when (Tab.entries[tab]) {
                Tab.RECENT -> MediaGridScreen(
                    modifier = modifier,
                    title = "Statuses",
                    subtitle = state.app.label,
                    items = state.statuses,
                    filter = state.recentFilter,
                    onFilter = vm::setRecentFilter,
                    refreshing = state.refreshing,
                    onRefresh = { vm.refresh(userInitiated = true) },
                    gridState = recentGrid,
                    savedNames = state.savedNames,
                    selected = recentSelection,
                    onSelectedChange = { recentSelection = it },
                    onOpen = { list, i -> viewer = ViewerArgs(list, i, savedTab = false) },
                    onSave = vm::save,
                    onShare = { Sharing.share(context, it) },
                    onDelete = null,
                    emptyContent = {
                        when {
                            !state.initialized -> Unit
                            !state.hasAccess -> AccessPrompt(state.app, state.appInstalled, vm.repo.usesFolderGrant, requestAccess)
                            else -> EmptyState(
                                title = "No statuses yet",
                                body = "Open ${state.app.label} and view a few statuses. They'll show up here.",
                            )
                        }
                    },
                )

                Tab.SAVED -> MediaGridScreen(
                    modifier = modifier,
                    title = "Saved",
                    subtitle = "Pictures and Movies / StatusSaver",
                    items = state.saved,
                    filter = state.savedFilter,
                    onFilter = vm::setSavedFilter,
                    refreshing = state.refreshing,
                    onRefresh = { vm.refresh(userInitiated = true) },
                    gridState = savedGrid,
                    savedNames = null,
                    selected = savedSelection,
                    onSelectedChange = { savedSelection = it },
                    onOpen = { list, i -> viewer = ViewerArgs(list, i, savedTab = true) },
                    onSave = {},
                    onShare = { Sharing.share(context, it) },
                    onDelete = vm::delete,
                    banner = if (!state.savedAccess && !state.savedBannerDismissed) {
                        {
                            SavedAccessBanner(
                                openSettings = savedAccessDenied,
                                onAllow = requestSavedAccess,
                                onDismiss = vm::dismissSavedBanner,
                            )
                        }
                    } else null,
                    emptyContent = {
                        if (state.initialized) EmptyState(
                            title = "Nothing saved yet",
                            body = "Statuses you save show up here and in your gallery.",
                        )
                    },
                )

                Tab.SETTINGS -> SettingsScreen(
                    modifier = modifier,
                    state = state,
                    usesFolderGrant = vm.repo.usesFolderGrant,
                    onSelectApp = vm::selectApp,
                    onChangeFolder = requestAccess,
                    onDynamicColor = vm::setDynamicColor,
                )
            }
        }

        viewer?.let { args ->
            ViewerScreen(
                items = args.items,
                startIndex = args.index,
                savedNames = state.savedNames,
                savedTab = args.savedTab,
                onClose = { viewer = null },
                onSave = { vm.save(listOf(it)) },
                onShare = { Sharing.share(context, listOf(it)) },
                onRepost = { Sharing.share(context, listOf(it), targetPackage = state.app.pkg) },
                onDelete = {
                    vm.delete(listOf(it))
                    viewer = null
                },
            )
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (viewer == null) 80.dp else 96.dp),
        )
    }
}
