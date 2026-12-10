package com.blackv5.catstore.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blackv5.catstore.ui.components.AppPickerDialog
import com.blackv5.catstore.ui.components.AssetPickerDialog
import com.blackv5.catstore.ui.components.LinkRepoDialog
import com.blackv5.catstore.ui.components.LocalCatHaze
import com.blackv5.catstore.ui.components.catQuietGlass
import com.blackv5.catstore.ui.components.rememberCatHazeState
import com.blackv5.catstore.ui.screens.AboutScreen
import com.blackv5.catstore.ui.screens.DetailScreen
import com.blackv5.catstore.ui.screens.DiagnosticsScreen
import com.blackv5.catstore.ui.screens.DiscoverScreen
import com.blackv5.catstore.ui.screens.ImportScreen
import com.blackv5.catstore.ui.screens.LibraryScreen
import com.blackv5.catstore.ui.screens.SettingsScreen
import com.blackv5.catstore.ui.theme.catMiuixColorsFor
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun CatStoreRoot(viewModel: StoreViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = rememberCatHazeState()
    val darkTheme = LocalConfiguration.current.uiMode and
        Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    // 配色对象必须在 recomposition 之间是同一个实例：每帧新建 Colors 会让整棵 Miuix 子树
    // （含底部导航）重建，模糊层跟着重录，观感上就是闪烁。
    val miuixColors = remember(darkTheme) { catMiuixColorsFor(darkTheme) }
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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
        MiuixTheme(colors = miuixColors) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                // contentWindowInsets 置空：页面自己处理状态栏/导航栏内边距（顶栏玻璃要一直
                // 画到状态栏下面，底栏要铺到手势条下面），Scaffold 再压一层就会留出空白边。
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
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

                            Overlay.Diagnostics -> DiagnosticsScreen(viewModel = viewModel)
                        }
                    }
                }

                // 提示条浮在导航之上，否则会被底栏压住。
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            bottom = 96.dp + navigationBarHeight,
                        ),
                )

                if (state.overlay == null) {
                    CatBottomBar(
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
 * 悬浮底栏：顶部圆角，一直铺到屏幕最下沿（手势条下面），由 Miuix [NavigationBar] 自己
 * 让出导航栏高度，所以图标不会被小横条压住，底盘又能盖住整条底部。
 *
 * 这里不用 Haze 模糊：底栏始终压在滚动列表上方，模糊层会随内容每帧重录，滑动时表现为
 * 多次闪烁；换成静止的半透明材质后完全稳定，观感仍是磨砂。真正的模糊留给顶栏。
 */
@Composable
private fun CatBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .catQuietGlass(shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)),
    ) {
        NavigationBar(color = Color.Transparent, showDivider = false) {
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
