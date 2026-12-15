package com.blackv5.catstore.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * prism_ui 的连续圆角（`RoundedSuperellipseBorder` / iOS squircle）。
 *
 * 普通 `RoundedCornerShape` 的圆角和直边在切点处曲率突变，看起来是「贴上去的圆角」；
 * 这里每只角从距角点 1.28r 处就开始用一段三次贝塞尔过渡（控制点收在 0.32r），
 * 曲线更贴近超椭圆，直边到圆角之间没有明显的折点。圆角半径按边长收窄，不会互相重叠。
 */
@Immutable
class CatSuperellipseShape(
    private val radius: Dp = 0.dp,
    private val percent: Float = -1f,
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
        val requested = if (percent > 0f) {
            min(w, h) * (percent / 100f)
        } else {
            with(density) { radius.toPx() }
        }
        // 平滑圆角沿直边多占 28%，相邻两角不能交叉；胶囊形（r = 短边一半）自然收成跑道圆。
        val r = min(requested, min(w, h) / (2f * REACH))
        if (r <= 0.01f) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))

        val reach = r * REACH
        val ctrl = r * CTRL
        val path = Path().apply {
            moveTo(reach, 0f)
            lineTo(w - reach, 0f)
            cubicTo(w - ctrl, 0f, w, ctrl, w, reach)
            lineTo(w, h - reach)
            cubicTo(w, h - ctrl, w - ctrl, h, w - reach, h)
            lineTo(reach, h)
            cubicTo(ctrl, h, 0f, h - ctrl, 0f, h - reach)
            lineTo(0f, reach)
            cubicTo(0f, ctrl, ctrl, 0f, reach, 0f)
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CatSuperellipseShape) return false
        return radius == other.radius && percent == other.percent
    }

    override fun hashCode(): Int = 31 * radius.hashCode() + percent.hashCode()

    private companion object {
        /** 圆角曲线沿直边提前起步的距离（相对半径）。 */
        const val REACH = 1.28f

        /** 三次贝塞尔控制点离角点的距离（相对半径）。 */
        const val CTRL = 0.32f
    }
}

/** prism_ui 形状体系的 Compose 入口：圆角一律走连续圆角，胶囊走 [pill]。 */
object CatShape {
    /** 圆角大小对齐 prism_ui AppCorner：xs 4 / sm 8 / md 16 / lg 20 / xl 24 / xxl 28 / listGroup 26 / alert 34。 */
    val xs: Shape = all(4.dp)
    val sm: Shape = all(8.dp)
    val md: Shape = all(16.dp)
    val lg: Shape = all(20.dp)
    val xl: Shape = all(24.dp)
    val xxl: Shape = all(28.dp)
    val listGroup: Shape = all(26.dp)
    val alert: Shape = all(34.dp)

    /** 全圆胶囊（`AppShape.full`）。 */
    val pill: Shape = CatSuperellipseShape(percent = 50f)

    fun all(radius: Dp): Shape = CatSuperellipseShape(radius = radius)

    fun percent(percent: Float): Shape = CatSuperellipseShape(percent = percent)
}
