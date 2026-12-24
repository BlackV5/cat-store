package com.blackv5.catstore.ui

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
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
import com.blackv5.catstore.ui.components.rememberCatSurfaceBackdrop
import com.blackv5.catstore.ui.liquid.LiquidBottomTab
import com.blackv5.catstore.ui.liquid.LiquidBottomTabs
import com.blackv5.catstore.ui.screens.AboutScreen
import com.blackv5.catstore.ui.screens.DetailScreen
import com.blackv5.catstore.ui.screens.DiagnosticsScreen
import com.blackv5.catstore.ui.screens.DiscoverScreen
import com.blackv5.catstore.ui.screens.ImportScreen
import com.blackv5.catstore.ui.screens.LibraryScreen
import com.blackv5.catstore.ui.screens.SettingsScreen
import com.blackv5.catstore.ui.screens.ThemeScreen
import com.blackv5.catstore.ui.theme.CatStoreTheme
import com.blackv5.catstore.ui.theme.catFloatingBarColor
import com.blackv5.catstore.ui.theme.isCatDark
import com.blackv5.catstore.ui.theme.rememberDarkTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch
import kotlin.math.max

@Composable
fun CatStoreRoot(viewModel: StoreViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // 液态玻璃的采样层：页面内容录进这张 GraphicsLayer，底栏玻璃再取回来做模糊 + 折射。
    val backdrop = rememberLayerBackdrop()
    // 内容层内部的按钮 / 开关用纯色画布采样，避免在 layerBackdrop 录制范围内自采样。
    val surfaceBackdrop = rememberCatSurfaceBackdrop()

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

    // 二级界面打开时主页面不销毁、只在下面退让并压暗，滚动位置、输入状态、分页位置都保留。
    val overlayPresent = state.overlay != null
    // 全局唯一的页面转场进度：0 = 停在主页面，1 = 二级页完全铺开。
    //
    // 进入和退出共用同一个时长、同一条缓动（互逆，所以进入和退出的观感完全一致），
    // 主页面退让、二级页展开、底栏沉降全部由这一个值驱动；所有二级页（仓库详情 / 导入 /
    // 关于 / 故障日志 / 主题）走同一套「一镜到底」容器展开动画，从用户点下去的位置长出来，
    // 返回时再收回同一个点。
    val overlayMotion = remember { Animatable(if (overlayPresent) 1f else 0f) }
    // 退场时 state.overlay 已经清空，但动画还要把旧页面画完，所以记一下最后显示的二级页。
    val retainedOverlay = remember { mutableStateOf<Overlay?>(null) }
    val activeOverlay = state.overlay
    SideEffect {
        if (activeOverlay != null && retainedOverlay.value != activeOverlay) {
            retainedOverlay.value = activeOverlay
        }
    }
    val shownOverlay = activeOverlay ?: retainedOverlay.value
    // 转场原点（相对根布局的 0..1 归一化坐标）：进入时取用户点击的位置，退出沿用进入时的原点。
    val motionOrigin = remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    // 根布局尺寸与最近一次按下的位置（根坐标），用于算上面的原点。
    val rootSize = remember { mutableStateOf(IntSize.Zero) }
    val lastPress = remember { mutableStateOf<Offset?>(null) }
    // 动画结束后把底栏从组合里拿掉（否则空转着采样背景层很费）；恢复时先装回去再动画。
    var dockComposed by remember { mutableStateOf(!overlayPresent) }
    LaunchedEffect(overlayPresent) {
        if (overlayPresent) {
            val size = rootSize.value
            val press = lastPress.value
            motionOrigin.value = if (size.width > 0 && size.height > 0 && press != null) {
                Offset(
                    (press.x / size.width).coerceIn(0f, 1f),
                    (press.y / size.height).coerceIn(0f, 1f),
                )
            } else {
                Offset(0.5f, 0.5f)
            }
            overlayMotion.animateTo(
                targetValue = 1f,
                animationSpec = tween(OverlayMotionMillis, easing = OverlayEasing),
            )
            if (overlayMotion.value == 1f) dockComposed = false
        } else {
            dockComposed = true
            overlayMotion.animateTo(
                targetValue = 0f,
                animationSpec = tween(OverlayMotionMillis, easing = OverlayEasing),
            )
            // 退场动画播完再清详情/导入数据，保证缩回去的过程中页面内容还在。
            viewModel.clearOverlayContent()
        }
    }
    // 只在进度离开 0 时才需要继续画二级页；用 derivedStateOf 把「每帧变化的进度」收敛成布尔值，
    // 避免根布局每一帧都重组（所有动画数值都在 graphicsLayer 的 lambda 里按绘制阶段读取）。
    val overlayAnimating by remember { derivedStateOf { overlayMotion.value > 0f } }
    val overlayRendered = overlayPresent || overlayAnimating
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
                    .background(MaterialTheme.colorScheme.background)
                    .onSizeChanged { rootSize.value = it }
                    // 只旁听、不消费：记住最近一次按下的位置，作为二级页「一镜到底」的展开原点。
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Final)
                                if (event.type == PointerEventType.Press) {
                                    event.changes.firstOrNull()?.let { lastPress.value = it.position }
                                }
                            }
                        }
                    },
            ) {
                // 内容层：主页面 + 二级界面，整层被 layerBackdrop 录制。
                // 底栏玻璃放在这层之外（下面的兄弟节点），才能读回这张图做模糊与折射。
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop),
                ) {
                    CompositionLocalProvider(LocalCatBackdrop provides surfaceBackdrop) {
                    // 主页面常驻：二级界面进出时它不销毁，按同一进度整体缩小并压暗退到后面
                    // （「一镜到底」的景深：旧页面往后收，新页面从中间展开），
                    // 滚动位置、输入状态、分页位置全部保留。压暗用黑色遮罩而不是 alpha：
                    // 浅色主题下页面 alpha 叠在白底上等于没压暗。
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val scale = 1f - 0.06f * overlayMotion.value
                                scaleX = scale
                                scaleY = scale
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
                        if (overlayRendered) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    // graphicsLayer 必须写在 background 前面（左边）：修饰符从左往右
                                    // 一层层包住后面的内容，写在后面的话背景在层外，alpha 管不到它，
                                    // 遮罩会一直是不透明纯黑。
                                    .graphicsLayer { alpha = 0.34f * overlayMotion.value }
                                    .background(Color.Black),
                            )
                        }
                    }

                    // 二级界面层：所有二级页共用同一套「一镜到底」容器展开转场——
                    // 以点击位置为原点，整页从 [OverlayStartScale] 倍放大到 1 倍铺满，
                    // 圆角同步从 28dp 收平、前 30% 进度内透明度提满（避免两张页面长时间叠影）。
                    // 进入与退出是同一段动画的正反播放：返回时页面缩回点开它的位置。
                    if (overlayRendered && shownOverlay != null) {
                        // 全屏外框吃掉空白处的点击，避免透过二级界面点到下面的主页面。
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = overlayMotion.value
                                    val s = OverlayStartScale + (1f - OverlayStartScale) * p
                                    val origin = motionOrigin.value
                                    transformOrigin = TransformOrigin(origin.x, origin.y)
                                    scaleX = s
                                    scaleY = s
                                    alpha = (p / 0.30f).coerceIn(0f, 1f)
                                    val radius = 28.dp.toPx() * (1f - p)
                                    shape = RoundedCornerShape(radius)
                                    clip = radius > 0.5f
                                }
                                .clickable(
                                    interactionSource = overlayInteraction,
                                    indication = null,
                                    onClick = {},
                                ),
                        ) {
                            key(shownOverlay.routeKey()) {
                                when (shownOverlay) {
                                    is Overlay.Repo -> DetailScreen(
                                        state = state,
                                        viewModel = viewModel,
                                        owner = shownOverlay.owner,
                                        repo = shownOverlay.repo,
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
                }

                // 悬浮底栏：玻璃需要采样内容层，所以放在 layerBackdrop 之外的兄弟层。
                // 随转场进度整体下沉 / 升回，不做淡入淡出：玻璃节点带 alpha < 1 时，
                // 半透明的玻璃会和下面没模糊的页面混合，底下的字就「透」进底栏里（v1.0.37 修）。
                if (dockComposed) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .graphicsLayer { translationY = size.height * overlayMotion.value },
                    ) {
                        CatBottomBar(
                            selected = state.tab,
                            onSelect = viewModel::selectTab,
                            floating = state.settings.floatingBottomBar,
                            liquidGlass = liquidGlass,
                        )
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
 * 全局页面转场参数（二级界面「一镜到底」式容器展开）。
 *
 * 进入与退出都用同一组参数（同一段动画的正反播放），所以「进去」和「回来」的节奏完全一致；
 * 所有二级页共用这套参数，不存在某个页面动画不一样的情况。
 * 缓动取 Material 的强调型减速曲线：起步快、收尾慢，展开感更连贯。
 */
private const val OverlayMotionMillis = 360
private const val OverlayStartScale = 0.84f
private val OverlayEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** 二级页的内容 key：不同二级页之间不复用组合状态。 */
private fun Overlay.routeKey(): String = when (this) {
    is Overlay.Repo -> "repo:$owner/$repo:${packageName.orEmpty()}"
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
 * 底部导航：液态玻璃开启时直接使用 AndroidLiquidGlass 的 [LiquidBottomTabs] / [LiquidBottomTab]
 * （vibrancy + blur 8dp + lens 24dp 胶囊 + 拖动/按下镜片），不再自绘镜片与弹簧。
 * 关闭液态玻璃或贴底模式下退回普通实色底栏，入口仍是同一套 [LiquidBottomTab]。
 */
@Composable
private fun CatBottomBar(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    floating: Boolean,
    liquidGlass: Boolean,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalCatBackdrop.current
    val gestureBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomMargin = max(21.dp.value, gestureBar.value).dp
    val ultra = LocalLiquidGlassUltra.current

    if (floating && liquidGlass && backdrop != null) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(start = 21.dp, end = 21.dp, bottom = bottomMargin),
            contentAlignment = Alignment.Center,
        ) {
            // AndroidLiquidGlass 的 LiquidBottomTabs：64dp 胶囊玻璃 + 56dp 镜片 + 按压镜片放大 1.2 倍。
            LiquidBottomTabs(
                selectedTabIndex = { selected.ordinal },
                onTabSelected = { onSelect(MainTab.entries[it]) },
                backdrop = backdrop,
                tabsCount = dockDestinations.size,
                intensity = if (ultra) 0.8485f else 1f,
                modifier = Modifier
                    .widthIn(max = 274.dp)
                    .fillMaxWidth(),
            ) {
                val isLightTheme = !MaterialTheme.colorScheme.isCatDark
                val contentColor = if (isLightTheme) Color.Black else Color.White
                val iconColorFilter = ColorFilter.tint(contentColor)
                dockDestinations.forEach { destination ->
                    val painter = rememberVectorPainter(destination.icon)
                    LiquidBottomTab(onClick = { onSelect(destination.tab) }) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .paint(painter, colorFilter = iconColorFilter),
                        )
                        BasicText(
                            text = destination.label,
                            style = TextStyle(color = contentColor, fontSize = 12.sp),
                        )
                    }
                }
            }
        }
        return
    }

    if (!floating) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(catFloatingBarColor())
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SolidDockTabs(selected = selected, onSelect = onSelect)
            }
        }
        return
    }

    // 悬浮但关闭液态玻璃：实色胶囊。
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 21.dp, end = 21.dp, bottom = bottomMargin),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 274.dp)
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.10f),
                    spotColor = Color.Black.copy(alpha = 0.10f),
                )
                .background(catFloatingBarColor(), CircleShape)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SolidDockTabs(selected = selected, onSelect = onSelect)
        }
    }
}

@Composable
private fun RowScope.SolidDockTabs(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    dockDestinations.forEach { destination ->
        val tint = if (selected == destination.tab) scheme.primary else scheme.onSurfaceVariant
        val painter = rememberVectorPainter(destination.icon)
        val filter = ColorFilter.tint(tint)
        LiquidBottomTab(onClick = { onSelect(destination.tab) }) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .paint(painter, colorFilter = filter),
            )
            BasicText(
                text = destination.label,
                style = TextStyle(color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            )
        }
    }
}
