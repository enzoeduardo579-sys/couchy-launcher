package com.conreo.couchytv.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.conreo.couchytv.Actions
import com.conreo.couchytv.R
import com.conreo.couchytv.data.DATE_FORMATS
import com.conreo.couchytv.data.NetStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The status bar is pinned at 75% of the global UI scale, so changing the dock
 * icon size never resizes the clock or the RAM readout.
 */
private const val STATUS_BAR_SCALE = 0.75f

/** Free-RAM refresh period. */
private const val RAM_TICK_MS = 5_000L

/** Every glyph in the bar is drawn in the same square (centred, fit-to-box). */
private val StatusBarIconSize = 20.dp

/**
 * The ONE style shared by the RAM figure, the date and the clock: same instance,
 * same colour, same size, tabular figures so the digits never jitter.
 */
private val StatusBarTextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.sp,
    fontStyle = FontStyle.Normal,
    fontFeatureSettings = "tnum",
    color = Color.White,
)

/**
 * Top-right status cluster, 100% transparent (no panel of any kind):
 * Wi-Fi · free RAM · ⚡ reclaim · sliders (launcher settings) · gear (Android
 * settings) · date · clock.
 *
 * The clock, the date and the RAM figure each own their state INSIDE this
 * composable, so their periodic ticks recompose this row only — never the dock
 * or the app grid.
 */
@Composable
fun StatusBar(
    net: NetStatus,
    h24: Boolean,
    dateFormat: Int,
    onNetworkClick: () -> Unit,
    onAdjust: () -> Unit,
    onSystemSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Bumped by ⚡ to restart the RAM ticker, i.e. refresh the figure right away.
    var ramRefresh by remember { mutableIntStateOf(0) }

    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(base.density * STATUS_BAR_SCALE, base.fontScale)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 40.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 1. Wi-Fi / Ethernet state.
                StatusIcon(
                    icon = when {
                        net.ethernet -> AppIcons.Ethernet
                        net.wifi -> AppIcons.Wifi
                        else -> AppIcons.WifiOff
                    },
                    active = net.connected,
                    contentDescription = stringResource(R.string.cd_network),
                    onClick = onNetworkClick,
                )
                // 2. Free RAM, refreshed every 5 s off the main thread.
                RamLabel(refreshKey = ramRefresh)
                // 3. ⚡ reclaim background memory right now.
                StatusIcon(
                    icon = AppIcons.Bolt,
                    active = true,
                    contentDescription = stringResource(R.string.cd_free_ram),
                    onClick = {
                        scope.launch {
                            // Kill the background processes, drop our cache and
                            // GC; then give the kernel 400 ms to hand the pages
                            // back before reading the counter.
                            val freeMb = withContext(Dispatchers.IO) {
                                Actions.freeRam(context)
                                delay(400)
                                Actions.freeMb(context)
                            }
                            ramRefresh++
                            Actions.toast(
                                context,
                                context.getString(R.string.ram_optimized, freeMb),
                            )
                        }
                    },
                )
                // 4. 🎚️ Couchy Launcher settings.
                StatusIcon(
                    icon = AppIcons.Display,
                    active = true,
                    contentDescription = stringResource(R.string.cd_adjust),
                    onClick = onAdjust,
                )
                // 5. ⚙️ Android TV system settings.
                StatusIcon(
                    icon = AppIcons.Gear,
                    active = true,
                    contentDescription = stringResource(R.string.cd_system_settings),
                    onClick = onSystemSettings,
                )
                // 6. Date then clock, far right.
                ClockAndDate(h24 = h24, dateFormat = dateFormat)
            }
        }
    }
}

/**
 * The single text primitive of the bar. RAM, date and clock all render through
 * it, so they cannot diverge in family, weight, style, tracking or size.
 */
@Composable
private fun StatusText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        color = Color.White,
        fontSize = 14.sp,
        fontStyle = FontStyle.Normal,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.SansSerif,
        letterSpacing = 0.sp,
        style = StatusBarTextStyle,
    )
}

/** Free RAM, isolated so its 5 s tick can only recompose this text. */
@Composable
private fun RamLabel(refreshKey: Int) {
    val context = LocalContext.current
    val freeMb by produceState(initialValue = 0L, refreshKey) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        while (true) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    am.getMemoryInfo(info)
                    info.availMem / (1024 * 1024)
                }.getOrDefault(0L)
            }
            delay(RAM_TICK_MS)
        }
    }
    StatusText(
        text = stringResource(R.string.status_ram, freeMb),
        modifier = Modifier.padding(start = 6.dp),
    )
}

/** Date + clock, each ticking on its own state so nothing else recomposes. */
@Composable
private fun ClockAndDate(h24: Boolean, dateFormat: Int) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Format with the app's current locale (reflects the language override, and
    // recomposes on change) — not Locale.getDefault(), which the framework can
    // reset, leaving the date stuck in the previous language.
    val locale = androidx.core.os.ConfigurationCompat
        .getLocales(LocalConfiguration.current)
        .get(0) ?: Locale.getDefault()

    // Plain Compose Text fed by a light 1 s tick — no native TextClock, whose
    // condensed typeface never matched the rest of the bar.
    val time by produceState(initialValue = "", h24, locale, resumeTick) {
        val fmt = SimpleDateFormat(if (h24) "HH:mm" else "h:mm a", locale)
        while (true) {
            value = fmt.format(Date())
            delay(1_000L)
        }
    }
    val date by produceState(initialValue = "", dateFormat, locale, resumeTick) {
        val pattern = DATE_FORMATS.getOrElse(dateFormat) { "" }
        if (pattern.isEmpty()) {
            value = ""
            return@produceState
        }
        val fmt = SimpleDateFormat(pattern, locale)
        while (true) {
            // Same 1 s tick, but the value only changes once a day, and equal
            // values never trigger a recomposition.
            value = fmt.format(Date())
            delay(1_000L)
        }
    }
    if (date.isNotEmpty()) {
        StatusText(text = date, modifier = Modifier.padding(start = 10.dp))
    }
    StatusText(text = time, modifier = Modifier.padding(start = 10.dp))
}

@Composable
private fun StatusIcon(
    icon: ImageVector,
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
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White.copy(alpha = if (active) 0.95f else 0.35f),
                // Same box for every icon: identical width, height and centring.
                modifier = Modifier.size(StatusBarIconSize),
            )
        }
    }
}
