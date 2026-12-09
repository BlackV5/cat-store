package com.blackv5.catstore.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blackv5.catstore.ui.components.AppPickerDialog
import com.blackv5.catstore.ui.components.AssetPickerDialog
import com.blackv5.catstore.ui.components.LinkRepoDialog
import com.blackv5.catstore.ui.components.LocalCatHaze
import com.blackv5.catstore.ui.components.catGlass
import com.blackv5.catstore.ui.components.rememberCatHazeState
import com.blackv5.catstore.ui.screens.AboutScreen
import com.blackv5.catstore.ui.screens.DetailScreen
import com.blackv5.catstore.ui.screens.DiscoverScreen
import com.blackv5.catstore.ui.screens.ImportScreen
import com.blackv5.catstore.ui.screens.LibraryScreen
import com.blackv5.catstore.ui.screens.SettingsScreen
import com.blackv5.catstore.ui.theme.catMiuixColors
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun CatStoreRoot(viewModel: StoreViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = rememberCatHazeState()

    LaunchedEffect(state.message?.id) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message.text)
        viewModel.consumeMessage()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onResume()
    }

    // Miuix 的控件（开关、列表行、分组卡片、底部导航）靠 MiuixTheme 取色，
    // 这里用 Cat 的配色初始化，和 Material3 那套保持一致。
    CompositionLocalProvider(LocalCatHaze provides hazeState) {
        MiuixTheme(colors = catMiuixColors()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Scaffold(containerColor = Color.Transparent) { padding ->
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

                // 提示条浮在导航之上，否则会被毛玻璃底栏压住。
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 96.dp, start = 20.dp, end = 20.dp),
                )

                if (state.overlay == null) {
                    CatGlassBottomBar(
                        selected = state.tab,
                        onSelect = viewModel::selectTab,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }

    LinkRepoDialog(state = state, viewModel = viewModel)
    AppPickerDialog(state = state, viewModel = viewModel)
    AssetPickerDialog(state = state, viewModel = viewModel)
}

/**
 * 悬浮的毛玻璃底栏：内容从它下面滚过去，Haze 对滚过的卡片做真实高斯模糊。
 * 没有 Haze（Android 12 以下）时 [catGlass] 自动退回不透明材质。
 */
@Composable
private fun CatGlassBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .catGlass(
                shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                radius = 28.dp,
                alpha = 0.72f,
            ),
    ) {
        NavigationBar(color = Color.Transparent, showDivider = true) {
            NavigationBarItem(
                selected = selected == MainTab.Library,
                onClick = { onSelect(MainTab.Library) },
                icon = Icons.Rounded.Apps,
                label = "应用库",
            )
            NavigationBarItem(
                selected = selected == MainTab.Discover,
                onClick = { onSelect(MainTab.Discover) },
                icon = Icons.Rounded.Explore,
                label = "发现",
            )
            NavigationBarItem(
                selected = selected == MainTab.Settings,
                onClick = { onSelect(MainTab.Settings) },
                icon = Icons.Rounded.Settings,
                label = "设置",
            )
        }
    }
}
