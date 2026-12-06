package com.conreo.couchytv.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.conreo.couchytv.Actions
import com.conreo.couchytv.data.AppEntry
import com.conreo.couchytv.data.AppRepository
import com.conreo.couchytv.data.ConfigStore
import com.conreo.couchytv.data.LAYOUT_DOCK
import com.conreo.couchytv.data.MemoryPressure
import com.conreo.couchytv.data.LAYOUT_GRID
import com.conreo.couchytv.data.LauncherConfig
import com.conreo.couchytv.data.NetStatus
import com.conreo.couchytv.data.networkStatusFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Card width at 100 % icon size; the user picks 50 %..130 % of this. */
val ICON_BASE_WIDTH = 190.dp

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
// Bottom only — dark band under the dock/labels, rest clear.
private val ScrimBottom = Brush.verticalGradient(
    0.0f to Color.Black.copy(alpha = 0f),
    0.80f to Color.Black.copy(alpha = 0f),
    1.0f to Color.Black.copy(alpha = 0.5f),
)
/** Spacing steps between cards — 5 levels. */
val GAP_SIZES = listOf(4.dp, 10.dp, 16.dp, 24.dp, 32.dp)
/** Video wallpaper playback speeds (index stored in config.videoSpeed). */
val VIDEO_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f)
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
// recompose every reader, including those inside subcompositions like the
// dock's BoxWithConstraints (its 2nd-row peek) — static wouldn't reach them.
val LocalCornerRadius = androidx.compose.runtime.compositionLocalOf { 10.dp }

/**
 * How many full-size cards fit in [available] width, and the spacing to use.
 * Icons NEVER shrink: if the requested gap doesn't fit, the gap is squeezed
 * instead so every icon keeps its exact size.
 */
fun fitRow(available: Dp, cardWidth: Dp, gap: Dp): Pair<Int, Dp> {
    val cols = (((available + gap) / (cardWidth + gap)).toInt()).coerceAtLeast(1)
    val leftover = available - cardWidth * cols
    val used = if (cols > 1 && leftover > 0.dp) {
        val spread = leftover / (cols - 1)
        if (spread < gap) spread else gap
    } else 0.dp
    return cols to used
}

/** Unwrap a (possibly wrapped) Context to its host Activity, or null. */
private fun android.content.Context.findActivity(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

@OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)
@Composable
fun LauncherApp(rescanTick: Int, showBootLogo: Boolean = true) {
    val context = LocalContext.current
    val store = remember { ConfigStore(context.applicationContext) }
    val scope = rememberCoroutineScope()

    // Wait for the persisted config before drawing anything, so the setup
    // wizard never flashes for users who already completed it.
    val configOrNull by produceState<LauncherConfig?>(initialValue = null) {
        store.flow.collect { value = it }
    }
    // Kick off the app scan on the FIRST composition — concurrent with the
    // DataStore config read, not serialized after it (scan takes no config).
    // Warm relaunches start from the in-memory cache (instant); a fresh scan
    // still runs to pick up changes. Not rendered until past the gates below.
    val appsOrNull by produceState(initialValue = AppRepository.memoryCache, rescanTick) {
        value = withContext(Dispatchers.IO) { AppRepository.scan(context.applicationContext) }
    }
    val config = configOrNull ?: run {
        LoadingScreen(showCouch = showBootLogo)
        return
    }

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
    // every other mode draws an opaque wallpaper, so keep the window opaque then
    // (a transparent window would let whatever is behind the home leak through).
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
                )
            }
        }
        return
    }

    // Hold the sober loading screen until the launcher can render COMPLETE —
    // every app scanned and every icon decoded.
    val apps = appsOrNull ?: run {
        LoadingScreen(showCouch = showBootLogo)
        return
    }
    // flowOn(IO): the callbackFlow's initial compute() does ConnectivityManager
    // binder calls — keep them off the main thread on the first real frame.
    val net by remember { networkStatusFlow(context).flowOn(Dispatchers.IO) }
        .collectAsStateWithLifecycle(initialValue = NetStatus())

    // New installs are auto-added to the FIRST section.
    LaunchedEffect(apps) {
        if (apps.isEmpty()) return@LaunchedEffect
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
    val accent = ACCENTS[config.accent.coerceIn(0, ACCENTS.size - 1)]

    // ----- display dimensions: size + spacing drive everything, columns
    // are always derived from available width (never a fixed count) -----
    val cardWidth: Dp = ICON_BASE_WIDTH * (config.iconPercent.coerceIn(50, 130) / 100f)
    val gap: Dp = GAP_SIZES[config.spacing.coerceIn(0, GAP_SIZES.size - 1)]

    // Columns as laid out on screen (mirrors the padding used by GridSection /
    // DockArea) — move mode needs them to shift an icon up/down by a full row.
    val screenW: Dp = LocalConfiguration.current.screenWidthDp.dp
    val gridCols = fitRow(screenW - 88.dp, cardWidth, gap).first
    val dockCols = fitRow(screenW - 116.dp, cardWidth, gap).first

    // ----- move-mode helpers -----
    fun findMoving(): Triple<Int, List<AppEntry>, Int>? {
        val pkg = movePkg ?: return null
        categorized.forEachIndexed { catIndex, (_, list) ->
            val i = list.indexOfFirst { it.pkg == pkg }
            if (i >= 0) return Triple(catIndex, list, i)
        }
        return null
    }

    fun moveWithinRow(delta: Int) {
        val (catIndex, list, i) = findMoving() ?: return
        val j = i + delta
        if (j < 0 || j >= list.size) return
        val catId = categorized[catIndex].first.id
        val newOrder = list.map { it.pkg }.toMutableList().also { l ->
            val tmp = l[i]; l[i] = l[j]; l[j] = tmp
        }
        scope.launch { store.update { it.copy(order = it.order + (catId to newOrder)) } }
    }

    fun moveAcrossRows(delta: Int) {
        val (catIndex, list, i) = findMoving() ?: return
        val target = catIndex + delta
        if (target < 0 || target >= categorized.size) return
        val pkg = movePkg ?: return
        val app = apps.firstOrNull { it.pkg == pkg } ?: return
        val sourceId = categorized[catIndex].first.id
        val targetId = categorized[target].first.id
        val targetList = categorized[target].second
        if (targetList.any { it.pkg == pkg }) return // already in target section
        val insertAt = i.coerceAtMost(targetList.size)
        val newTargetOrder = targetList.map { it.pkg }.toMutableList().also { it.add(insertAt, pkg) }
        val newSourceOrder = list.map { it.pkg }.filter { it != pkg }
        scope.launch {
            store.update { cfg ->
                val effective = AppRepository.sectionsOf(app, cfg)
                cfg.copy(
                    sections = cfg.sections + (pkg to (effective - sourceId + targetId)),
                    order = cfg.order + (sourceId to newSourceOrder) + (targetId to newTargetOrder),
                )
            }
        }
    }

    // Reorder the moving app within its own section to a new index.
    fun reorderWithin(catIndex: Int, list: List<AppEntry>, from: Int, to: Int) {
        if (from == to) return
        val catId = categorized[catIndex].first.id
        val seq = list.map { it.pkg }.toMutableList()
        val p = seq.removeAt(from)
        seq.add(to.coerceIn(0, seq.size), p)
        scope.launch { store.update { it.copy(order = it.order + (catId to seq)) } }
    }

    // Grid: up/down move by a full row (±cols) inside the section; past the
    // top/bottom edge it hops to the neighbouring section.
    fun moveGridVertical(delta: Int, cols: Int) {
        val (catIndex, list, i) = findMoving() ?: return
        val size = list.size
        if (delta < 0) {
            if (i < cols) moveAcrossRows(-1) else reorderWithin(catIndex, list, i, i - cols)
        } else {
            val lastRowStart = ((size - 1) / cols) * cols
            if (i >= lastRowStart) moveAcrossRows(1)
            else reorderWithin(catIndex, list, i, minOf(i + cols, size - 1))
        }
    }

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

    fun moveHorizontal(delta: Int) =
        if (config.layout == LAYOUT_DOCK) moveDock(delta) else moveWithinRow(delta)

    fun moveVertical(delta: Int) = when (config.layout) {
        LAYOUT_GRID -> moveGridVertical(delta, gridCols)
        LAYOUT_DOCK -> moveDock(if (delta < 0) -dockCols else dockCols)
        else -> moveAcrossRows(delta)
    }

    val moveFocus = remember { FocusRequester() }
    LaunchedEffect(categorized, movePkg) {
        if (movePkg != null) runCatching { moveFocus.requestFocus() }
    }

    // ----- wallpaper: decoded off the main thread, downsampled, cached.
    // A ~100px copy is decoded alongside: upscaled by the GPU it looks
    // blurred, and crossfading it in costs one texture blend per frame
    // instead of a full-screen RenderEffect blur (heavy on TV GPUs). -----
    val wallpaperSharp by produceState<ImageBitmap?>(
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
    val presetBrush = remember(config.wallpaper) {
        WALLPAPERS[config.wallpaper.coerceIn(0, WALLPAPERS.size - 1)].brush()
    }

    // ----- Built-in aerial videos: the manifests ship with the launcher, so
    // there's no external dependency — VideoWallpaper rotates through the
    // collection (next clip preloaded, then a long crossfade). -----
    val aerialPlaylist by produceState<List<String>>(
        initialValue = emptyList(),
        config.useBuiltinAerials, config.builtinSource,
    ) {
        value = if (!config.useBuiltinAerials) emptyList()
        else withContext(Dispatchers.IO) {
            com.conreo.couchytv.data.BuiltinAerials.load(context, config.builtinSource)
        }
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
                .onPreviewKeyEvent { event ->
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
            if (aerialPlaylist.isNotEmpty() && net.connected && !aerialError) {
                VideoWallpaper(
                    uris = aerialPlaylist,
                    speed = videoSpeed,
                    loop = false, // play once, then crossfade to the next aerial
                    coverBrush = presetBrush,
                    restartKey = wallpaperVersion,
                    // Stream failed — a dead clip, or (at power-on) the network
                    // isn't ready yet. Fall back to the gradient and retry via
                    // aerialError, instead of sitting on the gradient cover.
                    onError = { aerialError = true },
                )
            } else if (config.useVideoWallpaper && config.videoUri.isNotEmpty()) {
                VideoWallpaper(
                    uris = listOf(config.videoUri),
                    speed = videoSpeed,
                    loop = true,
                    coverBrush = presetBrush,
                    restartKey = wallpaperVersion,
                )
            } else if (wallpaperSharp != null) {
                val sharp = wallpaperSharp
                if (sharp != null) {
                    Image(
                        bitmap = sharp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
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

            // Launch entrance: after the boot logo, wait a beat, then the glass
            // panels slide in (status bar from the top, dock from the bottom) and
            // the icons fade in after.
            var introShown by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { delay(450); introShown = true }
            val introTop by animateFloatAsState(
                targetValue = if (introShown) 1f else 0f,
                animationSpec = tween(340, easing = FastOutSlowInEasing),
                label = "introTop",
            )

            Column(Modifier.fillMaxSize()) {
                // The status bar sits ABOVE the content, so Up from the top row
                // reaches it — and its height IS the content's top inset (the top
                // padding is a function of the bar's height, nothing hardcoded).
                // When hidden it collapses to an invisible 4dp strip that is still
                // focusable: Up from the top row slides it back into view.
                var statusBarFocused by remember { mutableStateOf(false) }
                val statusBarHeight by animateDpAsState(
                    targetValue = if (config.showStatusBar || statusBarFocused) 80.dp else 4.dp,
                    label = "statusBarHeight",
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(statusBarHeight)
                        .clipToBounds()
                        .onFocusChanged { statusBarFocused = it.hasFocus }
                        .focusGroup()
                        // Entrance: slide down from the top + fade in.
                        .graphicsLayer {
                            translationY = (introTop - 1f) * size.height
                            alpha = introTop
                        }
                ) {
                    StatusBar(
                        net = net,
                        h24 = config.h24,
                        dateFormat = config.dateFormat,
                        onNetworkClick = { Actions.openNetworkSettings(context) },
                        onAdjust = { showSettings = true },
                        onSystemSettings = { Actions.openSystemSettings(context) },
                    )
                }
                when (config.layout) {
                    LAYOUT_DOCK -> DockArea(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        apps = dockApps,
                        config = config,
                        accent = accent,
                        movePkg = movePkg,
                        moveFocus = moveFocus,
                        cardWidth = cardWidth,
                        gap = gap,
                        intro = introShown,
                        onLaunch = { app -> if (movePkg == null) Actions.launchApp(context, app.pkg) },
                        onMenu = { app -> if (movePkg == null) menuFor = app },
                    )
                    else -> {
                        // Magnetic vertical scroll: the focused row is pinned to a
                        // fixed pivot just below the status bar, so the row above
                        // slides off leaving ~15% of its card peeking (like the
                        // dock's row-1 peek) and the target row drops into place and
                        // snaps. Same peek at the bottom. The pivot leaves room for
                        // the section label + a 15%-card sliver above the focused row.
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val cardHeightPx = with(density) { (cardWidth * 9f / 16f).toPx() }
                        val peekPx = cardHeightPx * 0.15f
                        val labelPx = with(density) {
                            if (config.showCategoryNames) 34.dp.toPx() else 0f
                        }
                        val pivotPx = peekPx + labelPx
                        val vPivot = remember(pivotPx) {
                            object : androidx.compose.foundation.gestures.BringIntoViewSpec {
                                override fun calculateScrollDistance(
                                    offset: Float,
                                    size: Float,
                                    containerSize: Float,
                                ): Float = offset - pivotPx
                            }
                        }
                        // Rows crossing the top edge fade out (and back in on the way
                        // down) instead of being hard-clipped by an invisible wall.
                        // Kept to the peek sliver so the focused section's label,
                        // which sits just below it, stays fully readable.
                        val fadePx = peekPx
                        // Hoisted out of drawWithContent: rebuilt inside the draw
                        // lambda it re-allocated a Brush (+ shader) every frame.
                        val fadeBrush = remember(fadePx) {
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startY = 0f,
                                endY = fadePx,
                            )
                        }
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides vPivot
                        ) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    // Restore the last-focused card when focus returns
                                    // (e.g. coming back down from the status bar).
                                    .focusRestorer()
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(brush = fadeBrush, blendMode = BlendMode.DstIn)
                                    },
                                contentPadding = PaddingValues(
                                    top = with(density) { pivotPx.toDp() },
                                    bottom = with(density) { peekPx.toDp() } + 16.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                        items(categorized.size, key = { categorized[it].first.id }) { rowIndex ->
                            val (cat, catApps) = categorized[rowIndex]
                            val isGrid = config.layout == LAYOUT_GRID
                            // One-shot launch entrance (tied to introShown, so it never
                            // replays on scroll/navigation): carousel rows slide in from
                            // alternating sides and decelerate; the grid blooms per-icon
                            // (inside GridSection). The label fades in after either.
                            val rowEnter by animateFloatAsState(
                                targetValue = if (introShown) 1f else 0f,
                                animationSpec = tween(500, easing = LinearOutSlowInEasing),
                                label = "rowEnter",
                            )
                            val labelAlpha by animateFloatAsState(
                                targetValue = if (introShown) 1f else 0f,
                                animationSpec = tween(280, delayMillis = 320),
                                label = "labelFade",
                            )
                            val slideDir = if (rowIndex % 2 == 0) 1f else -1f
                            Column(
                                modifier = if (!isGrid) Modifier.graphicsLayer {
                                    translationX = (1f - rowEnter) * slideDir * size.width
                                    alpha = rowEnter
                                } else Modifier
                            ) {
                                if (config.showCategoryNames) {
                                    Text(
                                        // Quiet uppercase divider, not competing with
                                        // the icons below it.
                                        text = cat.name.uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White.copy(alpha = 0.6f),
                                        letterSpacing = 1.5.sp,
                                        // Both grid and carousel start their content at
                                        // the 44dp margin, so the label sits above the
                                        // first icon.
                                        modifier = Modifier
                                            .graphicsLayer { alpha = labelAlpha }
                                            .padding(start = 44.dp, bottom = 10.dp),
                                    )
                                }
                                if (isGrid) {
                                    GridSection(
                                        catApps, config, accent, movePkg, moveFocus,
                                        cardWidth, gap, introShown,
                                        onLaunch = { app -> if (movePkg == null) Actions.launchApp(context, app.pkg) },
                                        onMenu = { app -> if (movePkg == null) menuFor = app },
                                    )
                                } else {
                                    CarouselSection(
                                        catApps, config, accent, movePkg, moveFocus,
                                        cardWidth, gap,
                                        onLaunch = { app -> if (movePkg == null) Actions.launchApp(context, app.pkg) },
                                        onMenu = { app -> if (movePkg == null) menuFor = app },
                                    )
                                }
                            }
                        }
                            }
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
                    onDismiss = { showSettings = false },
                    onWallpaperChanged = { wallpaperVersion++ },
                    // Runs on LauncherApp's scope, which survives the dialog
                    // teardown — otherwise the setupDone write gets cancelled.
                    onRerunWizard = {
                        showSettings = false
                        scope.launch { store.update { it.copy(setupDone = false) } }
                    },
                )
            }
        }
    }
    }
    }
    // Fondu: the couch boot logo fades out over the freshly-drawn launcher.
    // Wait for a real drawn frame (not just first composition) so the fade
    // begins once the heavy first frame is actually on screen — the breathing
    // logo covers that hitch instead of fading out through it.
    var booted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { withFrameNanos {}; withFrameNanos {}; booted = true }
    androidx.compose.animation.AnimatedVisibility(
        visible = !booted,
        enter = androidx.compose.animation.EnterTransition.None,
        exit = androidx.compose.animation.fadeOut(tween(500)),
        modifier = Modifier.fillMaxSize(),
    ) { LoadingScreen(showCouch = showBootLogo) }
    }
}

/* --------------------- carousel: fixed selection --------------------- */

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CarouselSection(
    catApps: List<AppEntry>,
    config: LauncherConfig,
    accent: Color,
    movePkg: String?,
    moveFocus: FocusRequester,
    cardWidth: Dp,
    gap: Dp,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
) {
    val state = rememberLazyListState()
    // Pivot scrolling done RIGHT: instead of letting the default
    // bring-into-view scroll minimally and then re-pinning by hand (two
    // fighting animations = the janky feel), we replace the scroll spec so
    // the ONLY scroll that ever happens places the focused card at the
    // fixed pivot (the 44dp start padding) in one smooth motion.
    val padPx = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.toPx() }
    val pivotSpec = remember(padPx) {
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override fun calculateScrollDistance(
                offset: Float,
                size: Float,
                containerSize: Float,
            ): Float = offset - padPx
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides pivotSpec
    ) {
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = 44.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            items(catApps.size, key = { catApps[it].pkg }) { i ->
                val app = catApps[i]
                val moving = app.pkg == movePkg
                AppCard(
                    app = app,
                    isMoving = moving,
                    isHidden = app.pkg in config.hidden,
                    accent = accent,
                    cardWidth = cardWidth,
                    showLabel = config.showAppLabels,
                    modifier = if (moving) Modifier.focusRequester(moveFocus) else Modifier,
                    onLaunch = { onLaunch(app) },
                    onLongPress = { onMenu(app) },
                )
            }
        }
    }
}

/* ------------------- grid: everything on screen ------------------- */

/** Columns are derived from the available width, card size and spacing —
 *  a row can never overflow, so the last icon is never squeezed. */
@Composable
private fun GridSection(
    catApps: List<AppEntry>,
    config: LauncherConfig,
    accent: Color,
    movePkg: String?,
    moveFocus: FocusRequester,
    cardWidth: Dp,
    gap: Dp,
    intro: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 44.dp, vertical = 8.dp),
        contentAlignment = Alignment.TopStart,
    ) {
        // fitRow only decides how MANY columns fit; the gap is then expanded so the
        // row fills the width exactly — left margin == right margin (both 44dp) for
        // any icon size / spacing, and every section lines up column-for-column.
        val (cols, _) = fitRow(maxWidth, cardWidth, gap)
        val gapUsed = if (cols > 1) (maxWidth - cardWidth * cols) / (cols - 1) else 0.dp
        val blockWidth = cardWidth * cols + gapUsed * (cols - 1)
        val rows = catApps.chunked(cols)
        // Launch entrance: icons bloom out from the section's centre — the middle
        // tiles pop first (scale + fade), outer ones stagger by distance. One-shot
        // via `intro`; sections composed later (scroll) start settled, no replay.
        val centerR = (rows.size - 1) / 2f
        val centerC = (cols - 1) / 2f
        val maxDist = kotlin.math.hypot(centerC.toDouble(), centerR.toDouble())
            .toFloat().coerceAtLeast(1f)
        Column(
            Modifier.width(blockWidth),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            rows.forEachIndexed { r, rowApps ->
                Row(horizontalArrangement = Arrangement.spacedBy(gapUsed)) {
                    rowApps.forEachIndexed { c, app ->
                        val moving = app.pkg == movePkg
                        val dist = kotlin.math.hypot((c - centerC).toDouble(), (r - centerR).toDouble()).toFloat()
                        val bloom by animateFloatAsState(
                            targetValue = if (intro) 1f else 0f,
                            animationSpec = tween(
                                durationMillis = 300,
                                delayMillis = (dist / maxDist * 240f).toInt(),
                                easing = FastOutSlowInEasing,
                            ),
                            label = "bloom",
                        )
                        AppCard(
                            app = app,
                            isMoving = moving,
                            isHidden = app.pkg in config.hidden,
                            accent = accent,
                            cardWidth = cardWidth,
                            showLabel = config.showAppLabels,
                            modifier = (if (moving) Modifier.focusRequester(moveFocus) else Modifier)
                                .graphicsLayer {
                                    alpha = bloom
                                    val s = 0.8f + 0.2f * bloom
                                    scaleX = s
                                    scaleY = s
                                },
                            onLaunch = { onLaunch(app) },
                            onLongPress = { onMenu(app) },
                        )
                    }
                }
            }
        }
    }
}

/* ----- dock: ONE horizontal line of icons, anchored anywhere on screen ----- */

@Composable
private fun DockArea(
    modifier: Modifier,
    apps: List<AppEntry>,
    config: LauncherConfig,
    accent: Color,
    movePkg: String?,
    moveFocus: FocusRequester,
    cardWidth: Dp,
    gap: Dp,
    intro: Boolean,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
) {
    val dockFocus = remember { FocusRequester() }
    LaunchedEffect(intro) {
        if (!intro) return@LaunchedEffect // wait for the launch entrance
        // Claim focus over the first few frames (not after a delay): otherwise the
        // focus, briefly orphaned when the old row's node leaves, snaps to the first
        // focusable — the status-bar Wi-Fi icon — and flashes selected before we grab it.
        repeat(4) {
            withFrameNanos {}
            runCatching { dockFocus.requestFocus() }
        }
    }

    BoxWithConstraints(modifier) {
        val cardHeight = cardWidth * 9f / 16f
        // The row's measured height once it is laid out; until then the analytic
        // estimate. Using the real height is what lets 100 % put the container's
        // last pixel exactly on the screen's bottom edge — no phantom margin.
        var measuredRowPx by remember { mutableIntStateOf(0) }
        val estimatedHeight = cardHeight + DockUnderlineSpace + DockRowPadding * 2
        val dockHeight = if (measuredRowPx > 0) {
            with(androidx.compose.ui.platform.LocalDensity.current) { measuredRowPx.toDp() }
        } else estimatedHeight
        // Dock anchor: 0 % = flush with the left/top edge, 100 % = flush with the
        // right/bottom edge. No minimum margin anywhere, so every 1 % step moves.
        val anchorX = config.dockX.coerceIn(0, 100) / 100f
        val anchorY = config.dockY.coerceIn(0, 100) / 100f
        val contentWidth = if (apps.isEmpty()) 0.dp
        else cardWidth * apps.size + gap * (apps.size - 1)
        // The padding belongs to the row, so a full row is never clipped at the
        // edges — and the focused icon has room to grow and show its underline.
        val rowWidth = minOf(contentWidth + DockRowPadding * 2, maxWidth)
        // When the row overflows, its trailing padding would cut the last card
        // short of the screen edge: drop it so cards run to the physical border.
        val endPadding = if (contentWidth + DockRowPadding * 2 > maxWidth) 0.dp else DockRowPadding
        val offsetX = (maxWidth - rowWidth) * anchorX
        val offsetY = (maxHeight - dockHeight) * anchorY

        AnimatedVisibility(
            visible = intro,
            enter = fadeIn(tween(200, delayMillis = 220)),
            exit = fadeOut(tween(90)),
            modifier = Modifier.offset(x = offsetX, y = offsetY),
        ) {
            DockRow(
                apps = apps,
                config = config,
                accent = accent,
                movePkg = movePkg,
                moveFocus = moveFocus,
                dockFocus = dockFocus,
                cardWidth = cardWidth,
                gap = gap,
                rowWidth = rowWidth,
                endPadding = endPadding,
                modifier = Modifier.onSizeChanged { measuredRowPx = it.height },
                onLaunch = onLaunch,
                onMenu = onMenu,
            )
        }
    }
}

/** Breathing room inside the dock row; the focused icon grows into it. */
private val DockRowPadding = 24.dp
/** Room the focused icon's underline needs below the card. */
private val DockUnderlineSpace = 8.dp
/** Width of the soft dissolve at each scrollable edge. */
private val DockFadeWidth = 56.dp

/**
 * The dock itself: ONE LazyRow, never wrapping to a second line. Scrolling is
 * horizontal only (Down is consumed so it cannot open anything below). The left
 * edge dissolves softly while icons are cut behind it; the right edge has no
 * mask and no trailing padding, so cards stay fully drawn until they cross the
 * physical border of the screen.
 */
@Composable
private fun DockRow(
    apps: List<AppEntry>,
    config: LauncherConfig,
    accent: Color,
    movePkg: String?,
    moveFocus: FocusRequester,
    dockFocus: FocusRequester,
    cardWidth: Dp,
    gap: Dp,
    rowWidth: Dp,
    endPadding: Dp,
    modifier: Modifier = Modifier,
    onLaunch: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
) {
    val state = rememberLazyListState()
    val canScrollBackward by remember { androidx.compose.runtime.derivedStateOf { state.canScrollBackward } }
    // Brush built once (a fresh Brush = a fresh shader every frame).
    val fadePx = with(androidx.compose.ui.platform.LocalDensity.current) { DockFadeWidth.toPx() }
    val leftFade = remember(fadePx) {
        Brush.horizontalGradient(
            0f to Color.Transparent,
            0.5f to Color.Black.copy(alpha = 0.9f),
            1f to Color.Black,
        )
    }

    LazyRow(
        state = state,
        contentPadding = PaddingValues(
            start = DockRowPadding,
            end = endPadding,
            top = DockRowPadding,
            bottom = DockRowPadding,
        ),
        modifier = modifier
            .width(rowWidth)
            // Strictly one line: swallowing Down here is what keeps the dock from
            // ever opening a second row or an app grid underneath it.
            .onPreviewKeyEvent { e ->
                e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown
            }
            // Offscreen layer: required for BlendMode.DstIn to erase alpha of
            // what has already been drawn (no opaque overlay involved).
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (canScrollBackward) {
                    drawRect(
                        brush = leftFade,
                        size = androidx.compose.ui.geometry.Size(fadePx, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        items(apps.size, key = { apps[it].pkg }) { i ->
            val app = apps[i]
            val moving = app.pkg == movePkg
            AppCard(
                app = app,
                isMoving = moving,
                isHidden = app.pkg in config.hidden,
                accent = accent,
                cardWidth = cardWidth,
                showLabel = config.showAppLabels,
                dockStyle = true,
                modifier = when {
                    moving -> Modifier.focusRequester(moveFocus)
                    i == 0 -> Modifier.focusRequester(dockFocus)
                    else -> Modifier
                },
                onLaunch = { onLaunch(app) },
                onLongPress = { onMenu(app) },
            )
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

/** Wallpaper rotation: a new clip starts every 4 minutes. */
private const val WALLPAPER_ROTATE_MS = 240_000L
/** Dim the running clip to 92 % before swapping the media item. */
private const val WALLPAPER_DIM_IN_MS = 900
/** Reveal the new clip once its first frame is really on the panel. */
private const val WALLPAPER_DIM_OUT_MS = 1_400
/** How long a new clip may take to render its first frame. */
private const val WALLPAPER_READY_TIMEOUT_MS = 12_000L
/** Stuck in BUFFERING for this long → hard restart. */
private const val WALLPAPER_BUFFER_STALL_MS = 4_000L
/** Playhead frozen for this long while playing → hard restart. */
private const val WALLPAPER_POSITION_STALL_MS = 3_000L
/** Grace period before restarting after a decoder error. */
private const val WALLPAPER_RESTART_DELAY_MS = 300L

private val DimInEasing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)
private val DimOutEasing = androidx.compose.animation.core.CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)

/**
 * Wallpaper player, deliberately lean but 4K-safe: 24 MB of buffer (a 4K scene
 * at high bitrate drains anything smaller), no audio track, and no playback
 * optimisations meant for interactive video. A wallpaper never seeks and is
 * never scrubbed, so the default ~50 s buffer would be pure wasted RAM on a
 * 2 GB TV.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun buildWallpaperPlayer(
    context: android.content.Context,
    speed: Float,
    repeatAll: Boolean,
): androidx.media3.exoplayer.ExoPlayer {
    val renderers = androidx.media3.exoplayer.DefaultRenderersFactory(context)
        .setEnableDecoderFallback(true) // fall back to SW decoder on odd clips
    // Stream through a trust-all OkHttp client: Apple's sylvan.apple.com serves a
    // cert chain many TV trust stores can't validate ("Trust anchor not found"),
    // which fails the TLS handshake → the aerial never loads (black). Scoped to
    // the wallpaper player only; it fetches nothing but decorative public video.
    val http = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(trustAllHttpClient)
    val dataSource = androidx.media3.datasource.DefaultDataSource.Factory(context, http)
    val sourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSource)
    val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
        .setBufferDurationsMs(4_000, 10_000, 1_500, 2_500)
        .setTargetBufferBytes(24 * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()
    return androidx.media3.exoplayer.ExoPlayer.Builder(context)
        .setRenderersFactory(renderers)
        .setMediaSourceFactory(sourceFactory)
        .setLoadControl(loadControl)
        .build()
        .apply {
            repeatMode = if (repeatAll) androidx.media3.common.Player.REPEAT_MODE_ALL
            else androidx.media3.common.Player.REPEAT_MODE_ONE
            volume = 0f
            // Nothing to hear: never instantiate the audio renderer's decoder.
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, true)
                .build()
            videoScalingMode =
                androidx.media3.common.C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
            playWhenReady = true
            setPlaybackSpeed(speed)
        }
}

/**
 * Hands every hardware resource back to the foreground app. On a MediaTek TV the
 * hardware decoder is a single scarce resource: holding it while YouTube plays
 * is what makes the other app stutter.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun releaseWallpaperPlayer(player: androidx.media3.exoplayer.ExoPlayer?) {
    player ?: return
    runCatching { player.stop() }
    runCatching { player.clearMediaItems() }
    runCatching { player.release() }
}

/**
 * Live video wallpaper behind the launcher: ONE ExoPlayer on ONE SurfaceView.
 *
 * Two decoders (or a TextureView, which has to copy every 4K frame through the
 * GPU) is exactly what froze the TCL 55T66C, so there is a single hardware
 * player here and nothing else. Rotation therefore happens on that same player:
 * dim the running clip to 92 %, swap the MediaItem at the darkest point, and
 * reveal the next clip only once `onRenderedFirstFrame` says it is really on the
 * panel. The static gradient is at alpha 0 the whole time, so it can never flash
 * through a transition.
 *
 * A watchdog restarts playback after a decoder error (300 ms) or when the player
 * sits in BUFFERING / a frozen playhead for too long. Backgrounding only pauses
 * — the decoder keeps the last frame — and it is released only under critical
 * memory pressure.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun VideoWallpaper(
    uris: List<String>,
    speed: Float = 1f,
    loop: Boolean = true,
    coverBrush: Brush,
    restartKey: Int = 0,
    onError: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    // Stable identity: callers rebuild `listOf(...)` on every recomposition, and
    // a list used directly as an effect key would recreate the player each time.
    // Every session gets its own shuffle (fresh SecureRandom seed) and never
    // opens on the clip that was playing when the launcher was last closed.
    val prefs = remember {
        context.getSharedPreferences("wallpaper", android.content.Context.MODE_PRIVATE)
    }
    val playlist = remember(uris) {
        val base = uris.toList()
        if (base.size <= 1) base
        else {
            val rnd = java.security.SecureRandom()
            val shuffled = base.shuffled(rnd).toMutableList()
            if (shuffled[0] == prefs.getString("last_uri", null)) {
                val j = 1 + rnd.nextInt(shuffled.size - 1)
                val first = shuffled[0]
                shuffled[0] = shuffled[j]
                shuffled[j] = first
            }
            shuffled
        }
    }


    var player by remember { mutableStateOf<androidx.media3.exoplayer.ExoPlayer?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var firstFrame by remember { mutableStateOf(false) }
    // Bumped to rebuild the player after critical memory pressure.
    var epoch by remember { mutableIntStateOf(0) }
    // Critical pressure released the decoder: stay off until the next resume.
    var trimHold by remember { mutableStateOf(false) }
    var rotationTick by remember { mutableIntStateOf(0) }
    val coverAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
    val dim = remember { androidx.compose.animation.core.Animatable(0f) }

    // Remember what is on screen, so the next session can avoid it.
    LaunchedEffect(playlist, index) {
        if (playlist.size > 1) {
            prefs.edit().putString("last_uri", playlist[index.mod(playlist.size)]).apply()
        }
    }

    var resumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState == Lifecycle.State.RESUMED)
    }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            resumed = lifecycleOwner.lifecycle.currentState == Lifecycle.State.RESUMED
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    /** Clean restart on the SAME player — never a second decoder. */
    fun restartNow(p: androidx.media3.exoplayer.ExoPlayer) {
        if (playlist.isEmpty()) return
        val uri = playlist[index.mod(playlist.size)]
        firstFrame = false
        runCatching { p.stop() }
        runCatching { p.clearMediaItems() }
        runCatching {
            p.setMediaItem(androidx.media3.common.MediaItem.fromUri(uri))
            p.prepare()
            p.play()
        }
    }

    // The one and only player.
    DisposableEffect(playlist, restartKey, epoch, trimHold) {
        if (playlist.isEmpty() || trimHold) {
            onDispose { }
        } else {
            val p = buildWallpaperPlayer(context, speed, repeatAll = playlist.size > 1)
            p.addListener(object : androidx.media3.common.Player.Listener {
                override fun onRenderedFirstFrame() {
                    firstFrame = true
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    android.util.Log.w("LiteTV", "wallpaper error ${error.errorCodeName}; restarting")
                    // A dead MediaTek decoder never recovers on its own: rebuild
                    // playback on the same player once it has been released.
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                        { runCatching { restartNow(p) } },
                        WALLPAPER_RESTART_DELAY_MS,
                    )
                }
            })
            player = p
            firstFrame = false
            index = index.coerceIn(0, playlist.size - 1)
            runCatching {
                p.setMediaItem(androidx.media3.common.MediaItem.fromUri(playlist[index]))
                p.prepare()
                p.play()
            }
            onDispose {
                player = null
                releaseWallpaperPlayer(p)
            }
        }
    }

    // ON_PAUSE / ON_STOP: pause only. The last frame stays on the SurfaceView, so
    // Home (ON_RESUME) shows the video again with no decoder rebuild and no flash.
    LaunchedEffect(resumed, player, epoch, trimHold) {
        val p = player ?: return@LaunchedEffect
        if (resumed) runCatching { if (!p.isPlaying) p.play() }
        else runCatching { p.pause() }
    }

    // Critical pressure: the ONLY case in which the decoder is given back. It
    // comes back on the next ON_RESUME, when the launcher is visible again.
    LaunchedEffect(MemoryPressure.critical) {
        if (!MemoryPressure.critical) return@LaunchedEffect
        MemoryPressure.consume()
        trimHold = true
        firstFrame = false
        coverAlpha.snapTo(1f)
        dim.snapTo(0f)
    }
    // Only a real background → foreground transition brings the decoder back;
    // recreating it while the launcher is already visible would defeat the trim.
    var wasResumed by remember { mutableStateOf(resumed) }
    LaunchedEffect(resumed, trimHold) {
        if (resumed && !wasResumed && trimHold) {
            trimHold = false
            epoch++
        }
        wasResumed = resumed
    }

    // Anti-freeze watchdog: 4 s stuck in BUFFERING, or a playhead frozen for 3 s
    // while playing, means the decoder died — restart it cleanly, no user action.
    LaunchedEffect(resumed, player, playlist) {
        val p = player ?: return@LaunchedEffect
        if (!resumed) return@LaunchedEffect
        var lastPos = p.currentPosition
        var progressedAt = System.currentTimeMillis()
        var bufferingAt =
            if (p.playbackState == androidx.media3.common.Player.STATE_BUFFERING) progressedAt else 0L
        while (true) {
            delay(500)
            val now = System.currentTimeMillis()
            if (p.playbackState == androidx.media3.common.Player.STATE_BUFFERING) {
                if (bufferingAt == 0L) bufferingAt = now
                // A freshly prepared 4K clip may legitimately take a while to
                // fill its buffer; only a mid-playback stall counts as dead.
                val limit =
                    if (firstFrame) WALLPAPER_BUFFER_STALL_MS else WALLPAPER_READY_TIMEOUT_MS
                if (now - bufferingAt > limit) {
                    android.util.Log.w("LiteTV", "wallpaper stuck buffering; restarting")
                    restartNow(p)
                    bufferingAt = 0L
                    progressedAt = now
                    lastPos = 0
                    continue
                }
            } else {
                bufferingAt = 0L
            }
            val pos = runCatching { p.currentPosition }.getOrDefault(lastPos)
            if (pos != lastPos) {
                lastPos = pos
                progressedAt = now
            } else if (p.isPlaying && now - progressedAt > WALLPAPER_POSITION_STALL_MS) {
                android.util.Log.w("LiteTV", "wallpaper frozen at $pos; restarting")
                runCatching { p.seekToDefaultPosition() }
                runCatching { p.prepare() }
                runCatching { p.play() }
                progressedAt = now
            }
        }
    }

    // Rotation timer: every 4 minutes, only while the launcher is on screen.
    LaunchedEffect(rotationTick, resumed, loop, playlist) {
        if (!resumed || loop || playlist.size <= 1) return@LaunchedEffect
        delay(WALLPAPER_ROTATE_MS)
        rotationTick++
    }

    // The transition itself — same player, no second decoder, no gradient.
    LaunchedEffect(rotationTick) {
        if (rotationTick == 0) return@LaunchedEffect
        val p = player ?: return@LaunchedEffect
        if (playlist.size <= 1) return@LaunchedEffect
        // 1. dim the running clip (900 ms, cubic-bezier 0.4 / 0 / 0.2 / 1)
        dim.animateTo(
            targetValue = 0.92f,
            animationSpec = tween(WALLPAPER_DIM_IN_MS, easing = DimInEasing),
        )
        // 2. swap the media item at the darkest point, on the same player
        val next = (index + 1) % playlist.size
        index = next
        firstFrame = false
        runCatching {
            p.setMediaItem(androidx.media3.common.MediaItem.fromUri(playlist[next]))
            p.prepare()
            p.play()
        }
        // 3. the reveal is driven by onRenderedFirstFrame (effect below)
        var waited = 0L
        while (!firstFrame && waited < WALLPAPER_READY_TIMEOUT_MS) {
            delay(50)
            if (resumed) waited += 50 // a paused app cannot render: don't burn the budget
        }
        if (!firstFrame) {
            android.util.Log.w("LiteTV", "next clip never rendered: ${playlist[next]}")
            dim.animateTo(0f, tween(400))
            onError()
        }
    }

    // Reveal: only once the new clip really has a frame on the panel.
    LaunchedEffect(firstFrame) {
        if (!firstFrame) return@LaunchedEffect
        if (dim.value > 0.001f) {
            dim.animateTo(
                targetValue = 0f,
                animationSpec = tween(WALLPAPER_DIM_OUT_MS, easing = DimOutEasing),
            )
        }
        // The static gradient is only ever visible before the session's first frame.
        coverAlpha.animateTo(0f, tween(1_100))
    }

    // Stall watchdog for the very first frame (dead stream, no network at boot).
    LaunchedEffect(player, firstFrame, playlist) {
        if (player == null || firstFrame) return@LaunchedEffect
        delay(WALLPAPER_READY_TIMEOUT_MS)
        if (!firstFrame) {
            android.util.Log.w("LiteTV", "wallpaper stalled (no frame in 12s)")
            onError()
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (player != null) {
            androidx.compose.ui.viewinterop.AndroidView(
                modifier = Modifier.fillMaxSize(),
                // SurfaceView = the decoder writes straight to the panel buffer
                // (zero-copy). A TextureView would push every 4K frame through the
                // GPU and is what made the TCL stutter.
                factory = { ctx -> android.view.SurfaceView(ctx) },
                update = { view ->
                    runCatching { player?.setVideoSurfaceView(view) }
                },
            )
        }
        // Static gradient: opaque only until the first frame of the session.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = coverAlpha.value }
                .background(coverBrush)
        )
        // Rotation dim — the only layer between clips (never the gradient).
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { this.alpha = dim.value }
                .background(Color.Black)
        )
    }
}

/**
 * Sober startup screen: dark backdrop, plus the breathing couch logo on a cold
 * boot only. Coming back from an app ([showCouch] = false) must not flash the
 * logo — the home video just starts behind the icons.
 */
@Composable
private fun LoadingScreen(showCouch: Boolean = true) {
    Box(
        Modifier.fillMaxSize().background(Color(0xFF101216)),
        contentAlignment = Alignment.Center,
    ) {
        if (showCouch) {
            val transition = rememberInfiniteTransition(label = "load")
            val scale by transition.animateFloat(
                initialValue = 0.9f,
                targetValue = 1.06f,
                animationSpec = infiniteRepeatable(
                    tween(950, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                    androidx.compose.animation.core.RepeatMode.Reverse,
                ),
                label = "pulse",
            )
            Image(
                painter = androidx.compose.ui.res.painterResource(com.conreo.couchytv.R.drawable.ic_couch),
                contentDescription = null,
                modifier = Modifier
                    .size(88.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale },
            )
        }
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
