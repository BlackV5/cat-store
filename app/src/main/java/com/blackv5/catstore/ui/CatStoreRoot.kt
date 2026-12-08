package com.blackv5.catstore.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blackv5.catstore.ui.components.AppPickerDialog
import com.blackv5.catstore.ui.components.AssetPickerDialog
import com.blackv5.catstore.ui.components.LinkRepoDialog
import com.blackv5.catstore.ui.screens.AboutScreen
import com.blackv5.catstore.ui.screens.DetailScreen
import com.blackv5.catstore.ui.screens.DiscoverScreen
import com.blackv5.catstore.ui.screens.ImportScreen
import com.blackv5.catstore.ui.screens.LibraryScreen
import com.blackv5.catstore.ui.screens.SettingsScreen

@Composable
fun CatStoreRoot(viewModel: StoreViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.message?.id) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message.text)
        viewModel.consumeMessage()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onResume()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (state.overlay == null) {
                CatBottomBar(selected = state.tab, onSelect = viewModel::selectTab)
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (val overlay = state.overlay) {
                null -> when (state.tab) {
                    MainTab.Library -> LibraryScreen(state = state, viewModel = viewModel)
                    MainTab.Discover -> DiscoverScreen(state = state, viewModel = viewModel)
                    MainTab.Settings -> SettingsScreen(state = state, viewModel = viewModel)
                }

                is Overlay.Repo -> DetailScreen(
                    state = state,
                    viewModel = viewModel,
                    owner = overlay.owner,
                    repo = overlay.repo,
                )

                Overlay.Import -> ImportScreen(state = state, viewModel = viewModel)

                Overlay.About -> AboutScreen(state = state, viewModel = viewModel)
            }
        }
    }

    LinkRepoDialog(state = state, viewModel = viewModel)
    AppPickerDialog(state = state, viewModel = viewModel)
    AssetPickerDialog(state = state, viewModel = viewModel)
}

@Composable
private fun CatBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        NavigationBarItem(
            selected = selected == MainTab.Library,
            onClick = { onSelect(MainTab.Library) },
            icon = { Icon(Icons.Rounded.Apps, contentDescription = null) },
            label = { Text("应用库") },
        )
        NavigationBarItem(
            selected = selected == MainTab.Discover,
            onClick = { onSelect(MainTab.Discover) },
            icon = { Icon(Icons.Rounded.Explore, contentDescription = null) },
            label = { Text("发现") },
        )
        NavigationBarItem(
            selected = selected == MainTab.Settings,
            onClick = { onSelect(MainTab.Settings) },
            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
            label = { Text("设置") },
        )
    }
}
