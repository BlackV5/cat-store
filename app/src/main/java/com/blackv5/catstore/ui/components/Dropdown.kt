package com.blackv5.catstore.ui.components

import android.view.SoundEffectConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.blackv5.catstore.ui.theme.CatShape
import com.blackv5.catstore.ui.theme.catCardColor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 下拉菜单（交互照搬 FlClash）：
 *
 * 1. 触发器由 [catMenuTrigger] 接管指针事件，**按下瞬间**就打开菜单，不等点击抬起；
 * 2. 菜单打开后自己处理指针：手指在菜单项上滑动时高亮跟随并播放选择音效，松手才确认选中，
 *    滑出菜单再松手只取消选择不触发任何项；
 * 3. 带子菜单的项（[CatSubMenuItem]）由手指停留（dwell）触发弹性展开 / 折叠；
 * 4. 面板被按压时轻微膨胀，手指滑出菜单边缘时向手指方向弹性拉伸。
 *
 * 弹窗用全屏、非聚焦的 Popup 承载（自绘一层透明遮罩）：菜单窗口不抢主窗口焦点，
 * 才能让「从触发器按住一路滑进菜单再松手」这同一个手势的移动 / 抬起事件保持在主窗口，
 * 由触发器转发给 [CatMenuState]。点击外部、返回键都会关闭菜单。
 */
@Composable
fun rememberCatMenuState(): CatMenuState = remember { CatMenuState() }

/** 菜单项注册进 [CatMenuState] 的信息，供命中测试与松手确认。 */
@Stable
internal class CatMenuItemEntry(
    val key: Any,
    val parentKey: Any?,
    enabled: Boolean,
    val hasSubmenu: Boolean,
    action: (() -> Unit)?,
) {
    var enabled by mutableStateOf(enabled)
    var action: (() -> Unit)? = action
    var rect by mutableStateOf(Rect.Zero)
}

/** 子菜单槽位：保存展开状态、标题行位置以及子菜单内容。 */
@Stable
internal class CatSubmenuSlot(
    val key: Any,
    val content: @Composable () -> Unit,
) {
    var expanded by mutableStateOf(false)
    var headerScreen by mutableStateOf(Rect.Zero)
}

@Stable
class CatMenuState internal constructor() {
    var expanded by mutableStateOf(false)
        private set

    /** 触发器最近一次的屏幕区域，供没有手势上下文时（无障碍 / 长按）定位菜单。 */
    internal var defaultAnchorScreen = Rect.Zero

    /** 本次弹出时的锚点屏幕区域（按下点或触发器区域）。 */
    internal var anchorScreen = Rect.Zero
        private set

    /** 手指是否还按在屏幕 / 菜单上（驱动菜单的膨胀与高亮）。 */
    internal var pressed by mutableStateOf(false)
        private set

    /** 手指当前的屏幕坐标，null 表示已抬起。 */
    internal var pointerScreen by mutableStateOf<Offset?>(null)
        private set

    /** 主面板未做弹性变换时的屏幕区域。 */
    internal var panelScreen = Rect.Zero

    /** 子菜单面板的屏幕区域（用于判断手指是否还在菜单内）。 */
    internal val submenuScreens = mutableStateMapOf<Any, Rect>()

    internal val entries = mutableStateMapOf<Any, CatMenuItemEntry>()

    internal val submenus = mutableStateMapOf<Any, CatSubmenuSlot>()

    private var hasEnteredMenu = false

    /** 手指当前悬停 / 按住的菜单项；手指移出所有项或抬起时为 null。 */
    val highlightedKey: Any?
        get() {
            if (!pressed) return null
            val point = pointerScreen ?: return null
            var best: CatMenuItemEntry? = null
            for (entry in entries.values) {
                if (!entry.enabled || !entry.rect.contains(point)) continue
                if (best == null || entry.rect.width * entry.rect.height < best.rect.width * best.rect.height) {
                    best = entry
                }
            }
            return best?.key
        }

    /** 打开菜单（锚定在触发器最近一次的位置）。 */
    fun open() {
        openInternal(defaultAnchorScreen, null)
    }

    /** 打开菜单并指定屏幕锚点（长按行 / 卡片时用行或落点作锚）。 */
    fun open(anchorScreen: Rect) {
        openInternal(anchorScreen, null)
    }

    fun dismiss() {
        expanded = false
        pressed = false
        pointerScreen = null
        hasEnteredMenu = false
        panelScreen = Rect.Zero
        submenuScreens.clear()
    }

    internal fun rememberDefaultAnchor(rect: Rect) {
        defaultAnchorScreen = rect
    }

    internal fun openFromTrigger(anchorScreen: Rect, pointer: Offset) {
        openInternal(if (anchorScreen == Rect.Zero) defaultAnchorScreen else anchorScreen, pointer)
    }

    private fun openInternal(anchor: Rect, pointer: Offset?) {
        if (expanded) {
            // 已经打开（按钮自身的点击回调在抬起时又调一次 open）：只接上手指，不重置高亮。
            if (pointer != null) {
                pressed = true
                pointerScreen = pointer
                if (isInMenu(pointer)) hasEnteredMenu = true
            }
            return
        }
        anchorScreen = anchor
        panelScreen = Rect.Zero
        submenuScreens.clear()
        pressed = pointer != null
        pointerScreen = pointer
        hasEnteredMenu = false
        expanded = true
    }

    internal fun pressAt(screen: Offset) {
        pressed = true
        pointerScreen = screen
        if (isInMenu(screen)) hasEnteredMenu = true
    }

    internal fun moveTo(screen: Offset) {
        if (!expanded) return
        pressed = true
        pointerScreen = screen
        if (isInMenu(screen)) hasEnteredMenu = true
    }

    /** 松手：有高亮项就确认选中；滑出菜单再松手只取消，不选中；在触发器上直接松手保持菜单打开。 */
    internal fun releaseAt(screen: Offset) {
        if (!expanded) {
            cancelPointer()
            return
        }
        val key = highlightedKey
        val inside = isInMenu(screen)
        val entered = hasEnteredMenu
        pressed = false
        pointerScreen = null
        hasEnteredMenu = false
        if (key != null) {
            val entry = entries[key]
            if (entry != null && entry.enabled) {
                if (entry.hasSubmenu) {
                    // 标题行：松手展开（已展开则保持），菜单不关闭。
                    if (submenus[key]?.expanded != true) toggleSubmenu(key)
                } else {
                    val action = entry.action
                    dismiss()
                    action?.invoke()
                }
                return
            }
        }
        when {
            inside -> Unit
            entered -> dismiss()
            else -> Unit
        }
    }

    internal fun cancelPointer() {
        pressed = false
        pointerScreen = null
        hasEnteredMenu = false
    }

    internal fun isInMenu(point: Offset): Boolean {
        if (panelScreen.contains(point)) return true
        return submenuScreens.values.any { it.contains(point) }
    }

    internal fun toggleSubmenu(key: Any) {
        val slot = submenus[key] ?: return
        slot.expanded = !slot.expanded
    }

    /** 高亮移到别的项时，收起与当前项无关的已展开子菜单（保留当前项所属的那一层）。 */
    internal fun collapseSubmenusOutside(key: Any) {
        val ancestors = mutableSetOf<Any>()
        var current: Any? = entries[key]?.parentKey
        while (current != null) {
            ancestors.add(current)
            current = entries[current]?.parentKey
        }
        submenus.values.forEach { slot ->
            if (slot.expanded && slot.key !in ancestors) slot.expanded = false
        }
    }
}

/** 菜单内容的本地上下文：菜单项靠它注册命中区域、高亮与松手确认。 */
val LocalCatMenuState = staticCompositionLocalOf<CatMenuState?> { null }

/** 子菜单内容里的菜单项需要知道自己属于哪个子菜单标题。 */
private val LocalCatMenuParentKey = staticCompositionLocalOf<Any?> { null }

/** 子菜单停留展开时长。 */
private const val CatMenuDwellMillis = 380L

/** 触发器的坐标（屏幕像素）：按屏幕坐标做命中测试，弹窗与主窗口的坐标系互不影响。 */
internal fun LayoutCoordinates.screenRect(): Rect {
    if (!isAttached) return Rect.Zero
    val topLeft = localToScreen(Offset.Zero)
    return Rect(topLeft, Size(size.width.toFloat(), size.height.toFloat()))
}

// ---------------------------------------------------------------------------------------------
// 触发器手势：按下即开（Press） / 长按打开（LongPress）
// ---------------------------------------------------------------------------------------------

enum class CatMenuTriggerMode { Press, LongPress }

/**
 * 接管触发器的指针事件：
 * - [CatMenuTriggerMode.Press]：按下瞬间打开菜单并消费事件，按钮自身的点击 / 长按提示失效；
 *   手指不抬起继续滑动时，把屏幕坐标转发给菜单做高亮跟随，松手由菜单确认。
 * - [CatMenuTriggerMode.LongPress]：长按到时间才打开菜单（未到时间抬起则触发 [onTap]），
 *   之后同样把手势转发给菜单，实现按住拖选；用于整张卡片 / 行。
 */
@Composable
fun Modifier.catMenuTrigger(
    state: CatMenuState,
    mode: CatMenuTriggerMode = CatMenuTriggerMode.Press,
    enabled: Boolean = true,
    onTap: (() -> Unit)? = null,
): Modifier {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val coordinatesRef = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val currentState by rememberUpdatedState(state)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnTap by rememberUpdatedState(onTap)

    return this
        .onGloballyPositioned { coordinates ->
            coordinatesRef[0] = coordinates
            if (coordinates.isAttached) currentState.rememberDefaultAnchor(coordinates.screenRect())
        }
        .pointerInput(mode) {
            awaitEachGesture {
                if (!currentEnabled) return@awaitEachGesture
                // Press 模式要抢在按钮自身的 clickable 之前拿到按下；LongPress 模式沿用
                // detectTapGestures 的规则：子按钮已经消费的按下不算卡片手势。
                val down = awaitFirstDown(requireUnconsumed = mode == CatMenuTriggerMode.LongPress)
                val coordinates = coordinatesRef[0]
                fun screenAt(position: Offset): Offset =
                    coordinates?.takeIf { it.isAttached }?.localToScreen(position) ?: position

                if (mode == CatMenuTriggerMode.Press) {
                    down.consume()
                    val anchor = coordinates?.takeIf { it.isAttached }?.screenRect() ?: Rect.Zero
                    val start = screenAt(down.position)
                    currentState.openFromTrigger(anchor, start)
                    var released = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val pointer = screenAt(change.position)
                            if (change.changedToUpIgnoreConsumed()) {
                                change.consume()
                                released = true
                                currentState.releaseAt(pointer)
                                break
                            }
                            change.consume()
                            currentState.moveTo(pointer)
                        }
                    } finally {
                        if (!released) currentState.cancelPointer()
                    }
                    return@awaitEachGesture
                }

                // 长按：先等一小段时间，期间抬起是普通点击；到时间才打开菜单并继续跟踪这根手指。
                var endedWithUp = false
                var cancelled = false
                var finished = false
                val timedOut = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (!finished) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            finished = true
                            break
                        }
                        if (change.changedToUpIgnoreConsumed()) {
                            endedWithUp = true
                            finished = true
                            break
                        }
                        if (change.isConsumed) {
                            cancelled = true
                            finished = true
                            break
                        }
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            cancelled = true
                            finished = true
                            break
                        }
                    }
                    Unit
                } == null

                if (!timedOut) {
                    if (endedWithUp && !cancelled) currentOnTap?.invoke()
                    return@awaitEachGesture
                }

                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                val start = screenAt(down.position)
                val anchor = Rect(start.x, start.y, start.x + 1f, start.y + 1f)
                currentState.openFromTrigger(anchor, start)
                var released = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val pointer = screenAt(change.position)
                        change.consume()
                        if (change.changedToUpIgnoreConsumed()) {
                            released = true
                            currentState.releaseAt(pointer)
                            break
                        }
                        currentState.moveTo(pointer)
                    }
                } finally {
                    if (!released) currentState.cancelPointer()
                }
            }
        }
}

// ---------------------------------------------------------------------------------------------
// 弹窗与面板
// ---------------------------------------------------------------------------------------------

@Composable
fun CatDropdownMenu(
    state: CatMenuState,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    offset: DpOffset = DpOffset.Zero,
    minWidth: Dp = 248.dp,
    content: @Composable () -> Unit,
) {
    if (!state.expanded) return
    BackHandler { state.dismiss() }
    Popup(
        popupPositionProvider = FullScreenPopupPositionProvider,
        properties = PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            excludeFromSystemGesture = false,
            clippingEnabled = false,
        ),
    ) {
        CompositionLocalProvider(LocalCatMenuState provides state) {
            CatMenuPopup(
                state = state,
                modifier = modifier,
                title = title,
                subtitle = subtitle,
                offset = offset,
                minWidth = minWidth,
                content = content,
            )
        }
    }
}

/** 全屏弹窗：从父窗口原点铺满，面板位置由 [CatMenuPopup] 用屏幕坐标换算。 */
private object FullScreenPopupPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

private data class ElasticTarget(
    val scale: Float,
    val stretchX: Float,
    val stretchY: Float,
)

@Composable
private fun CatMenuPopup(
    state: CatMenuState,
    modifier: Modifier,
    title: String?,
    subtitle: String?,
    offset: DpOffset,
    minWidth: Dp,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val origin = remember { mutableStateOf<Offset?>(null) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }

    // 声音：高亮项切换时播放系统选择音（和 Flutter SystemSoundType.click 同一条通道）。
    val highlighted = state.highlightedKey
    LaunchedEffect(highlighted) {
        if (highlighted != null) {
            runCatching { view.playSoundEffect(SoundEffectConstants.CLICK) }
        }
    }
    // 子菜单：手指停留在带子菜单的标题上，一段时间后自动展开 / 折叠；
    // 移到无关的项上则把已展开的子菜单收起来。
    LaunchedEffect(highlighted) {
        if (highlighted == null) return@LaunchedEffect
        val entry = state.entries[highlighted] ?: return@LaunchedEffect
        if (entry.hasSubmenu) {
            delay(CatMenuDwellMillis)
            if (state.highlightedKey == highlighted) state.toggleSubmenu(highlighted)
        } else {
            state.collapseSubmenusOutside(highlighted)
        }
    }

    val originNow = origin.value
    val anchor = state.anchorScreen

    // 面板位置：触发器在右半屏右对齐、否则左对齐，再夹进屏幕边距；下方放不下翻到上方。
    val panelOffset = if (originNow != null && rootSize.width > 0 && panelSize.width > 0) {
        val margin = with(density) { 8.dp.toPx() }
        val gap = with(density) { 6.dp.toPx() }
        val offsetX = with(density) { offset.x.toPx() }
        val offsetY = with(density) { offset.y.toPx() }
        val localAnchor = anchor.translate(-originNow.x, -originNow.y)
        val maxX = (rootSize.width - margin - panelSize.width).coerceAtLeast(margin)
        val preferredX = if (localAnchor.center.x > rootSize.width / 2f) {
            localAnchor.right - panelSize.width
        } else {
            localAnchor.left
        }
        val x = (preferredX + offsetX).coerceIn(margin, maxX)
        val maxY = (rootSize.height - margin - panelSize.height).coerceAtLeast(margin)
        val below = localAnchor.bottom + gap + offsetY
        val y = if (below > maxY) {
            val above = localAnchor.top - gap - panelSize.height + offsetY
            (if (above >= margin) above else maxY).coerceIn(margin, maxY)
        } else {
            below.coerceIn(margin, maxY)
        }
        IntOffset(x.roundToInt(), y.roundToInt())
    } else {
        IntOffset.Zero
    }

    val placed = originNow != null && panelSize.width > 0
    val panelScreen = if (placed) {
        Rect(
            left = originNow!!.x + panelOffset.x,
            top = originNow.y + panelOffset.y,
            right = originNow.x + panelOffset.x + panelSize.width,
            bottom = originNow.y + panelOffset.y + panelSize.height,
        )
    } else {
        Rect.Zero
    }
    SideEffect { state.panelScreen = panelScreen }

    // 弹性：按在菜单上轻微膨胀；手指滑出菜单边缘时向手指方向拉伸（带阻尼，松手弹回）。
    val scaleAnim = remember { Animatable(1f) }
    val stretchXAnim = remember { Animatable(0f) }
    val stretchYAnim = remember { Animatable(0f) }
    val maxStretchPx = with(density) { 16.dp.toPx() }
    LaunchedEffect(state) {
        snapshotFlow {
            val pointer = state.pointerScreen
            val bounds = state.panelScreen
            if (!state.pressed || pointer == null || bounds == Rect.Zero) {
                ElasticTarget(1f, 0f, 0f)
            } else {
                val dx = when {
                    pointer.x < bounds.left -> pointer.x - bounds.left
                    pointer.x > bounds.right -> pointer.x - bounds.right
                    else -> 0f
                }
                val dy = when {
                    pointer.y < bounds.top -> pointer.y - bounds.top
                    pointer.y > bounds.bottom -> pointer.y - bounds.bottom
                    else -> 0f
                }
                val inside = dx == 0f && dy == 0f
                ElasticTarget(
                    scale = if (inside) 1.018f else 1.006f,
                    stretchX = (dx * 0.22f).coerceIn(-maxStretchPx, maxStretchPx),
                    stretchY = (dy * 0.18f).coerceIn(-maxStretchPx, maxStretchPx),
                )
            }
        }.collectLatest { target ->
            coroutineScope {
                launch {
                    scaleAnim.animateTo(
                        targetValue = target.scale,
                        animationSpec = spring(dampingRatio = 0.45f, stiffness = 420f),
                    )
                }
                launch {
                    stretchXAnim.animateTo(
                        targetValue = target.stretchX,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
                    )
                }
                launch {
                    stretchYAnim.animateTo(
                        targetValue = target.stretchY,
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = 500f),
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { rootSize = it }
            .onGloballyPositioned { coordinates ->
                if (coordinates.isAttached) {
                    val position = coordinates.localToScreen(Offset.Zero)
                    if (origin.value != position) origin.value = position
                }
            }
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val base = origin.value ?: Offset.Zero
                    val startScreen = base + down.position
                    if (!state.isInMenu(startScreen)) {
                        // 菜单外按下：吃掉这次按压并关闭，不穿透到下层页面。
                        down.consume()
                        state.dismiss()
                        return@awaitEachGesture
                    }
                    down.consume()
                    state.pressAt(startScreen)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        val currentBase = origin.value ?: Offset.Zero
                        val screen = currentBase + change.position
                        if (change.changedToUpIgnoreConsumed()) {
                            state.releaseAt(screen)
                            break
                        }
                        state.moveTo(screen)
                    }
                }
            },
    ) {
        // 主面板
        Box(
            modifier = Modifier
                .offset { panelOffset }
                .graphicsLayer {
                    alpha = if (placed) 1f else 0f
                    translationX = stretchXAnim.value
                    translationY = stretchYAnim.value
                    val s = scaleAnim.value
                    scaleX = s
                    scaleY = s
                }
                .then(modifier)
                .widthIn(min = minWidth, max = 340.dp)
                .shadow(
                    elevation = 12.dp,
                    shape = CatShape.xxl,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.16f),
                    spotColor = Color.Black.copy(alpha = 0.16f),
                )
                .background(catCardColor(), CatShape.xxl)
                .onSizeChanged { panelSize = it },
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                if (title != null) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(bottom = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                }
                content()
            }
        }

        // 子菜单面板（展开时浮在主面板侧边）
        val submenuOrigin = originNow
        if (submenuOrigin != null) {
            state.submenus.values.forEach { slot ->
                key(slot.key) {
                    CatSubMenuPanel(
                        state = state,
                        slot = slot,
                        origin = submenuOrigin,
                        rootSize = rootSize,
                    )
                }
            }
        }
    }
}

/** 子菜单面板：停留展开后从标题侧边弹性展开，折叠时弹簧回收；被打断时从当前位置反向。 */
@Composable
private fun CatSubMenuPanel(
    state: CatMenuState,
    slot: CatSubmenuSlot,
    origin: Offset,
    rootSize: IntSize,
) {
    val density = LocalDensity.current
    val progress = remember { Animatable(0f) }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(slot.expanded) {
        if (slot.expanded) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.66f, stiffness = 420f),
            )
        } else {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
            )
        }
    }
    if (!slot.expanded && progress.value <= 0.01f) return

    val headerLocal = slot.headerScreen.translate(-origin.x, -origin.y)
    val gap = with(density) { 2.dp.toPx() }
    val margin = with(density) { 8.dp.toPx() }
    val topPadding = with(density) { 6.dp.toPx() }
    val placed = panelSize.width > 0 && rootSize.width > 0
    val flipLeft = placed && headerLocal.right + gap + panelSize.width > rootSize.width - margin
    val rawX = if (flipLeft) headerLocal.left - gap - panelSize.width else headerLocal.right + gap
    val maxX = (rootSize.width - margin - panelSize.width).coerceAtLeast(margin)
    val x = rawX.coerceIn(margin, maxX)
    val maxY = (rootSize.height - margin - panelSize.height).coerceAtLeast(margin)
    val y = (headerLocal.top - topPadding).coerceIn(margin, maxY)

    val screenRect = if (placed) {
        Rect(origin.x + x, origin.y + y, origin.x + x + panelSize.width, origin.y + y + panelSize.height)
    } else {
        Rect.Zero
    }
    SideEffect {
        if (placed) state.submenuScreens[slot.key] = screenRect
    }
    DisposableEffect(slot.key) {
        onDispose { state.submenuScreens.remove(slot.key) }
    }

    Box(
        modifier = Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .graphicsLayer {
                val p = progress.value
                alpha = p.coerceIn(0f, 1f)
                scaleX = 0.72f + 0.28f * p
                scaleY = 0.9f + 0.1f * p
                translationX = (1f - p) * 10.dp.toPx() * if (flipLeft) -1f else 1f
                transformOrigin = TransformOrigin(if (flipLeft) 1f else 0f, 0f)
            }
            .widthIn(min = 200.dp, max = 320.dp)
            .shadow(
                elevation = 12.dp,
                shape = CatShape.xxl,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.16f),
                spotColor = Color.Black.copy(alpha = 0.16f),
            )
            .background(catCardColor(), CatShape.xxl)
            .onSizeChanged { panelSize = it },
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            CompositionLocalProvider(LocalCatMenuParentKey provides slot.key) {
                slot.content()
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// 菜单项
// ---------------------------------------------------------------------------------------------

/** 菜单里的一行：左图标 + 文案，[danger] 用错误色，[trailing] 放状态标签。 */
@Composable
fun CatMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val state = LocalCatMenuState.current
    val key = remember { Any() }
    val parentKey = LocalCatMenuParentKey.current
    val currentOnClick by rememberUpdatedState(onClick)
    val entry = remember(key) {
        CatMenuItemEntry(
            key = key,
            parentKey = parentKey,
            enabled = enabled,
            hasSubmenu = false,
            action = { currentOnClick() },
        )
    }
    entry.enabled = enabled
    entry.action = { currentOnClick() }
    val highlighted = state?.highlightedKey == key && enabled
    val highlightColor = if (danger) scheme.error.copy(alpha = 0.12f) else scheme.onSurface.copy(alpha = 0.08f)
    val highlight by animateColorAsState(
        targetValue = if (highlighted) highlightColor else Color.Transparent,
        animationSpec = tween(90),
        label = "catMenuItemHighlight",
    )
    val contentColor = when {
        !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.45f)
        danger -> scheme.error
        else -> scheme.onSurface
    }

    DisposableEffect(state, key) {
        state?.entries?.set(key, entry)
        onDispose { state?.entries?.remove(key) }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(CatShape.md)
            .background(highlight)
            .onGloballyPositioned { coordinates ->
                if (coordinates.isAttached) entry.rect = coordinates.screenRect()
            }
            .semantics(mergeDescendants = true) {
                if (enabled) {
                    role = Role.Button
                    onClick(label = null) {
                        state?.dismiss()
                        currentOnClick()
                        true
                    }
                } else {
                    disabled()
                }
            }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Box(modifier = Modifier.size(18.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = contentColor,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
    }
}

/**
 * 带子菜单的菜单项：手指停留一会儿自动弹性展开子菜单；停留在已展开的标题上再次停留会折叠。
 * 松手（未停留够久）也会展开子菜单，不关闭菜单。
 */
@Composable
fun CatSubMenuItem(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val state = LocalCatMenuState.current
    val key = remember { Any() }
    val parentKey = LocalCatMenuParentKey.current
    val latestContent = rememberUpdatedState(content)
    val entry = remember(key) {
        CatMenuItemEntry(
            key = key,
            parentKey = parentKey,
            enabled = enabled,
            hasSubmenu = true,
            action = null,
        )
    }
    entry.enabled = enabled
    val slot = remember(key) { CatSubmenuSlot(key) { latestContent.value() } }
    val expanded = state?.submenus?.get(key)?.expanded == true
    val highlighted = state?.highlightedKey == key && enabled
    val highlightColor = scheme.onSurface.copy(alpha = 0.08f)
    val highlight by animateColorAsState(
        targetValue = if (highlighted) highlightColor else Color.Transparent,
        animationSpec = tween(90),
        label = "catSubMenuItemHighlight",
    )
    val contentColor = when {
        !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.45f)
        expanded -> scheme.primary
        else -> scheme.onSurface
    }

    DisposableEffect(state, key) {
        if (state != null) {
            state.entries.set(key, entry)
            state.submenus.set(key, slot)
        }
        onDispose {
            if (state != null) {
                state.entries.remove(key)
                state.submenus.remove(key)
                state.submenuScreens.remove(key)
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .clip(CatShape.md)
            .background(highlight)
            .onGloballyPositioned { coordinates ->
                if (coordinates.isAttached) {
                    val rect = coordinates.screenRect()
                    entry.rect = rect
                    slot.headerScreen = rect
                }
            }
            .semantics(mergeDescendants = true) {
                if (enabled) {
                    role = Role.Button
                    onClick(label = null) {
                        if (state != null) {
                            state.toggleSubmenu(key)
                            true
                        } else {
                            false
                        }
                    }
                } else {
                    disabled()
                }
            }
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Box(modifier = Modifier.size(18.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = contentColor,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.8f),
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 菜单里的分隔线。 */
@Composable
fun CatMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}

/**
 * 菜单里的状态标签（例如「API 已开」），也是「点这里会弹菜单」的触发器。
 *
 * [expandable] 给「当前值」型的触发器用（主题、时间、底栏样式这些）：带一枚向下的箭头，
 * 否则一排灰底小字看起来只是状态，根本看不出点下去会弹出菜单。
 */
@Composable
fun CatMenuPill(
    text: String,
    color: Color = MaterialTheme.colorScheme.primary,
    expandable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CatShape.pill)
            .background(color.copy(alpha = 0.14f))
            .heightIn(min = 32.dp)
            .padding(start = 12.dp, end = if (expandable) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            maxLines = 1,
        )
        if (expandable) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = color.copy(alpha = 0.9f),
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(18.dp),
            )
        }
    }
}
