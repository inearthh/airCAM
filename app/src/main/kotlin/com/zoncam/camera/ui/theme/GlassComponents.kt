package com.zoncam.camera.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Ambient obsidian backdrop with soft coral-red and cool slate radial glows,
 * matching the airCAM Liquid Glass design artboards.
 */
@Composable
fun AmbientGlassBackdrop(
    modifier: Modifier = Modifier,
    baseColor: Color = AirBlack,
    cameraMode: Boolean = false,
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(baseColor),
    ) {
        val w = size.width
        val h = size.height
        if (cameraMode) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF2A3446), Color.Transparent),
                    center = Offset(w * 0.50f, h * 0.30f),
                    radius = maxOf(w, h) * 0.65f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(AirRedBright.copy(alpha = 0.32f), Color.Transparent),
                    center = Offset(w * 0.15f, h * 0.15f),
                    radius = maxOf(w, h) * 0.45f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.08f), Color.Transparent),
                    center = Offset(w * 0.80f, h * 0.75f),
                    radius = maxOf(w, h) * 0.45f,
                ),
            )
        } else {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(AirRedBright.copy(alpha = 0.38f), Color.Transparent),
                    center = Offset(w * 0.15f, h * 0.10f),
                    radius = maxOf(w, h) * 0.50f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x47788CAA), Color.Transparent),
                    center = Offset(w * 0.90f, h * 0.55f),
                    radius = maxOf(w, h) * 0.50f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(AirRedBright.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(w * 0.30f, h * 1.00f),
                    radius = maxOf(w, h) * 0.52f,
                ),
            )
        }
    }
}

/**
 * Smoked frosted glass surface without RenderNode elevation shadows
 * (avoids rectangular shadow artifacts showing through translucent backgrounds).
 */
fun Modifier.liquidGlass(
    shape: Shape,
    @Suppress("UNUSED_PARAMETER") elevation: Dp = 0.dp,
    overCamera: Boolean = false,
): Modifier {
    val fillColors = if (overCamera) {
        listOf(
            Color(0xB8242832),
            Color(0xAD151820),
            Color(0xBA0F1117),
        )
    } else {
        listOf(
            Color(0x36FFFFFF),
            Color(0x21FFFFFF),
            Color(0x2B12151C),
        )
    }
    val borderColors = if (overCamera) {
        listOf(
            Color.White.copy(alpha = 0.42f),
            Color.White.copy(alpha = 0.20f),
            Color.White.copy(alpha = 0.12f),
        )
    } else {
        listOf(
            AirGlassBorderTop,
            AirGlassBorder,
            Color.White.copy(alpha = 0.12f),
        )
    }
    return this
        .clip(shape)
        .background(brush = Brush.verticalGradient(colors = fillColors), shape = shape)
        .border(width = 1.dp, brush = Brush.verticalGradient(colors = borderColors), shape = shape)
}

fun Modifier.redLiquidGlass(
    shape: Shape,
    @Suppress("UNUSED_PARAMETER") elevation: Dp = 0.dp,
): Modifier = this
    .clip(shape)
    .background(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFFE64843).copy(alpha = 0.92f),
                AirRedGlass,
                Color(0xFFB52222).copy(alpha = 0.90f),
            ),
        ),
        shape = shape,
    )
    .border(
        width = 1.dp,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.46f),
                AirRedGlassBorder,
                Color.White.copy(alpha = 0.16f),
            ),
        ),
        shape = shape,
    )

fun Modifier.chipLiquidGlass(
    shape: Shape = RoundedCornerShape(20.dp),
    overCamera: Boolean = false,
): Modifier {
    val fillColors = if (overCamera) {
        listOf(
            Color(0x99303542),
            Color(0x8A20242E),
        )
    } else {
        listOf(
            Color.White.copy(alpha = 0.15f),
            AirGlassChipFill,
        )
    }
    return this
        .clip(shape)
        .background(brush = Brush.verticalGradient(colors = fillColors), shape = shape)
        .border(width = 1.dp, color = AirGlassChipBorder, shape = shape)
}

@Composable
fun GlassIconCircle(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    enabled: Boolean = true,
    overCamera: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .then(
                if (overCamera) {
                    Modifier.chipLiquidGlass(shape = CircleShape, overCamera = true)
                } else {
                    Modifier.liquidGlass(shape = CircleShape)
                }
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
