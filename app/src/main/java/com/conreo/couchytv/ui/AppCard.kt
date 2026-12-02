package com.conreo.couchytv.ui

import android.os.SystemClock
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.conreo.couchytv.data.AppEntry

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
    val cardShape = SmoothCornerShape(LocalCornerRadius.current)
    var selected by remember(app.pkg) { mutableStateOf(false) }
    var downAt by remember { mutableLongStateOf(0L) }
    var lastKeyDown by remember { mutableLongStateOf(0L) }
    var longPressAt by remember { mutableLongStateOf(0L) }
    val desaturated = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.45f) })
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
                    .aspectRatio(16f / 9f)
                    .clip(cardShape),
                contentAlignment = Alignment.Center,
            ) {
                val imageModifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (selected) 1f else 0.75f }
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
                if (isHidden) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f))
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
