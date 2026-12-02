package com.conreo.couchytv.ui

import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    cardWidth: Dp,
    iconScale: Float,
    showLabel: Boolean,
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
    val focusScale by animateFloatAsState(
        targetValue = if (selected) 1.10f else 1f,
        animationSpec = spring(
            dampingRatio = 0.8f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "focusScale",
    )
    val dominantGlow by animateFloatAsState(
        targetValue = if (selected) 0.34f else 0f,
        animationSpec = spring(
            dampingRatio = 0.8f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "dominantGlow",
    )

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

    Box(Modifier.width(cardWidth)) {
        if (dominantGlow > 0f) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .graphicsLayer(scaleX = 1.16f, scaleY = 1.2f)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                app.dominantColor.copy(alpha = dominantGlow),
                                Color.Transparent,
                            ),
                        )
                    )
            )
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
                .onPreviewKeyEvent { event ->
                    val select = event.key == Key.DirectionCenter || event.key == Key.Enter ||
                        event.key == Key.NumPadEnter
                    if (!select || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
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
                .width(cardWidth)
                .graphicsLayer {
                    scaleX = focusScale
                    scaleY = focusScale
                },
            shape = ClickableSurfaceDefaults.shape(cardShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = app.tile,
                focusedContainerColor = app.tile,
                contentColor = Color.White,
                focusedContentColor = Color.White,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            glow = ClickableSurfaceDefaults.glow(
                focusedGlow = Glow(elevationColor = Color.Black.copy(alpha = 0.5f), elevation = 8.dp)
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(
                    BorderStroke(if (isMoving) 3.dp else 2.dp, accent),
                    shape = cardShape,
                )
            ),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                if (app.banner != null) {
                    Image(
                        bitmap = app.banner,
                        contentDescription = app.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer { },
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.10f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.14f),
                                    )
                                )
                            )
                    )
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(8.dp * iconScale),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (app.icon != null) {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(48.dp * iconScale),
                                )
                            }
                        }
                        if (showLabel) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (isHidden) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.6f))
                    )
                }
            }
        }
    }
}
