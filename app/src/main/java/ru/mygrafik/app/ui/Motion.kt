package ru.mygrafik.app.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

internal object Motion {
    const val Quick = 120
    const val Exit = 150
    const val Enter = 220
    const val Launch = 540
}

private val LocalOpening = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(1f) }

// All rows share a single clock. Reading it in graphicsLayer keeps layout and hit targets stable.
@Composable
internal fun CalendarOpening(firstLaunch: Boolean, content: @Composable () -> Unit) {
    val progress = remember { Animatable(if (firstLaunch && ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
    LaunchedEffect(progress) {
        if (progress.value < 1f) progress.animateTo(1f, tween(Motion.Launch, easing = LinearEasing))
    }
    CompositionLocalProvider(LocalOpening provides progress.asState(), content = content)
}

@Composable
internal fun Modifier.appearAt(startMs: Int, lift: Int = 12, icon: Boolean = false): Modifier {
    val progress = LocalOpening.current
    return graphicsLayer {
        val fraction = ((progress.value * Motion.Launch - startMs) / 280f).coerceIn(0f, 1f)
        val amount = LinearOutSlowInEasing.transform(fraction)
        alpha = amount
        translationY = lift.dp.toPx() * (1f - amount)
        if (icon) {
            rotationZ = -12f * (1f - amount)
            scaleX = 0.72f + 0.28f * amount
            scaleY = scaleX
        }
    }
}
