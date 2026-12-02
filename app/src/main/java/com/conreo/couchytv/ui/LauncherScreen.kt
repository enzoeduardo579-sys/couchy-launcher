@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
    androidx.tv.material3.ExperimentalTvMaterial3Api::class,
)
@file:Suppress("OPT_IN_USAGE")

package com.conreo.couchytv.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.conreo.couchytv.Actions
import com.conreo.couchytv.R
import com.conreo.couchytv.data.AppEntry
import com.conreo.couchytv.data.AppRepository
import com.conreo.couchytv.data.ConfigStore
import com.conreo.couchytv.data.DOCK_ICON_SCALE
import com.conreo.couchytv.data.LAYOUT_DOCK
import com.conreo.couchytv.data.LauncherConfig
import com.conreo.couchytv.data.NetStatus
import com.conreo.couchytv.data.STATUS_BAR_SCALE
import com.conreo.couchytv.data.WeatherReport
import com.conreo.couchytv.data.WeatherRepository
import com.conreo.couchytv.data.networkStatusFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Compact dock icon sizes — nine closely spaced steps. */
val ICON_SIZES = listOf(44.dp, 48.dp, 52.dp, 56.dp, 60.dp, 64.dp, 68.dp, 72.dp, 76.dp)

/** Allocated ONCE — recomposition never rebuilds the scrim brushes. */
// Full: darkens the whole wallpaper evenly.
private val ScrimFull = Brush.verticalGradient(
    listOf(
        Color.Black.copy(alpha = 0.55f),
        Color.Black.copy(alpha = 0.25f),
        Color.Black.copy(alpha = 0.45f),
    )
)
// Top & bottom: dark bands only where the status bar and dock/labels sit; the
// middle of the wallpaper stays fully clear (video/aerials keep their punch).
private val ScrimTopBottom = Brush.verticalGradient(
    0.0f to Color.Black.copy(alpha = 0.6f),
    0.16f to Color.Black.copy(alpha = 0f),
    0.82f to Color.Black.copy(alpha = 0f),
    1.0f to Color.Black.copy(alpha = 0.5f),
)
// Top only — dark band under the status bar, rest clear.
private val ScrimTop = Brush.verticalGradient(
    0.0f to Color.Black.copy(alpha = 0.6f),
    0.20f to Color.Black.copy(alpha = 0f),
    1.0f to Color.Black.copy(alpha = 0f),
)
private val ScrimBottom = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.68f to Color.Transparent,
    1.0f to Color.Black.copy(alpha = 0.5f),
)
/** Tight spacing steps between dock icons. */
val GAP_SIZES = listOf(2.dp, 3.dp, 4.dp, 6.dp, 8.dp)
/** Video wallpaper playback speeds (index stored in config.videoSpeed). */
val VIDEO_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f)
private const val AERIAL_MAX_DURATION_MS = 90_000L
/** Icon corner roundness steps (index stored in config.cornerRadius). */
val CORNER_RADII = listOf(0.dp, 4.dp, 10.dp, 18.dp, 28.dp)
/** Manual whole-UI scale steps (config.uiScale 1..5). <1 = more compact. */
val UI_SCALES = listOf(0.75f, 0.9f, 1.0f, 1.15f, 1.3f)

/** The effective UI scale: 0 = Auto (compact high-DPI TVs down to ~1200dp of
 *  width so every device reads the same, never enlarging roomy ones); 1..5 pick
 *  a fixed value from [UI_SCALES]. */
fun uiScaleFactor(index: Int, screenWidthDp: Int): Float =
    if (index <= 0) (screenWidthDp / 1200f).coerceIn(0.6f, 1.0f)
    else UI_SCALES[(index - 1).coerceIn(0, UI_SCALES.size - 1)]

/** Global text boost (sp only, not dp): 1 = off. Raise to enlarge every label
 *  without touching icons or layout. */
const val FONT_BOOST = 1f

/** Renders [content] at [scale]× the device density — one knob shrinks/grows
 *  every dp and sp uniformly (icons, text, settings, wizard). Also rescales the
 *  Configuration so width-derived layout (dock/grid columns) stays correct. */
@Composable
fun ScaledUi(scale: Float, content: @Composable () -> Unit) {
    val base = androidx.compose.ui.platform.LocalDensity.current
    val cfg = androidx.compose.ui.platform.LocalConfiguration.current
    val scaledCfg = remember(cfg, scale) {
        android.content.res.Configuration(cfg).apply {
            screenWidthDp = (cfg.screenWidthDp / scale).toInt()
            screenHeightDp = (cfg.screenHeightDp / scale).toInt()
            smallestScreenWidthDp = (cfg.smallestScreenWidthDp / scale).toInt()
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides
            androidx.compose.ui.unit.Density(base.density * scale, base.fontScale * FONT_BOOST),
        androidx.compose.ui.platform.LocalConfiguration provides scaledCfg,
    ) { content() }
}
// compositionLocalOf (not static): roundness changes at runtime and must
// recompose every reader, including card shapes inside lazy subcompositions.
val LocalCornerRadius = androidx.compose.runtime.compositionLocalOf { 10.dp }

/** Unwrap a (possibly wrapped) Context to its host Activity, or null. */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

private data class AppScanState(
    val apps: List<AppEntry>?,
    val isComplete: Boolean,
)

@OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)
@Composable
fun LauncherApp(rescanTick: Int) {
    val context = LocalContext.current
    val store = remember { ConfigStore(context.applicationContext) }
    val scope = rememberCoroutineScope()

    // Wait for the persisted config before drawing anything, so the setup
    // wizard never flashes for users who already completed it.
    val configOrNull by produceState<LauncherConfig?>(initialValue = null) {
        store.flow.collect { value = it }
    }
    // Warm relaunches render from the in-memory cache immediately; fresh scans
    // start once config is available so explicitly ordered Dock apps load first.
    val appScan by produceState(
        initialValue = AppScanState(
            apps = AppRepository.memoryCache,
            isComplete = AppRepository.memoryCache != null,
        ),
        rescanTick,
        configOrNull != null,
    ) {
        val scanConfig = configOrNull ?: return@produceState
        val scanned = withContext(Dispatchers.Default) {
            AppRepository.scan(
                context.applicationContext,
                AppRepository.prioritizedPackages(scanConfig),
            ) { preferred ->
                withContext(Dispatchers.Main.immediate) {
                    if (value.apps == null) value = AppScanState(preferred, isComplete = false)
                }
            }
        }
        value = AppScanState(scanned, isComplete = true)
    }
    val config = (configOrNull ?: run {
        return
    }).copy(layout = LAYOUT_DOCK)

    val uiScale = uiScaleFactor(
        config.uiScale,
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp,
    )

    // Mirror the chosen language to SharedPreferences (which attachBaseContext
    // reads synchronously) and recreate the activity when it changes, so the new
    // locale takes effect without a restart.
    val activity = remember(context) { context.findActivity() }
    LaunchedEffect(config.language) {
        if (com.conreo.couchytv.MainActivity.currentLocalePref(context) != config.language) {
            com.conreo.couchytv.MainActivity.persistLocale(context, config.language)
            activity?.recreate()
        }
    }
    // The SurfaceView video wallpaper needs a transparent window to show through;
    // static wallpapers keep the window opaque.
    val videoWallpaper = config.useBuiltinAerials ||
        (config.useVideoWallpaper && config.videoUri.isNotEmpty())
    LaunchedEffect(activity, videoWallpaper) {
        activity?.window?.setBackgroundDrawable(
            if (videoWallpaper) null
            else android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK)
        )
    }

    if (!config.setupDone) {
        ScaledUi(uiScale) {
            LiteTvTheme(accent = ACCENTS[0]) {
                SetupWizard(
                    onDone = {
                        scope.launch { store.update { it.copy(setupDone = true) } }
                    },
                    onVpnChosen = { pkg ->
                        scope.launch {
                            store.update {
                                // Picked an app → VPN button opens it; skipped → hide it.
                                if (pkg == null) it.copy(showVpnButton = false, vpnApp = "")
                                else it.copy(showVpnButton = true, vpnApp = pkg)
                            }
                        }
                    },
                )
            }
        }
        return
    }

    // Keep the wallpaper visible while the app scan warms the Dock in the background.
    val apps = appScan.apps.orEmpty()
    // flowOn(IO): the callbackFlow's initial compute() does ConnectivityManager
    // binder calls — keep them off the main thread on the first real frame.
    val net by remember { networkStatusFlow(context).flowOn(Dispatchers.IO) }
        .collectAsStateWithLifecycle(initialValue = NetStatus())
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val weather by produceState<WeatherReport?>(
        initialValue = null,
        config.weatherCity,
        net.connected,
    ) {
        if (config.weatherCity.isBlank() || !net.connected) {
            value = null
            return@produceState
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                value = withContext(Dispatchers.IO) {
                    WeatherRepository.fetch(config.weatherCity)
                }
                delay(2 * 60 * 60 * 1_000L)
            }
        }
    }

    // Bump on every ON_RESUME so the clock/date refresh immediately after
    // sleep — they normally only tick on minute boundaries via produceState.
    var resumeTick by remember { mutableIntStateOf(0) }
    var homeReturnTick by remember { mutableIntStateOf(0) }
    val freeRamBytes by produceState(initialValue = 0L, resumeTick) {
        val activityManager =
            context.getSystemService(android.content.Context.ACTIVITY_SERVICE)
                as android.app.ActivityManager
        lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                value = withContext(Dispatchers.IO) {
                    android.app.ActivityManager.MemoryInfo()
                        .also(activityManager::getMemoryInfo)
                        .availMem
                }
                delay(60_000L)
            }
        }
    }
    val freeRamText = if (freeRamBytes > 0L) {
        android.text.format.Formatter.formatShortFileSize(context, freeRamBytes)
    } else "--"
    var inactivityTick by remember { mutableIntStateOf(0) }
    var cinemaMode by remember { mutableStateOf(false) }
    fun recordUserActivity() {
        inactivityTick++
        cinemaMode = false
    }
    LaunchedEffect(inactivityTick) {
        delay(2_000L)
        withContext(Dispatchers.Default) { System.gc() }
    }
    DisposableEffect(lifecycleOwner) {
        var hasResumed = false
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (hasResumed) homeReturnTick++ else hasResumed = true
                resumeTick++
                recordUserActivity()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val homeReturnProgress = remember { Animatable(1f) }
    LaunchedEffect(homeReturnTick) {
        if (homeReturnTick == 0) return@LaunchedEffect
        homeReturnProgress.snapTo(0f)
        homeReturnProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(450, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        )
    }

    // Format with the app's current locale (reflects the language override, and
    // recomposes on change) — not Locale.getDefault(), which the framework can
    // reset, leaving the date stuck in the previous language.
    val locale = androidx.core.os.ConfigurationCompat
        .getLocales(androidx.compose.ui.platform.LocalConfiguration.current)
        .get(0) ?: Locale.getDefault()
    val time by produceState(initialValue = "", locale, resumeTick) {
        val fmt = SimpleDateFormat("HH:mm", locale)
        while (true) {
            val now = Date()
            value = fmt.format(now)
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }
    val date by produceState(initialValue = "", config.dateFormat, locale, resumeTick) {
        val pattern = com.conreo.couchytv.data.DATE_FORMATS
            .getOrElse(config.dateFormat) { "" }
        if (pattern.isEmpty()) { value = ""; return@produceState }
        val fmt = SimpleDateFormat(pattern, locale)
        while (true) {
            value = fmt.format(Date())
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }
    // New installs are auto-added to the FIRST section.
    LaunchedEffect(apps, appScan.isComplete) {
        if (!appScan.isComplete || apps.isEmpty()) return@LaunchedEffect
        val current = apps.map { it.pkg }.toSet()
        store.update { cfg ->
            if (cfg.knownApps.isEmpty()) cfg.copy(knownApps = current)
            else {
                val added = current - cfg.knownApps
                if (added.isEmpty() && current == cfg.knownApps) cfg
                else {
                    val first = cfg.categories.first().id
                    cfg.copy(
                        knownApps = current,
                        sections = cfg.sections + added.associateWith { setOf(first) },
                    )
                }
            }
        }
    }

    var menuFor by remember { mutableStateOf<AppEntry?>(null) }
    var movePkg by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var wallpaperVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(inactivityTick, showSettings, menuFor, movePkg) {
        cinemaMode = false
        if (showSettings || menuFor != null || movePkg != null) return@LaunchedEffect
        delay(15_000L)
        cinemaMode = true
    }
    fun dismissSettings() {
        showSettings = false
    }

    // Drop empty sections: an empty row is dead space AND a focus trap that
    // stops D-pad navigation from reaching the section below it.
    val categorized = remember(apps, config) {
        AppRepository.categorize(apps, config).filter { it.second.isNotEmpty() }
    }
    // The dock's flat app list (all sections concatenated, de-duped). Hoisted &
    // remembered so its identity stays stable across recompositions — otherwise a
    // fresh list on every clock tick blocks DockArea from strong-skipping.
    val dockApps = remember(categorized) {
        categorized.flatMap { it.second }.distinctBy { it.pkg }
    }
    fun clearBackgroundApps() {
        val packages = (AppRepository.memoryCache ?: apps).map { it.pkg }.distinct()
        scope.launch {
            val allowed = withContext(Dispatchers.IO) {
                Actions.clearBackgroundApps(context.applicationContext, packages)
            }
            Actions.toast(
                context,
                context.getString(
                    if (allowed) R.string.toast_ram_cleanup_requested
                    else R.string.toast_ram_cleanup_restricted
                ),
            )
        }
    }
    val accent = ACCENTS[config.accent.coerceIn(0, ACCENTS.size - 1)]

    // ----- display dimensions -----
    val dockScale = DOCK_ICON_SCALE / uiScale
    val cardWidth: Dp = ICON_SIZES[config.iconScale.coerceIn(0, ICON_SIZES.size - 1)] * dockScale
    val gap: Dp = GAP_SIZES[config.spacing.coerceIn(0, GAP_SIZES.size - 1)] * dockScale

    // ----- move-mode helpers -----
    // Dock: one flat sequence (all sections concatenated). Moving by [delta]
    // positions may cross a section block, so the moved app is re-homed into
    // its new neighbour's section and every affected order list is rebuilt from
    // the resulting sequence.
    // ponytail: a multi-section app (shown once in the dock) is re-homed only
    // for its displayed section; its other memberships are left as-is.
    fun moveDock(delta: Int) {
        val pkg = movePkg ?: return
        val fi = dockApps.indexOfFirst { it.pkg == pkg }
        if (fi < 0) return
        val target = fi + delta
        if (target < 0 || target >= dockApps.size) return
        val flat = dockApps.map { it.pkg }.toMutableList()
        flat.removeAt(fi)
        flat.add(target, pkg)

        val orderCats = config.categories.map { it.id }
        fun dockCatOf(p: String): String {
            val app = apps.firstOrNull { it.pkg == p } ?: return orderCats.last()
            val secs = AppRepository.sectionsOf(app, config)
            return orderCats.firstOrNull { it in secs } ?: orderCats.last()
        }
        val sourceCat = dockCatOf(pkg)
        val targetCat = flat.getOrNull(target - 1)?.let { dockCatOf(it) }
            ?: flat.getOrNull(target + 1)?.let { dockCatOf(it) }
            ?: sourceCat
        val movedApp = apps.firstOrNull { it.pkg == pkg }

        scope.launch {
            store.update { cfg ->
                val newSections = if (movedApp != null && sourceCat != targetCat) {
                    val eff = AppRepository.sectionsOf(movedApp, cfg)
                    cfg.sections + (pkg to (eff - sourceCat + targetCat))
                } else cfg.sections
                val catOf = { p: String -> if (p == pkg) targetCat else dockCatOf(p) }
                val newOrder = cfg.order.toMutableMap()
                for (cid in orderCats) {
                    val seq = flat.filter { catOf(it) == cid }
                    if (seq.isEmpty()) continue
                    // keep any stored (e.g. hidden) packages not on screen
                    val extras = cfg.order[cid].orEmpty().filter { it !in seq }
                    newOrder[cid] = seq + extras
                }
                cfg.copy(sections = newSections, order = newOrder)
            }
        }
    }

    fun moveHorizontal(delta: Int) = moveDock(delta)

    fun moveVertical(@Suppress("UNUSED_PARAMETER") delta: Int) = Unit

    val moveFocus = remember { FocusRequester() }
    LaunchedEffect(categorized, movePkg) {
        if (movePkg != null) runCatching { moveFocus.requestFocus() }
    }

    // ----- wallpaper: decoded off the main thread, downsampled, cached. -----
    val wallpaperImage by produceState<ImageBitmap?>(
        initialValue = null, config.useCustomWallpaper, wallpaperVersion
    ) {
        value = if (!config.useCustomWallpaper) null
        else withContext(Dispatchers.IO) {
            val f = File(context.filesDir, "wallpaper.jpg")
            if (!f.exists()) null
            else runCatching {
                // 1280px is indistinguishable as a scrimmed background but the
                // texture is ~2.3× smaller than 1920 — TV GPUs choke on the
                // first upload of full-res textures. prepareToDraw() moves the
                // upload off the first visible frame.
                decodeDownsampled(f, maxWidth = 1280)
                    ?.also { it.prepareToDraw() }?.asImageBitmap()
            }.getOrNull()
        }
    }
    val wallpaperSharp = wallpaperImage
    val presetBrush = remember(config.wallpaper) {
        WALLPAPERS[config.wallpaper.coerceIn(0, WALLPAPERS.size - 1)].brush()
    }

        // ----- Built-in aerial videos: the manifests ship with the launcher, so
        // there's no external dependency — rotate every 90 seconds. -----
    var prefetchedAerial by remember { mutableStateOf<String?>(null) }
    var prefetchedAerialSource by remember { mutableIntStateOf(-1) }
    val aerialWallpaper by produceState<String?>(
        initialValue = null,
        config.useBuiltinAerials, config.builtinSource, wallpaperVersion,
    ) {
        if (!config.useBuiltinAerials) {
            value = null
            return@produceState
        }
        // NOTE: value is intentionally NOT reset here — when the collection
        // changes, the previous video keeps playing until the new one is
        // picked, instead of flashing back to the preset background.
        val aerials = withContext(Dispatchers.IO) {
            com.conreo.couchytv.data.BuiltinAerials.load(context, config.builtinSource)
        }
        if (aerials.isEmpty()) return@produceState
        val current = value
        val next = prefetchedAerial
            ?.takeIf { prefetchedAerialSource == config.builtinSource && it in aerials && it != current }
            ?: aerials.filterNot { it == current }.randomOrNull()
            ?: aerials.random()
        value = next
    }
    LaunchedEffect(config.useBuiltinAerials, config.builtinSource, aerialWallpaper) {
        prefetchedAerial = null
        prefetchedAerialSource = -1
        val current = aerialWallpaper ?: return@LaunchedEffect
        if (!config.useBuiltinAerials) return@LaunchedEffect
        val aerials = withContext(Dispatchers.IO) {
            com.conreo.couchytv.data.BuiltinAerials.load(context, config.builtinSource)
        }
        prefetchedAerial = aerials.filterNot { it == current }.randomOrNull()
        prefetchedAerialSource = config.builtinSource
    }

    // Aerials stream from a CDN. Right after the TV powers on, the network/DNS
    // isn't up yet, so the first clip fails to load — show the gradient instead
    // of a black screen, and retry: quickly once the network reconnects,
    // otherwise backing off, until a clip streams.
    var aerialError by remember { mutableStateOf(false) }
    LaunchedEffect(aerialError, net.connected) {
        if (!aerialError) return@LaunchedEffect
        delay(if (net.connected) 2500L else 6000L)
        aerialError = false
        wallpaperVersion++
    }

    val corner: Dp = CORNER_RADII[config.cornerRadius.coerceIn(0, CORNER_RADII.size - 1)]
    Box(Modifier.fillMaxSize()) {
    ScaledUi(uiScale) {
    androidx.compose.runtime.CompositionLocalProvider(LocalCornerRadius provides corner) {
    LiteTvTheme(accent = accent) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (cinemaMode) 0f else 1f }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            if (awaitPointerEvent().type == PointerEventType.Press) {
                                recordUserActivity()
                            }
                        }
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        val wakingFromCinema = cinemaMode
                        recordUserActivity()
                        if (wakingFromCinema) return@onPreviewKeyEvent true
                    }
                    // MENU always opens launcher settings — the only entry point
                    // when the user hides the status bar.
                    if (event.type == KeyEventType.KeyDown && event.key == Key.Menu) {
                        showSettings = true
                        return@onPreviewKeyEvent true
                    }
                    if (movePkg == null) return@onPreviewKeyEvent false
                    // Move mode owns EVERY key event. Ending it must happen on
                    // the KEY-UP: ending on key-down let the release fall
                    // through to the card underneath as a click → app launch.
                    if (event.type == KeyEventType.KeyUp) {
                        when (event.key) {
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter,
                            Key.Back, Key.Escape,
                            -> movePkg = null // drop (or cancel) on release
                            else -> {}
                        }
                        return@onPreviewKeyEvent true
                    }
                    when (event.key) {
                        Key.DirectionLeft -> { moveHorizontal(-1); true }
                        Key.DirectionRight -> { moveHorizontal(1); true }
                        Key.DirectionUp -> { moveVertical(-1); true }
                        Key.DirectionDown -> { moveVertical(1); true }
                        else -> true // swallow select/cancel key-downs too
                    }
                }
        ) {
            // Wallpaper + readability scrim.
            // Priority: built-in aerials > local video > photo > preset.
            val videoSpeed = VIDEO_SPEEDS[config.videoSpeed.coerceIn(0, VIDEO_SPEEDS.size - 1)]
            val aerial = aerialWallpaper
            if (aerial != null && net.connected && !aerialError) {
                VideoWallpaper(
                    uri = aerial,
                    speed = videoSpeed,
                    loop = false, // play once, then shuffle to the next aerial
                    coverBrush = presetBrush,
                    preloadUri = prefetchedAerial,
                    maxDurationMs = AERIAL_MAX_DURATION_MS,
                    // Stream failed — a dead clip, or (at power-on) the network
                    // isn't ready yet. Fall back to the gradient and retry via
                    // aerialError, instead of sitting on the gradient cover.
                    onEnded = { wallpaperVersion++ },
                    onError = { aerialError = true },
                )
            } else if (config.useVideoWallpaper && config.videoUri.isNotEmpty()) {
                VideoWallpaper(
                    uri = config.videoUri,
                    speed = videoSpeed,
                    loop = true,
                    coverBrush = presetBrush,
                )
            } else if (wallpaperSharp != null) {
                Image(
                    bitmap = wallpaperSharp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize().background(presetBrush))
            }
            when (config.scrimMode) {
                4 -> {} // off
                3 -> Box(Modifier.fillMaxSize().background(ScrimFull))
                2 -> Box(Modifier.fillMaxSize().background(ScrimBottom))
                1 -> Box(Modifier.fillMaxSize().background(ScrimTop))
                else -> Box(Modifier.fillMaxSize().background(ScrimTopBottom))
            }

            var introShown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(450L)
                introShown = true
            }
            val introProgress by animateFloatAsState(
                targetValue = if (introShown) 1f else 0f,
                animationSpec = tween(500, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                label = "introProgress",
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val progress = homeReturnProgress.value
                        alpha = 0.96f + 0.04f * progress
                        translationY = (1f - progress) * 6.dp.toPx()
                    }
            ) {
                DockArea(
                    modifier = Modifier.fillMaxSize(),
                    apps = dockApps,
                    config = config,
                    accent = accent,
                    movePkg = movePkg,
                    moveFocus = moveFocus,
                    dockScale = dockScale,
                    cardWidth = cardWidth,
                    gap = gap,
                    introShown = introShown,
                    onLaunch = { app -> if (movePkg == null) Actions.launchApp(context, app.pkg) },
                    onMenu = { app -> if (movePkg == null) menuFor = app },
                )
                Column(Modifier.fillMaxSize()) {
                    // The status bar sits ABOVE the content, so Up from the top row
                    // reaches it — and its height IS the content's top inset (the top
                    // padding is a function of the bar's height, nothing hardcoded).
                    // When hidden it collapses to a focusable 4dp strip; Up restores it.
                    var statusBarFocused by remember { mutableStateOf(false) }
                    val statusBarScale = STATUS_BAR_SCALE / uiScale
                    val statusBarHeight by animateDpAsState(
                        targetValue = (if (config.showStatusBar || statusBarFocused) 80.dp else 4.dp) *
                            statusBarScale,
                        label = "statusBarHeight",
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(statusBarHeight)
                            .clipToBounds()
                            .onFocusChanged { statusBarFocused = it.hasFocus }
                            .focusGroup()
                            .graphicsLayer {
                                translationY = (introProgress - 1f) * size.height
                                alpha = introProgress
                            }
                    ) {
                        ScaledUi(statusBarScale) {
                            StatusBar(
                                net = net,
                                time = time,
                                date = date,
                                freeRamText = freeRamText,
                                weather = weather,
                                weatherConfigured = config.weatherCity.isNotBlank(),
                                showVpn = config.showVpnButton,
                                glass = config.statusBarGlass,
                                onVpnClick = {
                                    if (config.vpnApp.isNotEmpty()) Actions.launchApp(context, config.vpnApp)
                                    else Actions.openVpnSettings(context)
                                },
                                onNetworkClick = { Actions.openNetworkSettings(context) },
                                onSettingsClick = { Actions.openSystemSettings(context) },
                                onRamClear = ::clearBackgroundApps,
                                onLauncherSettingsClick = { showSettings = true },
                            )
                        }
                    }
                }
            }

            // ----- dialogs -----
            menuFor?.let { app ->
                AppContextMenu(
                    app = app,
                    isHidden = app.pkg in config.hidden,
                    onDismiss = { menuFor = null },
                    onOpen = { menuFor = null; Actions.launchApp(context, app.pkg) },
                    onMove = { menuFor = null; movePkg = app.pkg },
                    onToggleHide = {
                        menuFor = null
                        scope.launch {
                            store.update {
                                it.copy(
                                    hidden = if (app.pkg in it.hidden) it.hidden - app.pkg
                                    else it.hidden + app.pkg
                                )
                            }
                        }
                    },
                    onAppInfo = { menuFor = null; Actions.openAppInfo(context, app.pkg) },
                    onClose = { menuFor = null; Actions.close(context, app.pkg) },
                    onUninstall = { menuFor = null; Actions.uninstall(context, app.pkg) },
                )
            }

            if (showSettings) {
                SettingsSheet(
                    config = config,
                    apps = apps,
                    store = store,
                    onDismiss = ::dismissSettings,
                    onWallpaperChanged = { wallpaperVersion++ },
                    // Runs on LauncherApp's scope, which survives the dialog
                    // teardown — otherwise the setupDone write gets cancelled.
                    onRerunWizard = {
                        dismissSettings()
                        scope.launch { store.update { it.copy(setupDone = false) } }
                    },
                )
            }
        }
    }
    }
    }
    }
}

/* ----- dock: a single, left-aligned row at the bottom of the screen ----- */

@Composable
private fun DockArea(
    modifier: Modifier,
    apps: List<AppEntry>,
    config: LauncherConfig,
    accent: Color,
    movePkg: String?,
    moveFocus: FocusRequester,
    dockScale: Float,
    cardWidth: Dp,
    gap: Dp,
    introShown: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
) {
    val listState = rememberLazyListState()
    val firstFocus = remember { FocusRequester() }
    var focusClaimed by remember { mutableStateOf(false) }
    var focusedIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(focusedIndex) {
        if (focusedIndex >= 0 &&
            listState.layoutInfo.visibleItemsInfo.none { it.index == focusedIndex }
        ) {
            listState.animateScrollToItem(focusedIndex)
        }
    }
    val dockEntrance by animateFloatAsState(
        targetValue = if (introShown) 1f else 0f,
        animationSpec = tween(800, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "dockEntrance",
    )
    val horizontalBias by animateFloatAsState(
        targetValue = (config.dockHorizontalPosition.coerceIn(0, 100) / 50f) - 1f,
        animationSpec = tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "dockHorizontalPosition",
    )
    val verticalBias by animateFloatAsState(
        targetValue = (config.dockVerticalPosition.coerceIn(0, 100) / 50f) - 1f,
        animationSpec = tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "dockVerticalPosition",
    )

    LaunchedEffect(apps.isNotEmpty(), introShown) {
        if (!introShown || focusClaimed || apps.isEmpty()) return@LaunchedEffect
        repeat(4) {
            if (!focusClaimed) {
                withFrameNanos {}
                focusClaimed = runCatching { firstFocus.requestFocus() }.isSuccess
            }
        }
    }

    BoxWithConstraints(
        modifier.graphicsLayer {
            translationY = (1f - dockEntrance) * size.height * 0.15f
            alpha = dockEntrance
        },
        contentAlignment = BiasAlignment(
            horizontalBias = horizontalBias,
            verticalBias = verticalBias,
        ),
    ) {
        val horizontalPadding = 14.dp * dockScale
        val rowSideInset = cardWidth * 0.22f
        val rowVerticalInset = cardWidth * 0.12f
        val availableWidth = (maxWidth - 48.dp).coerceAtLeast(0.dp)
        val dockWidth = if (apps.isEmpty()) 0.dp else {
            (cardWidth * apps.size + gap * (apps.size - 1) +
                (horizontalPadding + rowSideInset) * 2)
                .coerceAtMost(availableWidth)
        }
        val panelShape = SmoothCornerShape(LocalCornerRadius.current + 14.dp)
        val dockModifier = Modifier
            .padding(horizontal = 24.dp, vertical = 24.dp * dockScale)
            .width(dockWidth)
            .then(
                if (config.dockGlass) {
                    Modifier
                        .background(Color(0xB3121418), panelShape)
                        .background(Color.White.copy(alpha = 0.06f), panelShape)
                } else Modifier
            )
            .padding(horizontal = horizontalPadding, vertical = 2.dp)

        LazyRow(
            state = listState,
            modifier = dockModifier.fillMaxWidth().focusRestorer(),
            contentPadding = PaddingValues(
                start = rowSideInset,
                end = rowSideInset,
                top = rowVerticalInset,
                bottom = rowVerticalInset,
            ),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            items(apps.size, key = { apps[it].pkg }) { index ->
                val app = apps[index]
                var itemModifier: Modifier = Modifier
                if (index == 0) itemModifier = itemModifier.focusRequester(firstFocus)
                if (app.pkg == movePkg) itemModifier = itemModifier.focusRequester(moveFocus)
                AppCard(
                    app = app,
                    isMoving = app.pkg == movePkg,
                    isHidden = app.pkg in config.hidden,
                    accent = accent,
                    cardWidth = cardWidth,
                    iconScale = dockScale,
                    showLabel = config.showAppLabels,
                    modifier = itemModifier,
                    onSelectedChanged = { selected ->
                        if (selected) focusedIndex = index
                    },
                    onLaunch = { onLaunch(app) },
                    onLongPress = { onMenu(app) },
                )
            }
        }
    }
}

/**
 * Shared OkHttp client (built once, lazily) that accepts any TLS cert — used
 * ONLY to stream decorative aerial video. Apple's sylvan.apple.com serves a
 * chain many Android-TV trust stores reject, so normal validation kills the
 * wallpaper. No credentials or private data ever go over this client, so
 * skipping validation is acceptable. One instance for the whole app lifetime —
 * OkHttpDataSource never closes it, so sharing is safe.
 */
private val trustAllHttpClient: okhttp3.OkHttpClient by lazy {
    val trustAll = object : javax.net.ssl.X509TrustManager {
        override fun checkClientTrusted(c: Array<java.security.cert.X509Certificate>?, a: String?) {}
        override fun checkServerTrusted(c: Array<java.security.cert.X509Certificate>?, a: String?) {}
        override fun getAcceptedIssuers() = arrayOf<java.security.cert.X509Certificate>()
    }
    val ctx = javax.net.ssl.SSLContext.getInstance("TLS")
    ctx.init(null, arrayOf<javax.net.ssl.TrustManager>(trustAll), java.security.SecureRandom())
    okhttp3.OkHttpClient.Builder()
        .sslSocketFactory(ctx.socketFactory, trustAll)
        .hostnameVerifier { _, _ -> true }
        .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .build()
}

private const val WALLPAPER_CACHE_MAX_BYTES = 256L * 1024L * 1024L
private const val WALLPAPER_PREFETCH_BYTES = 4L * 1024L * 1024L
private val wallpaperCacheLock = Any()

@Volatile
private var wallpaperVideoCache: androidx.media3.datasource.cache.SimpleCache? = null

private fun getWallpaperVideoCache(context: android.content.Context) =
    wallpaperVideoCache ?: synchronized(wallpaperCacheLock) {
        wallpaperVideoCache ?: androidx.media3.datasource.cache.SimpleCache(
            File(context.applicationContext.filesDir, "wallpaper-video-cache"),
            androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor(WALLPAPER_CACHE_MAX_BYTES),
            androidx.media3.database.StandaloneDatabaseProvider(context.applicationContext),
        ).also { wallpaperVideoCache = it }
    }

private fun wallpaperUpstreamFactory(context: android.content.Context) =
    androidx.media3.datasource.DefaultDataSource.Factory(
        context.applicationContext,
        androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(trustAllHttpClient),
    )

private suspend fun createWallpaperMediaSource(
    context: android.content.Context,
    uri: String,
    maxDurationMs: Long?,
): androidx.media3.exoplayer.source.MediaSource {
    val upstream = wallpaperUpstreamFactory(context)
    val scheme = android.net.Uri.parse(uri).scheme?.lowercase()
    val dataSourceFactory = if (scheme == "http" || scheme == "https") {
        val cache = withContext(Dispatchers.IO) { getWallpaperVideoCache(context) }
        androidx.media3.datasource.cache.CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    } else {
        upstream
    }
    val mediaItem = androidx.media3.common.MediaItem.Builder()
        .setUri(uri)
        .setMediaId(uri)
        .build()
    val mediaSource = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSourceFactory)
        .createMediaSource(mediaItem)
    return maxDurationMs?.let { durationMs ->
        androidx.media3.exoplayer.source.ClippingMediaSource(
            mediaSource,
            0L,
            durationMs * 1_000L,
        )
    } ?: mediaSource
}

private suspend fun preloadWallpaperVideo(context: android.content.Context, uri: String) {
    var source: androidx.media3.datasource.DataSource? = null
    var cancellation: kotlinx.coroutines.DisposableHandle? = null
    try {
        val activeSource = withContext(Dispatchers.IO) {
            androidx.media3.datasource.cache.CacheDataSource.Factory()
                .setCache(getWallpaperVideoCache(context))
                .setUpstreamDataSourceFactory(wallpaperUpstreamFactory(context))
                .setFlags(androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .createDataSource()
        }
        source = activeSource
        val writer = androidx.media3.datasource.cache.CacheWriter(
            activeSource,
            androidx.media3.datasource.DataSpec.Builder()
                .setUri(uri)
                .setLength(WALLPAPER_PREFETCH_BYTES)
                .build(),
            ByteArray(32 * 1024),
            null,
        )
        cancellation = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
            ?.invokeOnCompletion { cause ->
                if (cause is kotlinx.coroutines.CancellationException) writer.cancel()
            }
        withContext(Dispatchers.IO) { writer.cache() }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: java.io.EOFException) {
        // A short clip can end before the requested prefix length.
    } catch (error: java.io.IOException) {
        android.util.Log.w("LiteTV", "wallpaper prefetch failed: $uri", error)
    } finally {
        cancellation?.dispose()
        source?.let { activeSource ->
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                try {
                    activeSource.close()
                } catch (error: java.io.IOException) {
                    android.util.Log.w("LiteTV", "wallpaper prefetch close failed: $uri", error)
                }
            }
        }
    }
}

private val hardwareCodecNames by lazy {
    android.media.MediaCodecList(android.media.MediaCodecList.ALL_CODECS).codecInfos
        .asSequence()
        .filterNot { it.isEncoder }
        .filter { codec ->
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                codec.isHardwareAccelerated
            } else {
                !codec.name.startsWith("OMX.google.") &&
                    !codec.name.startsWith("c2.android.")
            }
        }
        .map { it.name }
        .toSet()
}

/**
 * Live video wallpaper behind the launcher, muted, aspect-filled, via ExoPlayer.
 * [loop] true replays the same clip (a user's own single video); false plays it
 * once then calls [onEnded] so aerials shuffle to the next. The player pauses when
 * the launcher leaves the foreground and releases when this wallpaper leaves composition.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun VideoWallpaper(
    uri: String,
    speed: Float = 1f,
    loop: Boolean = true,
    coverBrush: Brush,
    preloadUri: String? = null,
    maxDurationMs: Long? = null,
    onEnded: () -> Unit = {},
    onError: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val latestUri by rememberUpdatedState(uri)
    val latestOnEnded by rememberUpdatedState(onEnded)

    // Keep the cover until the first frame is rendered, then fade it away quickly.
    val alpha = remember { androidx.compose.animation.core.Animatable(0f) }
    var firstFrameGen by remember { mutableIntStateOf(0) }
    var revealAfterFrame by remember { mutableIntStateOf(Int.MAX_VALUE) }
    var sourceReadyForFrames by remember { mutableStateOf(false) }

    // Keep the player and its SurfaceView attached while another app is in front.
    // Pausing preserves the last rendered frame and avoids rebuilding the decoder
    // when Home returns to the launcher.
    var player by remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }
    DisposableEffect(lifecycleOwner) {
        fun build(): androidx.media3.exoplayer.ExoPlayer {
            val codecSelector =
                androidx.media3.exoplayer.mediacodec.MediaCodecSelector { mimeType, secure, tunneling ->
                    val decoders =
                        androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT
                            .getDecoderInfos(mimeType, secure, tunneling)
                    if (mimeType.startsWith("video/")) {
                        decoders.filter { it.name in hardwareCodecNames }
                    } else {
                        decoders
                    }
                }
            val renderers = androidx.media3.exoplayer.DefaultRenderersFactory(context)
                .setEnableDecoderFallback(false)
                .setMediaCodecSelector(codecSelector)
            return androidx.media3.exoplayer.ExoPlayer.Builder(context)
                .setRenderersFactory(renderers)
                .setWakeMode(androidx.media3.common.C.WAKE_MODE_NONE)
                .setLoadControl(
                    androidx.media3.exoplayer.DefaultLoadControl.Builder()
                        .setBufferDurationsMs(2_000, 8_000, 500, 1_000)
                        .setTargetBufferBytes(12 * 1024 * 1024)
                        .build()
                )
                .build().apply {
                    repeatMode = if (loop) androidx.media3.common.Player.REPEAT_MODE_ONE
                        else androidx.media3.common.Player.REPEAT_MODE_OFF
                    volume = 0f
                    videoScalingMode =
                        androidx.media3.common.C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                    playWhenReady = false
                    setPlaybackSpeed(speed)
                }
        }
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME ->
                    if (player == null) player = build()
                    else player?.playWhenReady = true
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> player?.playWhenReady = false
                else -> {}
            }
        }
        // Already resumed when we enter composition (first launch, config change) →
        // build now instead of waiting for the next ON_RESUME.
        if (player == null &&
            lifecycleOwner.lifecycle.currentState
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        ) {
            player = build()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player?.release()
            player = null
        }
    }

    LaunchedEffect(player == null) { if (player == null) alpha.snapTo(0f) }
    LaunchedEffect(player, speed, loop) {
        player?.setPlaybackSpeed(speed)
        player?.repeatMode = if (loop) androidx.media3.common.Player.REPEAT_MODE_ONE
            else androidx.media3.common.Player.REPEAT_MODE_OFF
        player?.playWhenReady = true
    }
    DisposableEffect(player) {
        val p = player ?: return@DisposableEffect onDispose { }
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onRenderedFirstFrame() { firstFrameGen++ }
            override fun onMediaItemTransition(
                mediaItem: androidx.media3.common.MediaItem?,
                reason: Int,
            ) {
                if (mediaItem?.mediaId != latestUri) latestOnEnded()
            }
            override fun onPlaybackStateChanged(state: Int) {
                // Clip finished (loop off) → advance to the next aerial.
                if (state == androidx.media3.common.Player.STATE_ENDED) latestOnEnded()
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                android.util.Log.w("LiteTV", "wallpaper play error ${error.errorCodeName}: $uri")
                onError()
            }
        }
        p.addListener(listener)
        onDispose { p.removeListener(listener) }
    }
    // Keep the current clip running while the next source is prepared in the
    // playlist; this avoids stopping the SurfaceView at each aerial transition.
    LaunchedEffect(player, uri, preloadUri, maxDurationMs) {
        val p = player ?: return@LaunchedEffect
        if (p.currentMediaItem?.mediaId == uri) {
            repeat(p.currentMediaItemIndex) { p.removeMediaItem(0) }
            while (p.mediaItemCount > 1) p.removeMediaItem(p.mediaItemCount - 1)
            preloadUri?.takeIf { it != uri }?.let { next ->
                p.addMediaSource(createWallpaperMediaSource(context, next, maxDurationMs))
            }
            return@LaunchedEffect
        }
        sourceReadyForFrames = false
        if (firstFrameGen > 0 && alpha.value > 0f) {
            alpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(800, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            )
        } else {
            alpha.snapTo(0f)
        }
        try {
            val mediaSources = buildList {
                add(createWallpaperMediaSource(context, uri, maxDurationMs))
                preloadUri?.takeIf { it != uri }?.let { next ->
                    add(createWallpaperMediaSource(context, next, maxDurationMs))
                }
            }
            revealAfterFrame = firstFrameGen + 1
            p.setMediaSources(mediaSources)
            p.prepare()
            sourceReadyForFrames = true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("LiteTV", "wallpaper source setup failed: $uri", error)
            onError()
            return@LaunchedEffect
        }
        // Stall watchdog: if no frame has rendered in 2.5s (a dead/unreachable
        // stream), skip to the next clip instead of sitting on the cover. Cancelled
        // automatically when the uri (or player) changes.
        delay(2_500L)
        // Only a real stall counts. While the app isn't RESUMED the SurfaceView may
        // have no surface, so NO clip can render — tripping here would falsely flag
        // an error and drop to the gradient. Skip unless resumed.
        val resumed = lifecycleOwner.lifecycle.currentState
            .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
        if (firstFrameGen < revealAfterFrame && resumed) {
            android.util.Log.w("LiteTV", "wallpaper stalled (no frame in 2.5s), skipping: $uri")
            onError()
        }
    }
    // Animate the cover away on the first frame of the newly prepared source.
    LaunchedEffect(firstFrameGen, revealAfterFrame, sourceReadyForFrames) {
        if (sourceReadyForFrames && firstFrameGen >= revealAfterFrame) {
            alpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            )
        }
    }
    LaunchedEffect(preloadUri) {
        val next = preloadUri ?: return@LaunchedEffect
        if (next != uri) preloadWallpaperVideo(context, next)
    }
    // SurfaceView, NOT TextureView: it's composited by the system (SurfaceFlinger)
    // on its own thread, so the video never stutters when the UI thread is busy
    // (composition and remote focus changes) — a TextureView composites on the UI thread
    // and freezes under load. It shows through the transparent window (see
    // MainActivity.setBackgroundDrawable(null)). A SurfaceView can't alpha-blend,
    // so keep an opaque wallpaper cover above it until the first frame is ready.
    Box(Modifier.fillMaxSize()) {
        androidx.compose.ui.viewinterop.AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx -> android.view.SurfaceView(ctx) },
            // Bind the surface to whichever player is current. Re-runs when the
            // player is rebuilt on return (the old, released one needs no cleanup);
            // a no-op when it's null after release.
            update = { view -> player?.setVideoSurfaceView(view) },
        )
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = 1f - alpha.value }
                .background(coverBrush)
        )
    }
}

/** Decodes a bitmap with an inSampleSize so its width stays near [maxWidth]. */
private fun decodeDownsampled(file: File, maxWidth: Int): android.graphics.Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeFile(file.absolutePath, opts)
}
