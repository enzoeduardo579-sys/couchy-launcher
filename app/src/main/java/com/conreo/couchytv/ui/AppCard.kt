package com.conreo.couchytv.ui

import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.conreo.couchytv.Actions
import com.conreo.couchytv.data.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun AppCard(
    app: AppEntry,
    isMoving: Boolean,
    isHidden: Boolean,
    accent: Color,
    cardWidth: Dp = 190.dp,
    showLabel: Boolean = true,
    glowAlpha: Float = 1f,
    modifier: Modifier = Modifier,
    onSelectedChanged: (Boolean) -> Unit = {},
    onLaunch: () -> Unit,
    onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    val cardShape = SmoothCornerShape(LocalCornerRadius.current)
    var selected by remember(app.pkg) { mutableStateOf(false) }
    var downAt by remember { mutableLongStateOf(0L) }
    var lastKeyDown by remember { mutableLongStateOf(0L) }
    var longPressAt by remember { mutableLongStateOf(0L) }
    val desaturated = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.45f) })
    }
    val kenBurnsScale = if (selected) {
        rememberInfiniteTransition(label = "kenBurns-${app.pkg}").animateFloat(
            initialValue = 1f,
            targetValue = 1.055f,
            animationSpec = infiniteRepeatable(
                animation = tween(16_000, easing = LinearEasing),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
            ),
            label = "kenBurnsScale",
        )
    } else {
        remember(app.pkg) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    LaunchedEffect(selected, app.pkg) {
        if (selected) {
            delay(500L)
            withContext(Dispatchers.IO) {
                Actions.preloadApp(context.applicationContext, app.pkg)
            }
        }
    }

    fun fireLongPress() {
        longPressAt = SystemClock.uptimeMillis()
        onLongPress()
    }

    Surface(
        onClick = {
            if (SystemClock.uptimeMillis() - longPressAt > 1_000L) onLaunch()
        },
        onLongClick = { fireLongPress() },
        modifier = modifier
            .onFocusChanged {
                if (selected != it.isFocused) {
                    selected = it.isFocused
                    onSelectedChanged(it.isFocused)
                }
            }
            .onPreviewKeyEvent { e ->
                val select = e.key == Key.DirectionCenter || e.key == Key.Enter ||
                    e.key == Key.NumPadEnter
                if (!select || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val now = SystemClock.uptimeMillis()
                if (lastKeyDown == 0L || now - lastKeyDown > 300) {
                    downAt = now
                    lastKeyDown = now
                    return@onPreviewKeyEvent false
                }
                lastKeyDown = now
                if (now - downAt >= 450 && now - longPressAt > 1_000L) fireLongPress()
                true
            }
            .width(cardWidth),
        shape = ClickableSurfaceDefaults.shape(cardShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent,
            contentColor = Color.White,
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = Color.Transparent, elevation = 0.dp)
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(0.dp, Color.Transparent), shape = cardShape)
        ),
    ) {
        Column(Modifier.width(cardWidth)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer(scaleX = 1.16f, scaleY = 1.2f)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        app.dominantColor.copy(alpha = 0.34f),
                                        Color.Transparent,
                                    ),
                                )
                            )
                    )
                }
                Box(
                    Modifier.fillMaxSize().clip(cardShape),
                    contentAlignment = Alignment.Center,
                ) {
                    val imageModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (selected) 1f else 0.75f
                            scaleX = kenBurnsScale.value
                            scaleY = kenBurnsScale.value
                        }
                    if (app.banner != null) {
                        Image(
                            bitmap = app.banner,
                            contentDescription = app.label,
                            contentScale = ContentScale.Crop,
                            colorFilter = if (selected) null else desaturated,
                            modifier = imageModifier,
                        )
                    } else if (app.icon != null) {
                        Image(
                            bitmap = app.icon,
                            contentDescription = app.label,
                            contentScale = ContentScale.Fit,
                            colorFilter = if (selected) null else desaturated,
                            modifier = imageModifier.padding(28.dp),
                        )
                    }
                    if (selected) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            app.dominantColor.copy(alpha = 0.16f),
                                            Color.Transparent,
                                        ),
                                    )
                                )
                        )
                    }
                    if (isHidden) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f))
                        )
                    }
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.58f),
                                        Color.Transparent,
                                    )
                                )
                            )
                    )
                }
            }
            Box(
                Modifier.fillMaxWidth().height(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (selected && showLabel) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        if (selected || isMoving) accent.copy(alpha = if (selected) glowAlpha else 1f)
                        else Color.Transparent
                    )
            )
        }
    }
}
