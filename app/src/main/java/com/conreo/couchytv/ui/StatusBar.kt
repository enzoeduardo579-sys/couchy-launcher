package com.conreo.couchytv.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.conreo.couchytv.R
import com.conreo.couchytv.data.NetStatus
import com.conreo.couchytv.data.WeatherReport
import kotlin.math.roundToInt

@Composable
fun StatusBar(
    net: NetStatus,
    time: String,
    date: String,
    freeRamText: String,
    weather: WeatherReport?,
    weatherConfigured: Boolean,
    showVpn: Boolean,
    glass: Boolean,
    onVpnClick: () -> Unit,
    onNetworkClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    // Optional glass panel behind the icon cluster — same look as the dock
    // panel, corners follow the roundness setting.
    val cluster = if (glass) {
        Modifier
            .clip(SmoothCornerShape(LocalCornerRadius.current))
            .background(Color(0xB3121418))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp, vertical = 4.dp)
    } else Modifier
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 40.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = cluster,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Order: VPN · network · settings · date · clock (clock far right)
        if (showVpn) {
            StatusIcon(
                glyph = StatusGlyph.Vpn,
                active = net.vpn,
                contentDescription = stringResource(R.string.cd_vpn),
                onClick = onVpnClick,
            )
        }
        NetworkIndicator(
            connected = net.internet,
            contentDescription = stringResource(
                if (net.internet) R.string.cd_internet_active else R.string.cd_internet_disconnected
            ),
            onClick = onNetworkClick,
        )
        if (weatherConfigured) WeatherIndicator(weather)
        Text(
            text = stringResource(R.string.status_ram_free, freeRamText),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        StatusIcon(
            glyph = StatusGlyph.Settings,
            active = true,
            contentDescription = stringResource(R.string.cd_settings),
            onClick = onSettingsClick,
        )
        if (date.isNotEmpty()) {
            Text(
                text = date,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Default,
                    fontFeatureSettings = "tnum",
                ),
                color = Color.White.copy(alpha = 0.75f),
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        if (time.length == 5) {
            ClockDigits(
                digits = time.substringBefore(':'),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Default,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                color = Color.White,
                modifier = Modifier.padding(start = 10.dp),
            )
            Text(
                text = ":",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Default,
                    fontWeight = FontWeight.Light,
                ),
                color = Color.White,
            )
            ClockDigits(
                digits = time.substringAfter(':'),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = FontFamily.Default,
                    fontWeight = FontWeight.Light,
                    fontFeatureSettings = "tnum",
                ),
                color = Color.White,
            )
        }
      }
    }
}

@Composable
private fun ClockDigits(
    digits: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        digits.forEachIndexed { index, digit ->
            AnimatedContent(
                targetState = digit,
                modifier = Modifier.height(30.dp).clipToBounds(),
                transitionSpec = {
                    slideInVertically(tween(260)) { it } togetherWith
                        slideOutVertically(tween(260)) { -it }
                },
                label = "clockDigit$index",
            ) { visibleDigit ->
                Text(visibleDigit.toString(), style = style, color = color)
            }
        }
    }
}

@Composable
private fun WeatherIndicator(weather: WeatherReport?) {
    val temperature = weather?.temperatureCelsius?.roundToInt()
    val description: String
    if (weather == null) {
        description = stringResource(R.string.weather_unavailable)
    } else {
        description = stringResource(
            R.string.weather_description,
            weather.city,
            weather.temperatureCelsius.roundToInt(),
        )
    }
    Row(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .semantics {
                contentDescription = description
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        WeatherGlyph(weather?.weatherCode ?: 3)
        Text(
            text = temperature?.let { "$it°" } ?: "--",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.82f),
        )
    }
}

@Composable
private fun WeatherGlyph(code: Int) {
    Canvas(Modifier.size(20.dp)) {
        val unit = size.minDimension
        val white = Color.White.copy(alpha = 0.85f)
        val rain = Color(0xFF9DD7FF)
        val center = Offset(size.width / 2f, size.height / 2f)
        val strokeWidth = unit * 0.08f
        val isClear = code == 0 || code == 1
        val isRain = code in 51..67 || code in 80..82 || code in 95..99
        val isSnow = code in 71..77 || code in 85..86
        val isThunder = code >= 95

        if (isClear) {
            drawCircle(Color(0xFFFFD166), unit * 0.22f, center)
            val inner = unit * 0.32f
            val outer = unit * 0.46f
            drawLine(white, Offset(center.x, center.y - inner), Offset(center.x, center.y - outer), strokeWidth)
            drawLine(white, Offset(center.x, center.y + inner), Offset(center.x, center.y + outer), strokeWidth)
            drawLine(white, Offset(center.x - inner, center.y), Offset(center.x - outer, center.y), strokeWidth)
            drawLine(white, Offset(center.x + inner, center.y), Offset(center.x + outer, center.y), strokeWidth)
        } else {
            drawRoundRect(
                white,
                topLeft = Offset(unit * 0.2f, unit * 0.48f),
                size = Size(unit * 0.62f, unit * 0.29f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(unit * 0.14f),
                style = Fill,
            )
            drawCircle(white, unit * 0.18f, Offset(unit * 0.39f, unit * 0.5f))
            drawCircle(white, unit * 0.23f, Offset(unit * 0.58f, unit * 0.43f))
            drawCircle(white, unit * 0.15f, Offset(unit * 0.76f, unit * 0.53f))
            when {
                isThunder -> {
                    drawLine(Color(0xFFFFD166), Offset(unit * 0.55f, unit * 0.63f), Offset(unit * 0.43f, unit * 0.84f), strokeWidth * 1.4f)
                    drawLine(Color(0xFFFFD166), Offset(unit * 0.43f, unit * 0.84f), Offset(unit * 0.58f, unit * 0.81f), strokeWidth * 1.4f)
                    drawLine(Color(0xFFFFD166), Offset(unit * 0.58f, unit * 0.81f), Offset(unit * 0.49f, unit * 0.98f), strokeWidth * 1.4f)
                }
                isSnow -> {
                    drawCircle(Color(0xFFBDE8FF), unit * 0.045f, Offset(unit * 0.38f, unit * 0.88f))
                    drawCircle(Color(0xFFBDE8FF), unit * 0.045f, Offset(unit * 0.66f, unit * 0.9f))
                }
                isRain -> {
                    drawLine(rain, Offset(unit * 0.38f, unit * 0.82f), Offset(unit * 0.34f, unit * 0.96f), strokeWidth, cap = StrokeCap.Round)
                    drawLine(rain, Offset(unit * 0.66f, unit * 0.82f), Offset(unit * 0.62f, unit * 0.96f), strokeWidth, cap = StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun NetworkIndicator(
    connected: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.White.copy(alpha = 0.22f),
            contentColor = Color.White,
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.18f),
    ) {
        Box(
            Modifier.size(40.dp).semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (connected) Color(0xFF66BB6A) else Color(0xFFEF5350)),
            )
        }
    }
}

private enum class StatusGlyph { Vpn, Settings }

@Composable
private fun StatusIcon(
    glyph: StatusGlyph,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.White.copy(alpha = 0.22f),
            contentColor = Color.White,
            focusedContentColor = Color.White,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.18f),
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.size(22.dp).semantics {
                    this.contentDescription = contentDescription
                }
            ) {
                val color = Color.White.copy(alpha = if (active) 0.95f else 0.35f)
                val center = Offset(size.width / 2f, size.height / 2f)
                val stroke = Stroke(width = size.minDimension * 0.09f, cap = StrokeCap.Round)
                when (glyph) {
                    StatusGlyph.Settings -> {
                        val inner = size.minDimension * 0.33f
                        val outer = size.minDimension * 0.46f
                        drawLine(
                            color, Offset(center.x, center.y - inner),
                            Offset(center.x, center.y - outer), stroke.width,
                        )
                        drawLine(
                            color, Offset(center.x, center.y + inner),
                            Offset(center.x, center.y + outer), stroke.width,
                        )
                        drawLine(
                            color, Offset(center.x - inner, center.y),
                            Offset(center.x - outer, center.y), stroke.width,
                        )
                        drawLine(
                            color, Offset(center.x + inner, center.y),
                            Offset(center.x + outer, center.y), stroke.width,
                        )
                        drawCircle(color, inner, center, style = stroke)
                        drawCircle(color, size.minDimension * 0.1f, center)
                    }
                    StatusGlyph.Vpn -> {
                        val unit = size.minDimension
                        drawArc(
                            color = color,
                            startAngle = 180f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = Offset(unit * 0.28f, unit * 0.12f),
                            size = Size(unit * 0.44f, unit * 0.52f),
                            style = stroke,
                        )
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(unit * 0.18f, unit * 0.44f),
                            size = Size(unit * 0.64f, unit * 0.46f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(unit * 0.08f),
                            style = stroke,
                        )
                        drawCircle(color, unit * 0.045f, Offset(center.x, unit * 0.61f))
                        drawLine(
                            color, Offset(center.x, unit * 0.65f),
                            Offset(center.x, unit * 0.78f), stroke.width,
                        )
                    }
                }
            }
        }
    }
}
