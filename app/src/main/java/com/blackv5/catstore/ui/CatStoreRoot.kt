package com.blackv5.catstore.ui

import android.app.Activity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Shape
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
import com.blackv5.catstore.ui.components.CatGlassSnackbar
import com.blackv5.catstore.ui.components.AssetPickerDialog
import com.blackv5.catstore.ui.components.LinkRepoDialog
import com.blackv5.catstore.ui.components.LocalCatBackdrop
import com.blackv5.catstore.ui.components.LocalLiquidGlass
import com.blackv5.catstore.ui.components.LocalLiquidGlassUltra
import com.blackv5.catstore.ui.components.catLiquidGlass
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
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.max

@Composable
fun CatStoreRoot(viewModel: StoreViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // 液态玻璃的采样层：页面内容录进这张 GraphicsLayer，底栏玻璃再取回来做模糊 + 折射。
    val backdrop = rememberLayerBackdrop()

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

    // 二级界面打开时主页面不销毁、只在下面左移一小段并压暗（iOS push 的层次感），
    // 这样滚动位置、输入状态、分页位置都不会因为进出二级页丢失。
    val overlayPresent = state.overlay != null
    val mainParallax by animateFloatAsState(
        targetValue = if (overlayPresent) 1f else 0f,
        animationSpec = tween(360, easing = FastOutSlowInEasing),
        label = "mainParallax",
    )
    val overlayInteraction = remember { MutableInteractionSource() }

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
            LocalCatBackdrop provides backdrop,
            LocalLiquidGlass provides liquidGlass,
            LocalLiquidGlassUltra provides liquidGlassUltra,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
            ) {
                // 内容层：主页面 + 二级界面，整层被 layerBackdrop 录制。
                // 底栏玻璃放在这层之外（下面的兄弟节点），才能读回这张图做模糊与折射。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop),
                ) {
                    // 主页面常驻：二级界面进出时它不销毁，只在下面左移 1/4 并压暗，
                    // 滚动位置、输入状态、分页位置全部保留。
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = -size.width * 0.25f * mainParallax
                                val scale = 1f - 0.04f * mainParallax
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - 0.22f * mainParallax
                            },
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
                                HorizontalPager(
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
                            }
                        }
                    }

                    // 二级界面层：AnimatedContent 负责新页推入 / 返回滑出；
                    // 只做 overlay 自身动画，主页面在外面自己同步退让。
                    AnimatedContent(
                        targetState = state.overlay,
                        transitionSpec = { catOverlayTransition() },
                        contentKey = { it?.routeKey() ?: "none" },
                        label = "catOverlay",
                        modifier = Modifier.fillMaxSize(),
                    ) { overlay ->
                        if (overlay != null) {
                            // 全屏外框吃掉空白处的点击，避免透过二级界面点到下面的主页面。
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = overlayInteraction,
                                        indication = null,
                                        onClick = {},
                                    ),
                            ) {
                                when (overlay) {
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
                    }
                }

                // 悬浮底栏：玻璃需要采样内容层，所以放在 layerBackdrop 之外的兄弟层。
                // 进入二级界面时向下滑出并淡出，返回时等旧页快滑走了再滑回来。
                AnimatedVisibility(
                    visible = !overlayPresent,
                    enter = slideInVertically(
                        animationSpec = tween(320, delayMillis = 220, easing = FastOutSlowInEasing),
                    ) { height -> height } + fadeIn(
                        animationSpec = tween(200, delayMillis = 220),
                    ),
                    exit = slideOutVertically(
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                    ) { height -> height / 2 } + fadeOut(
                        animationSpec = tween(160),
                    ),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    CatBottomBar(
                        selected = state.tab,
                        onSelect = viewModel::selectTab,
                        floating = state.settings.floatingBottomBar,
                        liquidGlass = liquidGlass,
                    )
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
                ) { data ->
                    // 自定义成悬浮液态玻璃胶囊（Backdrop 采样根内容层）。
                    CatGlassSnackbar(message = data.visuals.message)
                }
            }
        }
    }

    LinkRepoDialog(state = state, viewModel = viewModel)
    AppPickerDialog(state = state, viewModel = viewModel)
    AssetPickerDialog(state = state, viewModel = viewModel)
}

/**
 * 二级界面的转场规格（iOS 导航推入 / 返回）：
 * - 进入：新页从右侧整屏滑入 + 淡入；主页面在下面同步左移 1/4 屏并压暗（见 mainParallax）；
 * - 返回：旧页整屏向右滑出 + 淡出，主页面同时滑回原位。
 * 时长 340~420ms、FastOutSlowInEasing，和系统级页面转场接近；全程没有硬切。
 */
private fun AnimatedContentTransitionScope<Overlay?>.catOverlayTransition(): ContentTransform {
    return if (targetState != null) {
        // 进入：只有新页在动；null（空内容）直接以 1ms 淡出，不产生多余过渡。
        (
            slideInHorizontally(
                animationSpec = tween(420, easing = FastOutSlowInEasing),
            ) { width -> width } +
                fadeIn(animationSpec = tween(200, delayMillis = 80))
            ).togetherWith(
            fadeOut(animationSpec = tween(1)),
        )
    } else {
        // 返回：旧页整屏右滑 + 淡出；目标为 null（不渲染内容），主页面在下面同步滑回。
        fadeIn(animationSpec = tween(1)).togetherWith(
            slideOutHorizontally(
                animationSpec = tween(340, easing = FastOutSlowInEasing),
            ) { width -> width } +
                fadeOut(animationSpec = tween(260, delayMillis = 80)),
        )
    }
}

/** AnimatedContent 的内容 key：返回主页面（null）与各二级页互不复用组合状态。 */
private fun Overlay.routeKey(): String = when (this) {
    is Overlay.Repo -> "repo:$owner/$repo"
    Overlay.Import -> "import"
    Overlay.About -> "about"
    Overlay.Diagnostics -> "diagnostics"
    Overlay.Theme -> "theme"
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
 * 底部导航，对齐 prism_ui `NavigationDock` + AndroidLiquidGlass 的液态玻璃：
 *
 * - 悬浮（默认）：高度 62dp 的全胶囊，距屏幕左右 21dp，最宽 274dp（3 个入口）。
 *   玻璃开启时用 `Modifier.catLiquidGlass`（Backdrop）真正把下方页面内容做高斯模糊 + 圆角折射，
 *   再叠半透明底色和高光描边；选中项下方是一枚会弹性滑动的胶囊镜头
 *   （prism `_Lens`：secondary 的浅/深淡色托盘，玻璃下压低不透明度让折射透出来）。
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
    // 玻璃折射镜片要求「圆角型」形状才能解出圆角半径，用 CircleShape（50% 即胶囊）。
    val capsule: Shape = CircleShape
    val backdrop = LocalCatBackdrop.current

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
                    if (liquidGlass && backdrop != null) {
                        Modifier.catLiquidGlass(
                            backdrop = backdrop,
                            shape = capsule,
                            blurRadius = 16.dp,
                            lensHeight = 22.dp,
                            lensAmount = 28.dp,
                            shadowElevation = 10.dp,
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
                val lensShape = CircleShape
                // 选中镜头：玻璃下是 secondary 的浅/深淡色托盘（压低不透明度，让折射透出来），
                // 实色下是悬浮面上的 8% 淡染。
                val lensColor = if (liquidGlass) {
                    catDockLensColor(scheme).copy(alpha = 0.55f)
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
