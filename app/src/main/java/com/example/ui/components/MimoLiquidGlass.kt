package com.example.ui.components

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens

internal val LocalMimoGlass = staticCompositionLocalOf<MimoGlassSource?> { null }

@Composable
internal fun rememberMimoGlassSource(canvasColor: Color): MimoGlassSource? {
    if (Build.VERSION.SDK_INT < 31) return null
    val layer = rememberGraphicsLayer()
    return remember(layer, canvasColor) { MimoGlassSource(layer, canvasColor) }
}

// A Popup has its own window. Sample in screen coordinates, not window coordinates.
// Only record content below the controls, never a surface that reads this same layer.
internal class MimoGlassSource(private val layer: GraphicsLayer, private val canvasColor: Color) : Backdrop {
    override val isCoordinatesDependent = true
    private var origin by mutableStateOf(Offset.Unspecified)

    fun capture() = Modifier
        .onGloballyPositioned { origin = it.localToScreen(Offset.Zero) }
        .drawWithContent {
            layer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(layer)
        }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        drawRect(canvasColor)
        if (coordinates?.isAttached != true || !origin.isSpecified) return
        val position = coordinates.localToScreen(Offset.Zero)
        if (!position.isSpecified) return
        val offset = origin - position
        translate(offset.x, offset.y) { drawLayer(layer) }
    }
}

@Composable
internal fun Modifier.mimoGlass(shape: Shape): Modifier {
    val source = LocalMimoGlass.current
    val tint = Color(0xFF18181C)
    if (source == null) return clip(shape).background(tint.copy(alpha = .82f))
    return drawBackdrop(
        backdrop = source,
        shape = { shape },
        effects = {
            colorControls(brightness = .035f, saturation = 1.35f)
            blur(3.dp.toPx())
            lens(12.dp.toPx(), 22f, depthEffect = true)
        },
        onDrawSurface = { drawRect(tint.copy(alpha = .38f)) }
    )
}

// Reuse the existing click interaction. No gesture interception or idle animation.
@Composable
internal fun Modifier.glassPress(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed) .955f else 1f,
        spring(dampingRatio = .74f, stiffness = 650f),
        label = "glass_press"
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
