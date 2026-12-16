package com.example.financeapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** Lo que se desenfoca detrás de las superficies de vidrio (lo provee MainScaffold). */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Alto que tapa la barra flotante: las listas lo suman al final para no quedar escondidas. */
val LocalNavBarInset = compositionLocalOf { 0.dp }

@Composable
fun navBarInset(): Dp = LocalNavBarInset.current

/**
 * Vidrio esmerilado al estilo de Android 16/17: desenfoque de lo que hay detrás, tinte
 * translúcido del color de superficie, grano leve y un filo de luz arriba.
 * Sin [LocalHazeState] queda como superficie translúcida.
 */
@Composable
fun Modifier.frostedGlass(shape: Shape): Modifier {
    val state = LocalHazeState.current
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val edge = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.03f)))
    val clipped = clip(shape)
    val glass = if (state != null) {
        val background = MaterialTheme.colorScheme.background
        clipped.hazeBlur(
            HazeInput.Sources(state),
            HazeBlurStyle {
                backgroundColor(background)
                blurRadius(28.dp)
                noiseFactor(0.06f)
                colorEffects(listOf(HazeColorEffect.tint(surface.copy(alpha = 0.60f))))
            },
        )
    } else {
        clipped.background(surface.copy(alpha = 0.94f))
    }
    return glass.border(0.8.dp, edge, shape)
}
