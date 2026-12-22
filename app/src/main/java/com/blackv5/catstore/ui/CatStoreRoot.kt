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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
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
import com.blackv5.catstore.ui.components.catLensGlass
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
import kotlinx.coroutines.launch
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
                        highlighted = selected == destination.tab,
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

    // ===== 交互参数逐项对齐 FlClash 所用的 prism_ui NavigationDock =====
    // 三套弹簧（Flutter SpringDescription 换算到 Compose，均 mass=1）：
    // - 按压整条胶囊放大 _pressSpring：stiffness 311 / dampingRatio 0.593；
    // - 镜片抬起 _liftSpring：250ms 临界（k = 4π² / 0.25² ≈ 631.65，ζ = 1）；
    // - 镜片滑动 _travelSpring：400ms bounce 0.15（k = 4π² / 0.4² ≈ 246.74，ζ = 1 - 0.15 = 0.85）。
    var pressedIndex by remember { mutableStateOf<Int?>(null) }
    // 松开后辉光还在淡出，用最近一次按下的格位当光斑中心。
    var glowIndex by remember { mutableStateOf(0) }
    val swell by animateFloatAsState(
        targetValue = if (pressedIndex != null) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.593f, stiffness = 311f),
        label = "dockSwell",
    )
    val lift by animateFloatAsState(
        targetValue = if (pressedIndex != null) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 631.65f),
        label = "dockLift",
    )
    // 手指落点辉光：按下 100ms 临界弹入、松开 500ms 临界淡出；
    // 强度 = _glowPeak(0.06) × glow²，reach = 28dp × (1 + 3 × spread)，wash = 0.7。
    val glow = remember { Animatable(0f) }
    val glowSpread = remember { Animatable(1f) }
    LaunchedEffect(pressedIndex != null) {
        if (pressedIndex != null) {
            glowSpread.snapTo(0f)
            glow.animateTo(1f, spring(dampingRatio = 1f, stiffness = 3947.85f))
        } else {
            launch { glow.animateTo(0f, spring(dampingRatio = 1f, stiffness = 157.91f)) }
            glowSpread.animateTo(1f, spring(dampingRatio = 1f, stiffness = 157.91f))
        }
    }
    // 指下即把镜片吸过去；松手若取消按压镜片滑回原选中项。
    val lensTarget = pressedIndex ?: selected.ordinal
    val lensPos by animateFloatAsState(
        targetValue = lensTarget.toFloat(),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 246.74f),
        label = "dockLens",
    )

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
                .graphicsLayer {
                    // prism 的 ElasticPress.growthOf(panel.longestSide, maxGrowth = 16dp)：
                    // min(2 × 1/8, 16 / width) —— 274dp 宽时为 5.84%。
                    val growth = minOf(0.25f, 16.dp.toPx() / size.width)
                    val scale = 1f + growth * swell
                    scaleX = scale
                    scaleY = scale
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (liquidGlass && backdrop != null) {
                            // 对齐 FlClash / prism_ui `LiquidGlassStyle.pill`：
                            // 15.6dp 雾化 + bevel 20dp / refraction 60dp（按胶囊半高自动收敛到 15.5 / 31dp）
                            // + 上下沿 0.35 柔光（宽 1.97dp）+ 浅色发丝暗线 + 无自带投影
                            //（prism 的玻璃底栏 `_DockSurface` 不传 shadows，只有抬起的镜片带投影）。
                            Modifier.catLiquidGlass(
                                backdrop = backdrop,
                                shape = capsule,
                                blurRadius = 15.6.dp,
                                shadowElevation = 0.dp,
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
                    // 不裁切外层：按下抬起的镜片要能像 prism 那样略微鼓出胶囊 4dp。
                    .padding(4.dp),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val count = dockDestinations.size
                    // prism _DockLayout.even（≤3 个入口）：
                    // lens = (span + barPadding*2*(count-1)) / count，cells = lens - overlap，
                    // inset = overlap / 2。3 个入口、内宽 266dp 时：lens 94、overlap 8、cell 86。
                    val barPadding = 4.dp
                    val lensWidth = if (count > 1) {
                        (maxWidth + barPadding * 2 * (count - 1)) / count
                    } else {
                        maxWidth
                    }
                    val overlap = if (count > 1) (lensWidth * count - maxWidth) / (count - 1) else 0.dp
                    val inset = overlap / 2
                    val cellWidth = lensWidth - overlap

                    // 抬起：_lensGrowth(8) × 2 × lift，宽高各 +16dp（54 → 70 高，超出胶囊上下各 4dp）。
                    val lensGrowth = 16.dp * lift
                    val currentLensWidth = lensWidth + lensGrowth
                    val currentLensHeight = maxHeight + lensGrowth
                    // 镜片中心在对应格中心：lensLeft = cell*pos + cell/2 - lens/2，化简即 cell*pos - growth/2。
                    val lensLeft = cellWidth * lensPos - lensGrowth / 2
                    val lensTop = (maxHeight - currentLensHeight) / 2

                    // 选中托盘：prism `_Lens` 玻璃下是 secondary 浅 90 / 深 4 的 0.85 托盘，
                    // 随抬起（lift）线性淡出到透明，露出镜片玻璃；无玻璃时是 8% onSurface 淡染。
                    val lensColor = if (liquidGlass) {
                        catDockLensColor(scheme).copy(alpha = 0.85f * (1f - lift))
                    } else {
                        catBlend(
                            scheme.onSurface.copy(alpha = 0.08f * (1f + swell)),
                            catFloatingBarColor(),
                        )
                    }

                    // 手指落点的柔光（prism `LiquidGlassGlow`）：
                    // strength = 0.06 × glow²，wash=0.7 均匀铺满 + 0.3 的中心高斯（reach 28dp 随释放扩到 4 倍）。
                    val glowStrength = 0.06f * glow.value * glow.value
                    if (glowStrength > 0.0005f) {
                        val centerX = inset + cellWidth * (glowIndex + 0.5f)
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawRect(Color.White.copy(alpha = glowStrength * 0.7f))
                            val reach = 28.dp.toPx() * (1f + 3f * glowSpread.value)
                            val center = Offset(centerX.toPx(), size.height / 2f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0f to Color.White.copy(alpha = glowStrength * 0.3f),
                                    1f to Color.Transparent,
                                    center = center,
                                    radius = reach,
                                ),
                                radius = reach,
                                center = center,
                            )
                        }
                    }

                    // 选中镜头托盘
                    Box(
                        modifier = Modifier
                            .offset(x = lensLeft, y = lensTop)
                            .size(width = currentLensWidth, height = currentLensHeight)
                            .clip(CircleShape)
                            .background(lensColor, CircleShape),
                    )
                    // 抬起后的清透镜片（prism `_GlassLens`）：仅玻璃材质 + 有抬起进度时画。
                    if (liquidGlass && backdrop != null && lift > 0.001f) {
                        Box(
                            modifier = Modifier
                                .offset(x = lensLeft, y = lensTop)
                                .size(width = currentLensWidth, height = currentLensHeight)
                                .catLensGlass(backdrop = backdrop, shape = CircleShape, lift = lift),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = inset),
                    ) {
                        dockDestinations.forEachIndexed { index, destination ->
                            DockItem(
                                destination = destination,
                                // prism 里镜片覆盖到的入口用 primary 着色（暗色再乘 lensContent.brightness 1.33），
                                // 其余一律 onSurfaceVariant；按下时镜片滑到按下的格位，着色也跟着走。
                                highlighted = index == lensTarget,
                                magnify = if (index == lensTarget) 1f + 0.16f * lift else 1f,
                                onPressChange = { down ->
                                    if (down) {
                                        pressedIndex = index
                                        glowIndex = index
                                    } else if (pressedIndex == index) {
                                        pressedIndex = null
                                    }
                                },
                                onClick = { onSelect(destination.tab) },
                                modifier = Modifier
                                    .width(cellWidth)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockItem(
    destination: DockDestination,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 悬浮底栏抬起时镜片内条目放大（prism `_lensMagnify = 0.16`）；贴底栏保持 1。 */
    magnify: Float = 1f,
    onPressChange: ((Boolean) -> Unit)? = null,
) {
    // 无涟漪点击：Material 默认 ripple 的 bounded 状态层是矩形，会和椭圆镜头叠成两层框。
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val currentOnPressChange by rememberUpdatedState(onPressChange)
    LaunchedEffect(pressed) { currentOnPressChange?.invoke(pressed) }
    // 贴底栏没有整条胶囊的弹性反馈，保留一点按压缩小作为触感反馈；
    // 悬浮底栏则由整条底栏微胀 + 镜片抬起 + 条目放大来表达，不再缩小。
    val fallbackPressScale by animateFloatAsState(
        targetValue = if (pressed && onPressChange == null) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.593f, stiffness = 311f),
        label = "dockItemPress",
    )
    val scheme = MaterialTheme.colorScheme
    val content = if (highlighted) {
        // prism `LensContent.lit`：standard 档下暗色把 primary 各通道 ×1.33（上限 1），浅色不变。
        if (scheme.isCatDark) catLitPrimary(scheme.primary, 1.33f) else scheme.primary
    } else {
        scheme.onSurfaceVariant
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
                scaleX = magnify * fallbackPressScale
                scaleY = magnify * fallbackPressScale
            }
            // prism item 内边距：左右 _labelInset 2dp、下 _contentLift 1dp。
            .padding(start = 2.dp, end = 2.dp, bottom = 1.dp),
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

/** prism `LensContent.lit`：把颜色的 sRGB 通道按系数放大并截到 1（暗色 primary 提亮 1.33）。 */
private fun catLitPrimary(color: Color, factor: Float): Color = Color(
    red = (color.red * factor).coerceAtMost(1f),
    green = (color.green * factor).coerceAtMost(1f),
    blue = (color.blue * factor).coerceAtMost(1f),
    alpha = color.alpha,
)
