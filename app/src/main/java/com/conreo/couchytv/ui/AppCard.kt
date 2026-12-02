package com.conreo.couchytv.ui

import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Surface
import com.conreo.couchytv.Actions
import com.conreo.couchytv.data.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun AppCard(
    app: AppEntry,
    isHidden: Boolean,
    cardWidth: Dp,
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
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 420f,
        ),
        label = "dockIconScale",
    )
    val desaturated = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.9f) })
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
            .size(cardWidth)
            .graphicsLayer {
                scaleX = focusScale
                scaleY = focusScale
                alpha = if (selected) 1f else 0.96f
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
            focusedGlow = Glow(elevationColor = Color.Transparent, elevation = 0.dp)
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(0.dp, Color.Transparent), shape = cardShape)
        ),
    ) {
        Box(
            Modifier.fillMaxSize().clip(cardShape),
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = app.icon ?: app.banner
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = app.label,
                    contentScale = if (app.icon != null) ContentScale.Fit else ContentScale.Crop,
                    colorFilter = if (selected) null else desaturated,
                    modifier = Modifier.fillMaxSize().padding(cardWidth * 0.16f),
                )
            }
            if (isHidden) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.3f))
                )
            }
        }
    }
}
