package com.blackv5.catstore.ui

import com.blackv5.catstore.ui.theme.CatShape

import android.app.Activity
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blackv5.catstore.domain.DarkStyle
import com.blackv5.catstore.domain.LiquidGlassMode
import com.blackv5.catstore.ui.components.AppPickerDialog
import com.blackv5.catstore.ui.components.AssetPickerDialog
import com.blackv5.catstore.ui.components.LinkRepoDialog
import com.blackv5.catstore.ui.components.LocalCatHaze
import com.blackv5.catstore.ui.components.LocalLiquidGlass
import com.blackv5.catstore.ui.components.LocalLiquidGlassUltra
import com.blackv5.catstore.ui.components.catLiquidGlass
import com.blackv5.catstore.ui.components.rememberCatHazeState
import com.blackv5.catstore.ui.screens.AboutScreen
import com.blackv5.catstore.ui.screens.DetailScreen
import com.blackv5.catstore.ui.screens.DiagnosticsScreen
import com.blackv5.catstore.ui.screens.DiscoverScreen
import com.blackv5.catstore.ui.screens.ImportScreen
import com.blackv5.catstore.ui.screens.LibraryScreen
import com.blackv5.catstore.ui.screens.SettingsScreen
import com.blackv5.catstore.ui.screens.ThemeScreen
import com.blackv5.catstore.ui.theme.CatStoreTheme
import com.blackv5.catstore.ui.theme.catBlend
import com.blackv5.catstore.ui.theme.catDockLensColor
import com.blackv5.catstore.ui.theme.catFloatingBarColor
import com.blackv5.catstore.ui.theme.isCatDark
import com.blackv5.catstore.ui.theme.rememberDarkTheme
import kotlin.math.max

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
        // 只有「落定」的页才回写 tab。跟 currentPage 会在 0→2 动画路过第 1 页时被误判。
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

    val liquidGlassMode = state.settings.liquidGlassMode
    val liquidGlass = liquidGlassMode != LiquidGlassMode.NONE
    val liquidGlassUltra = liquidGlassMode == LiquidGlassMode.ULTRA

    CatStoreTheme(
        darkTheme = darkTheme,
        pureBlack = pureBlack,
        primaryColor = state.settings.primaryColor,
        colorStyle = state.settings.colorStyle,
    ) {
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

        CompositionLocalProvider(
            LocalCatHaze provides hazeState,
            LocalLiquidGlass provides liquidGlass,
            LocalLiquidGlassUltra provides liquidGlassUltra,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                // contentWindowInsets 置空：页面自己处理状态栏/导航栏内边距（顶栏铺到状态栏下面，
                // 底栏铺到手势条下面），Scaffold 再压一层就会留出空白边。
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

                            Overlay.Theme -> ThemeScreen(state = state, viewModel = viewModel)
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
                            bottom = 104.dp + navigationBarHeight,
                        ),
                )

                if (state.overlay == null) {
                    CatBottomBar(
                        selected = state.tab,
                        onSelect = viewModel::selectTab,
                        floating = state.settings.floatingBottomBar,
                        liquidGlass = liquidGlass,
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

private data class DockDestination(
    val tab: MainTab,
    val icon: ImageVector,
    val label: String,
)

private val dockDestinations = listOf(
    DockDestination(MainTab.Discover, Icons.Rounded.Explore, "发现"),
    DockDestination(MainTab.Library, Icons.Rounded.Apps, "应用库"),
    DockDestination(MainTab.Settings, Icons.Rounded.Settings, "设置"),
)

/**
 * 底部导航，对齐 prism_ui `NavigationDock`：
 *
 * - 悬浮（默认）：高度 62dp 的全胶囊，距屏幕左右 21dp，最宽 274dp（3 个入口）；
 *   玻璃开启时是真实模糊 + 高光描边的液态玻璃药丸。选中项下方是一枚会弹性滑动的胶囊镜头
 *   （prism `_Lens`：secondary 的浅/深淡色托盘，玻璃下 85% 不透明）。
 * - 贴底：整条抬升面铺到底部并让出手势条，不使用玻璃。
 *
 * 入口自己用无涟漪点击（`indication = null`）：Material 的 ripple 会按每个入口的矩形
 * 画出一块方形高亮，和胶囊镜头叠在一起就成了「方框 + 椭圆框」两块。prism_ui 的 Dock
 * 本来就没有 ripple，反馈来自镜头滑动和按压时图标轻微回弹。
 */
@Composable
private fun CatBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    floating: Boolean,
    liquidGlass: Boolean,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.isCatDark
    val scheme = MaterialTheme.colorScheme
    if (!floating) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(catFloatingBarColor())
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = scheme.onSurface.copy(alpha = 0.14f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dockDestinations.forEach { destination ->
                    DockItem(
                        destination = destination,
                        selected = selected == destination.tab,
                        onClick = { onSelect(destination.tab) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
        return
    }

    val gestureBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomMargin = max(21.dp.value, gestureBar.value).dp
    val capsule = CatShape.pill

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 21.dp, end = 21.dp, bottom = bottomMargin),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 274.dp)
                .fillMaxWidth()
                .height(62.dp)
                .then(
                    if (liquidGlass) {
                        Modifier.catLiquidGlass(
                            shape = capsule,
                            shadowElevation = 8.dp,
                            rimStrength = 1f,
                            blurRadius = 16.dp,
                        )
                    } else {
                        Modifier
                            .shadow(
                                elevation = 8.dp,
                                shape = capsule,
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = if (dark) 0.24f else 0.08f),
                                spotColor = Color.Black.copy(alpha = if (dark) 0.24f else 0.08f),
                            )
                            .background(catFloatingBarColor(), capsule)
                    },
                )
                .clip(capsule)
                .padding(4.dp),
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val cellWidth = maxWidth / dockDestinations.size
                val lensOffset = animateDpAsState(
                    targetValue = cellWidth * selected.ordinal,
                    animationSpec = spring(
                        dampingRatio = 0.74f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "dockLens",
                )
                val lensShape = CatShape.pill
                // 选中镜头：玻璃下是 secondary 的浅/深淡色托盘，实色下是悬浮面上的 8% 淡染。
                val lensColor = if (liquidGlass) {
                    catDockLensColor(scheme)
                } else {
                    catBlend(scheme.onSurface.copy(alpha = 0.08f), catFloatingBarColor())
                }
                Box(
                    modifier = Modifier
                        .offset(x = lensOffset.value)
                        .width(cellWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 3.dp)
                        .clip(lensShape)
                        .background(lensColor, lensShape)
                        .then(
                            if (liquidGlass) {
                                Modifier.border(
                                    width = 1.dp,
                                    brush = Brush.verticalGradient(
                                        0f to Color.White.copy(alpha = if (dark) 0.18f else 0.42f),
                                        1f to Color.White.copy(alpha = 0.04f),
                                    ),
                                    shape = lensShape,
                                )
                            } else {
                                Modifier
                            },
                        ),
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    dockDestinations.forEach { destination ->
                        DockItem(
                            destination = destination,
                            selected = selected == destination.tab,
                            onClick = { onSelect(destination.tab) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DockItem(
    destination: DockDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 无涟漪点击：Material 默认 ripple 的 bounded 状态层是矩形，会和椭圆镜头叠成两层框。
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
        label = "dockPress",
    )
    val content = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .padding(bottom = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = destination.icon,
            contentDescription = destination.label,
            tint = content,
            modifier = Modifier.size(28.dp),
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = destination.label,
            color = content,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
