package com.blackv5.catstore.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blackv5.catstore.domain.DarkStyle
import com.blackv5.catstore.ui.components.AppPickerDialog
import com.blackv5.catstore.ui.components.AssetPickerDialog
import com.blackv5.catstore.ui.components.LinkRepoDialog
import com.blackv5.catstore.ui.components.LocalCatHaze
import com.blackv5.catstore.ui.components.LocalFloatingGlassUi
import com.blackv5.catstore.ui.components.catQuietGlass
import com.blackv5.catstore.ui.components.rememberCatHazeState
import com.blackv5.catstore.ui.screens.AboutScreen
import com.blackv5.catstore.ui.screens.DetailScreen
import com.blackv5.catstore.ui.screens.DiagnosticsScreen
import com.blackv5.catstore.ui.screens.DiscoverScreen
import com.blackv5.catstore.ui.screens.ImportScreen
import com.blackv5.catstore.ui.screens.LibraryScreen
import com.blackv5.catstore.ui.screens.SettingsScreen
import com.blackv5.catstore.ui.theme.CatStoreTheme
import com.blackv5.catstore.ui.theme.rememberDarkTheme
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem

@Composable
fun CatStoreRoot(viewModel: StoreViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = rememberCatHazeState()

    // 主题跟设置走：跟随系统 / 强制浅色 / 强制深色 / 定时深色。纯黑只在深色下才有意义。
    val darkTheme = rememberDarkTheme(state.settings)
    val pureBlack = darkTheme && state.settings.darkStyle == DarkStyle.PURE_BLACK
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // 三个主页面放进横向 Pager：点底栏走动画滚页，横滑反过来回写当前 tab。
    val pagerState = rememberPagerState(initialPage = state.tab.ordinal) { MainTab.entries.size }

    LaunchedEffect(state.tab) {
        val target = state.tab.ordinal
        // 判定用 targetPage：动画途中 currentPage 已经跨到中间页了，拿它判断会自己打断自己。
        if (pagerState.targetPage != target) pagerState.animateScrollToPage(target)
    }

    LaunchedEffect(pagerState) {
        // 只有「落定」的页才回写 tab。原来跟的是 currentPage，0→2 的动画路过第 1 页时会被
        // 立即当成「用户选了第 1 页」，动画被取消并停在两页之间 —— 表现为点了卡在中间、
        // 也没法从最左一页直接跳到最右一页。
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val tab = MainTab.entries.getOrNull(page) ?: return@collect
            if (viewModel.state.value.tab != tab) viewModel.selectTab(tab)
        }
    }

    LaunchedEffect(state.message?.id) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message.text)
        viewModel.consumeMessage()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onResume()
    }

    CatStoreTheme(darkTheme = darkTheme, pureBlack = pureBlack) {
        // 状态栏 / 导航栏图标颜色跟着主题走：enableEdgeToEdge() 只按系统设置决定一次，
        // 应用内手动切深色后必须自己改，否则深色背景上还是深色图标，等于没有图标。
        val view = LocalView.current
        val window = (view.context as? Activity)?.window
        SideEffect {
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }

        // Miuix 的控件（开关、列表行、分组卡片、底部导航）靠 MiuixTheme 取色，
        // CatStoreTheme 里已经用插值后的配色套好了。
        CompositionLocalProvider(
            LocalCatHaze provides hazeState,
            LocalFloatingGlassUi provides state.settings.floatingGlassUi,
        ) {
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
                            null -> HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize(),
                                // 不留常驻的相邻页：三页都挂着就等于同时跑三层毛玻璃，横滑会掉帧。
                                // 滚动位置由 CatGlassScreen 里的 rememberSaveable 列表状态保住。
                                key = { MainTab.entries[it].name },
                            ) { page ->
                                when (MainTab.entries[page]) {
                                    MainTab.Library -> LibraryScreen(state = state, viewModel = viewModel)
                                    MainTab.Discover -> DiscoverScreen(state = state, viewModel = viewModel)
                                    MainTab.Settings -> SettingsScreen(state = state, viewModel = viewModel)
                                }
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
                        floating = state.settings.floatingBottomBar,
                        glassUi = state.settings.floatingGlassUi,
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
 * 底部导航，两种形态：
 *
 * - 贴底（默认）：顶部圆角、一直铺到屏幕最下沿，由 Miuix [NavigationBar] 自己让出导航栏高度；
 * - 悬浮（设置里可切）：独立圆角胶囊，左右留白 + 阴影，浮在手势条上方。
 *
 * 悬浮形态自己用 [NavigationBar] 拼外壳，不用 Miuix 的 FloatingNavigationBar：那个组件不接受
 * 底部定位，放进 `Box` 里会被摆到屏幕顶部而且点不动。外壳自己做（留白 + 圆角 + 阴影），
 * 同时把 [NavigationBar] 的 `defaultWindowInsetsPadding` 关掉，改由外壳统一让出手势条高度，
 * 否则胶囊底部会多出一截空白。
 *
 * 贴底形态不用 Haze 模糊：底栏始终压在滚动列表上方，模糊层会随内容每帧重录，滑动时表现为
 * 多次闪烁；换成静止的半透明材质后完全稳定，观感仍是磨砂。
 */
@Composable
private fun CatBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    floating: Boolean,
    glassUi: Boolean,
    modifier: Modifier = Modifier,
) {
    if (floating || glassUi) {
        val gestureBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val capsule = RoundedCornerShape(28.dp)
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = gestureBar + 10.dp),
        ) {
            if (glassUi) {
                // 悬浮玻璃风格：半透明磨砂胶囊 + 投影 + 细描边。
                // 底栏始终压在滚动内容上方，不挂 Haze 模糊（每帧重录会闪），用静止半透明材质。
                NavigationBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(elevation = 14.dp, shape = capsule, clip = false)
                        .clip(capsule)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            shape = capsule,
                        ),
                    color = Color.Transparent,
                    showDivider = false,
                    defaultWindowInsetsPadding = false,
                ) {
                    NavItems(selected = selected, onSelect = onSelect)
                }
            } else {
                NavigationBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(elevation = 12.dp, shape = capsule, clip = false)
                        .clip(capsule)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                            shape = capsule,
                        ),
                    color = MaterialTheme.colorScheme.surface,
                    showDivider = false,
                    defaultWindowInsetsPadding = false,
                ) {
                    NavItems(selected = selected, onSelect = onSelect)
                }
            }
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .catQuietGlass(shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)),
    ) {
        NavigationBar(color = Color.Transparent, showDivider = false) {
            NavItems(selected = selected, onSelect = onSelect)
        }
    }
}

/** 三个入口的排列顺序与 [MainTab] 一致：左边「发现」，中间「应用库」，右边「设置」。 */
@Composable
private fun RowScope.NavItems(selected: MainTab, onSelect: (MainTab) -> Unit) {
    NavigationBarItem(
        selected = selected == MainTab.Discover,
        onClick = { onSelect(MainTab.Discover) },
        icon = Icons.Rounded.Explore,
        label = "发现",
    )
    NavigationBarItem(
        selected = selected == MainTab.Library,
        onClick = { onSelect(MainTab.Library) },
        icon = Icons.Rounded.Apps,
        label = "应用库",
    )
    NavigationBarItem(
        selected = selected == MainTab.Settings,
        onClick = { onSelect(MainTab.Settings) },
        icon = Icons.Rounded.Settings,
        label = "设置",
    )
}
