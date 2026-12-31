package me.gcworld.keymanager

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                OutlineApp(store, this)
            }
        }
    }
}

private enum class Screen { LOCK, SETUP_OUTLINE, SUMMARY, HOME, SETTINGS }

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun OutlineApp(store: Store, activity: FragmentActivity) {
    val scope = rememberCoroutineScope()

    fun firstScreen(): Screen =
        if (!store.outlineConfigured && !store.skipOutline) Screen.SETUP_OUTLINE
        else Screen.SUMMARY

    var screen by remember {
        mutableStateOf(
            if (store.lockEnabled && canUseDeviceLock(activity)) Screen.LOCK
            else firstScreen()
        )
    }
    // Fixed Outline green palette throughout; plain background on Home.
    val palette = OutlinePalette
    // Where setup screens return to (first-run flow vs Settings edit).
    var setupReturn by remember { mutableStateOf<Screen?>(null) }

    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var homeSignal by remember { mutableStateOf(0) }

    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(3500)
            notice = null
        }
    }
    fun notify(msg: String) { notice = msg }

    // ---- Outline list state ----
    var outlineKeys by remember { mutableStateOf<List<OutlineKey>?>(null) }
    var outlineError by remember { mutableStateOf<String?>(null) }
    var outlineLoading by remember { mutableStateOf(false) }
    var outlineDetail by remember { mutableStateOf<OutlineKey?>(null) }
    var creatingOutline by remember { mutableStateOf(false) }

    fun loadOutline(silent: Boolean = false) {
        if (!store.outlineConfigured) return
        outlineLoading = true
        scope.launch {
            try {
                val keys = withContext(Dispatchers.IO) {
                    OutlineApi(store.outlineUrl, store.outlineFingerprint).listKeys()
                }
                outlineKeys = store.applyUsageFallback(keys)
                outlineError = null
            } catch (e: Exception) {
                // Auto-refresh failures stay quiet when we already have a list.
                if (!silent || outlineKeys == null) {
                    outlineError = e.message ?: "Outline list ဖတ်မရပါ"
                }
            } finally {
                outlineLoading = false
            }
        }
    }

    // Keep Active/Inactive status fresh: auto-refresh every 60s while the
    // Home/Keys list is visible (not in detail/create/settings/lock).
    LaunchedEffect(screen, outlineDetail, creatingOutline) {
        val listVisible = (screen == Screen.SUMMARY || screen == Screen.HOME) &&
            outlineDetail == null && !creatingOutline
        if (listVisible && store.outlineConfigured) {
            while (true) {
                delay(60_000)
                loadOutline(silent = true)
            }
        }
    }

    LaunchedEffect(screen) {
        if (screen == Screen.SUMMARY || screen == Screen.HOME) {
            if (outlineKeys == null) loadOutline()
        }
    }

    fun promptUnlock() {
        showBiometricPrompt(activity) { screen = firstScreen() }
    }
    LaunchedEffect(Unit) {
        if (screen == Screen.LOCK) promptUnlock()
    }

    BackHandler(
        enabled = screen == Screen.SETTINGS || screen == Screen.HOME ||
            outlineDetail != null || creatingOutline
    ) {
        when {
            creatingOutline -> creatingOutline = false
            outlineDetail != null -> outlineDetail = null
            screen == Screen.SETTINGS -> screen = Screen.SUMMARY
            screen == Screen.HOME -> screen = Screen.SUMMARY
        }
    }

    Box(Modifier.fillMaxSize()) {
        LiquidBackground(palette, plain = screen == Screen.SUMMARY)
        Column(Modifier.fillMaxSize()) {
            // Header (hidden on lock screen)
            if (screen != Screen.LOCK) {
                Header(
                    palette = palette,
                    showActions = (screen == Screen.SUMMARY || screen == Screen.HOME) &&
                        outlineDetail == null && !creatingOutline,
                    searchOpen = searchOpen && screen == Screen.HOME,
                    onSettings = { screen = Screen.SETTINGS },
                    onRefresh = { loadOutline() },
                    onSearch = {
                        if (screen == Screen.SUMMARY) {
                            screen = Screen.HOME
                            searchOpen = true
                        } else {
                            searchOpen = !searchOpen
                            if (!searchOpen) searchQuery = ""
                        }
                    }
                )
            }

            AnimatedContent(
                targetState = screen,
                transitionSpec = {
                    val ease = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1f)
                    (fadeIn(tween(320, easing = ease)) +
                        slideInHorizontally(tween(320, easing = ease)) { it / 8 })
                        .togetherWith(
                            fadeOut(tween(220, easing = ease)) +
                                slideOutHorizontally(tween(320, easing = ease)) { -it / 12 }
                        )
                },
                label = "screen",
                modifier = Modifier.weight(1f)
            ) { current ->
                when (current) {
                    Screen.LOCK -> LockScreen(palette) { promptUnlock() }

                    Screen.SETUP_OUTLINE -> SetupOutlineScreen(
                        palette = OutlinePalette,
                        initialUrl = store.outlineUrl,
                        initialFingerprint = store.outlineFingerprint,
                        onSave = { url, fp ->
                            store.outlineUrl = url
                            store.outlineFingerprint = fp
                            store.skipOutline = false
                            outlineKeys = null
                            notify("Outline server သိမ်းပြီးပါပြီ ✓")
                            screen = setupReturn ?: firstScreen()
                            setupReturn = null
                            loadOutline()
                        },
                        onSkip = if (setupReturn == null) {
                            {
                                store.skipOutline = true
                                screen = firstScreen()
                            }
                        } else null,
                        onBack = if (setupReturn != null) {
                            {
                                screen = setupReturn ?: Screen.SUMMARY
                                setupReturn = null
                            }
                        } else null
                    )

                    Screen.SETTINGS -> SettingsScreen(
                        palette = palette,
                        store = store,
                        onBack = { screen = Screen.SUMMARY },
                        onEditOutline = {
                            setupReturn = Screen.SETTINGS
                            screen = Screen.SETUP_OUTLINE
                        },
                        notify = { notify(it) }
                    )

                    Screen.SUMMARY -> SummaryContent(
                        store = store,
                        palette = palette,
                        outlineKeys = outlineKeys,
                        outlineError = outlineError,
                        outlineLoading = outlineLoading,
                        onOpenKeys = {
                            searchQuery = ""
                            screen = Screen.HOME
                        },
                        onOpenOutline = {
                            outlineDetail = it
                            screen = Screen.HOME
                        },
                        onRetry = { loadOutline() }
                    )

                    Screen.HOME -> HomeContent(
                        store = store,
                        palette = palette,
                        searchOpen = searchOpen,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        onCloseSearch = {
                            searchOpen = false
                            searchQuery = ""
                        },
                        homeSignal = homeSignal,
                        outlineKeys = outlineKeys,
                        outlineError = outlineError,
                        outlineLoading = outlineLoading,
                        outlineDetail = outlineDetail,
                        creatingOutline = creatingOutline,
                        onOutlineDetail = { outlineDetail = it },
                        onCreateOutline = { creatingOutline = true },
                        onCloseOutlineSub = {
                            outlineDetail = null
                            creatingOutline = false
                        },
                        onOutlineChanged = {
                            outlineDetail = null
                            creatingOutline = false
                            loadOutline()
                        },
                        onRetryOutline = { loadOutline() },
                        onSetupOutline = {
                            setupReturn = Screen.HOME
                            screen = Screen.SETUP_OUTLINE
                        },
                        notify = { notify(it) }
                    )
                }
            }
        }

        val showNav = screen == Screen.SUMMARY || screen == Screen.SETTINGS ||
            (screen == Screen.HOME && outlineDetail == null && !creatingOutline)
        if (showNav) {
            FloatingNav(
                palette = palette,
                homeActive = screen == Screen.SUMMARY,
                onOutline = {
                    searchQuery = ""
                    screen = Screen.HOME
                },
                onCreate = {
                    screen = Screen.HOME
                    creatingOutline = true
                },
                onHome = {
                    searchOpen = false
                    searchQuery = ""
                    screen = Screen.SUMMARY
                    loadOutline()
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            )
        }

        // Notice banner
        notice?.let { msg ->
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 18.dp, vertical = 84.dp)
                    .glass(palette, RoundedCornerShape(999.dp), strong = true)
                    .padding(horizontal = 18.dp, vertical = 13.dp)
            ) {
                Text(msg, color = palette.text, fontSize = 14.sp)
            }
        }
    }
}

/** GC logo shape in solid green on a very dark green tile. */
@Composable
private fun GcLogo() {
    Box(
        Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(Color(0xFF02120D))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(17.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(42.dp)) {
            val green = Color(0xFF2FBF9B)
            val outerStroke = size.minDimension * 0.102f
            val outerInset = size.minDimension * 0.145f
            drawArc(
                color = green,
                startAngle = 31f,
                sweepAngle = 298f,
                useCenter = false,
                topLeft = Offset(outerInset, outerInset),
                size = Size(size.width - outerInset * 2, size.height - outerInset * 2),
                style = Stroke(width = outerStroke, cap = StrokeCap.Round)
            )
            val innerStroke = size.minDimension * 0.065f
            val innerInset = size.minDimension * 0.30f
            drawArc(
                color = green,
                startAngle = -45f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(innerInset, innerInset),
                size = Size(size.width - innerInset * 2, size.height - innerInset * 2),
                style = Stroke(width = innerStroke, cap = StrokeCap.Round)
            )
            drawLine(
                color = green,
                start = Offset(center.x, size.height * 0.315f),
                end = Offset(center.x, size.height * 0.47f),
                strokeWidth = innerStroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun Header(
    palette: Palette,
    showActions: Boolean,
    searchOpen: Boolean,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    onRefresh: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GcLogo()
        Spacer(Modifier.width(12.dp))
        Text(
            "Key Manager",
            color = palette.text,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f)
        )
        if (showActions) {
            HeaderSearchButton(palette, searchOpen, onSearch)
            Spacer(Modifier.width(9.dp))
            HeaderRefreshButton(palette, onRefresh)
            Spacer(Modifier.width(9.dp))
            HeaderIconButton("⚙", palette, onSettings)
        }
    }
}

@Composable
private fun HeaderIconButton(glyph: String, palette: Palette, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.94f else 1f, tween(130), label = "headerFeedback"
    )
    Box(
        Modifier
            .size(44.dp)
            .scale(scale)
            .glass(palette, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = palette.accent)
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(glyph, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}


@Composable
private fun HeaderRefreshButton(palette: Palette, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.94f else 1f, tween(130), label = "refreshFeedback"
    )
    Box(
        Modifier
            .size(44.dp)
            .scale(scale)
            .glass(palette, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = palette.accent)
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(21.dp)) {
            val stroke = 2.dp.toPx()
            drawArc(
                color = Color.White,
                startAngle = -38f,
                sweepAngle = 292f,
                useCenter = false,
                topLeft = Offset(size.width * 0.16f, size.height * 0.16f),
                size = Size(size.width * 0.68f, size.height * 0.68f),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawLine(
                Color.White,
                start = Offset(size.width * 0.84f, size.height * 0.12f),
                end = Offset(size.width * 0.84f, size.height * 0.36f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                Color.White,
                start = Offset(size.width * 0.84f, size.height * 0.36f),
                end = Offset(size.width * 0.62f, size.height * 0.36f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun HeaderSearchButton(palette: Palette, active: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.94f else 1f, tween(130), label = "searchFeedback"
    )
    Box(
        Modifier
            .size(44.dp)
            .scale(scale)
            .glass(palette, CircleShape, strong = active)
            .then(
                if (active) Modifier.background(
                    Brush.linearGradient(
                        listOf(
                            palette.accent.copy(alpha = 0.42f),
                            palette.accent2.copy(alpha = 0.34f)
                        )
                    ),
                    CircleShape
                ) else Modifier
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = palette.accent)
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(21.dp)) {
            val stroke = 2.4.dp.toPx()
            drawCircle(
                color = Color.White,
                radius = size.minDimension * 0.30f,
                center = Offset(size.width * 0.42f, size.height * 0.42f),
                style = Stroke(width = stroke)
            )
            drawLine(
                color = Color.White,
                start = Offset(size.width * 0.64f, size.height * 0.64f),
                end = Offset(size.width * 0.88f, size.height * 0.88f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun HomeContent(
    store: Store,
    palette: Palette,
    searchOpen: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    homeSignal: Int,
    outlineKeys: List<OutlineKey>?,
    outlineError: String?,
    outlineLoading: Boolean,
    outlineDetail: OutlineKey?,
    creatingOutline: Boolean,
    onOutlineDetail: (OutlineKey) -> Unit,
    onCreateOutline: () -> Unit,
    onCloseOutlineSub: () -> Unit,
    onOutlineChanged: () -> Unit,
    onRetryOutline: () -> Unit,
    onSetupOutline: () -> Unit,
    notify: (String) -> Unit
) {
    // Detail / create screens replace the list with a slide transition.
    val subScreen: String = when {
        creatingOutline -> "createOutline"
        outlineDetail != null -> "outlineDetail"
        else -> "list"
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = subScreen,
                transitionSpec = {
                    val forward = targetState != "list"
                    val dir = if (forward) 1 else -1
                    val ease = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1f)
                    (fadeIn(tween(320, easing = ease)) +
                        slideInHorizontally(tween(320, easing = ease)) { dir * it / 8 })
                        .togetherWith(
                            fadeOut(tween(220, easing = ease)) +
                                slideOutHorizontally(tween(320, easing = ease)) { -dir * it / 12 }
                        )
                },
                label = "subScreen",
                modifier = Modifier.weight(1f)
            ) { sub ->
                when (sub) {
                    "createOutline" -> CreateOutlineScreen(
                        palette, store,
                        onBack = onCloseOutlineSub,
                        onCreated = onOutlineChanged,
                        notify = notify
                    )
                    "outlineDetail" -> outlineDetail?.let { key ->
                        OutlineDetailScreen(
                            key, palette, store,
                            onBack = onCloseOutlineSub,
                            onChanged = onOutlineChanged,
                            notify = notify
                        )
                    }
                    else -> OutlineList(
                        store, palette, outlineKeys, outlineError, outlineLoading,
                        searchOpen, searchQuery, onSearchQueryChange,
                        onCloseSearch, homeSignal,
                        onDetail = onOutlineDetail,
                        onCreate = onCreateOutline,
                        onRetry = onRetryOutline,
                        onSetup = onSetupOutline
                    )
                }
            }
        }
    }
}

/**
 * Floating frosted bottom navigation: Home · + · Outline.
 * A simple frosted-glass capsule slides smoothly under the selected item.
 * One nav instance lives at app level so it slides across screen changes.
 */
@Composable
private fun FloatingNav(
    palette: Palette,
    homeActive: Boolean,
    onOutline: () -> Unit,
    onCreate: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // Slot indices: 0 Home, 1 Outline (create orb sits in the center).
    var selected by remember {
        mutableStateOf(if (homeActive) 0 else 1)
    }
    LaunchedEffect(homeActive) {
        selected = if (homeActive) 0 else 1
    }
    val dropX = remember { Animatable(0f) }
    var placed by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(62.dp)
            .shadow(
                26.dp, RoundedCornerShape(27.dp),
                ambientColor = Color.Black.copy(alpha = 0.5f),
                spotColor = palette.glow.copy(alpha = 0.5f)
            )
            .clip(RoundedCornerShape(27.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        palette.bgTop.copy(alpha = 0.97f),
                        palette.bgBottom.copy(alpha = 0.98f)
                    ),
                    start = Offset.Zero,
                    end = Offset(700f, 300f)
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = 0.60f),
                        Color.White.copy(alpha = 0.26f),
                        palette.accent.copy(alpha = 0.40f)
                    )
                ),
                RoundedCornerShape(27.dp)
            )
            .padding(horizontal = 7.dp, vertical = 4.dp)
    ) {
        val itemWidth = (maxWidth - 54.dp) / 2
        fun centerFor(slot: Int): Float = with(density) {
            val iw = itemWidth.toPx()
            val orb = 54.dp.toPx()
            when (slot) {
                0 -> iw / 2
                else -> iw + orb + iw / 2
            }
        }
        LaunchedEffect(selected, maxWidth) {
            val target = centerFor(selected)
            if (!placed) {
                dropX.snapTo(target)
                placed = true
            } else if (abs(dropX.value - target) > 1f) {
                dropX.animateTo(
                    target,
                    tween(420, easing = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1f))
                )
            }
        }

        // Simple sliding frosted-glass capsule.
        Box(
            Modifier
                .offset(
                    x = with(density) { (dropX.value - (itemWidth - 6.dp).toPx() / 2).toDp() },
                    y = 4.dp
                )
                .width(itemWidth - 6.dp)
                .height(46.dp)
                .shadow(
                    12.dp, RoundedCornerShape(23.dp),
                    ambientColor = Color.Black.copy(alpha = 0.22f),
                    spotColor = palette.glow.copy(alpha = 0.35f)
                )
                .clip(RoundedCornerShape(23.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.36f),
                            Color.White.copy(alpha = 0.16f),
                            palette.accent.copy(alpha = 0.18f)
                        ),
                        start = Offset.Zero,
                        end = Offset(300f, 300f)
                    )
                )
                .border(
                    1.dp,
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.55f),
                            Color.White.copy(alpha = 0.18f)
                        )
                    ),
                    RoundedCornerShape(23.dp)
                )
        )

        Row(
            Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(NavIcon.HOME, "Home", selected == 0, palette, Modifier.width(itemWidth)) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                selected = 0
                onHome()
            }
            val interaction = remember { MutableInteractionSource() }
            val orbPressed by interaction.collectIsPressedAsState()
            val orbScale by animateFloatAsState(
                if (orbPressed) 0.93f else 1f, tween(130), label = "orbFeedback"
            )
            Box(
                Modifier
                    .width(54.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .scale(orbScale)
                        .shadow(
                            18.dp,
                            CircleShape,
                            ambientColor = Color.Black.copy(alpha = 0.3f),
                            spotColor = palette.glow.copy(alpha = 0.55f)
                        )
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(palette.accent, palette.button, palette.accent2)
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                        .clickable(
                            interactionSource = interaction,
                            indication = ripple(color = Color.White)
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onCreate()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Light)
                }
            }
            NavItem(NavIcon.OUTLINE, "Outline", selected == 1, palette, Modifier.width(itemWidth)) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                selected = 1
                onOutline()
            }
        }
    }
}

private enum class NavIcon { HOME, OUTLINE }

@Composable
private fun NavItem(
    icon: NavIcon,
    label: String,
    active: Boolean,
    palette: Palette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.93f else 1f, tween(130), label = "navFeedback"
    )
    val color = if (active) Color.White else palette.muted.copy(alpha = 0.82f)
    Column(
        modifier
            .scale(scale)
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = palette.accent)
            ) { onClick() }
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.size(21.dp)) {
            val stroke = 2.dp.toPx()
            when (icon) {
                NavIcon.HOME -> {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width * 0.16f, size.height * 0.48f)
                        lineTo(size.width * 0.50f, size.height * 0.16f)
                        lineTo(size.width * 0.84f, size.height * 0.48f)
                        moveTo(size.width * 0.27f, size.height * 0.42f)
                        lineTo(size.width * 0.27f, size.height * 0.84f)
                        lineTo(size.width * 0.73f, size.height * 0.84f)
                        lineTo(size.width * 0.73f, size.height * 0.42f)
                    }
                    drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
                }
                NavIcon.OUTLINE -> {
                    drawCircle(
                        color,
                        radius = size.minDimension * 0.34f,
                        center = center,
                        style = Stroke(width = stroke)
                    )
                    drawCircle(color, radius = size.minDimension * 0.10f, center = center)
                }
            }
        }
        Text(
            label,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

private data class ExpiringItem(
    val name: String,
    val detail: String,
    val daysLeft: Int,
    val outlineKey: OutlineKey
)

@Composable
private fun SummaryContent(
    store: Store,
    palette: Palette,
    outlineKeys: List<OutlineKey>?,
    outlineError: String?,
    outlineLoading: Boolean,
    onOpenKeys: () -> Unit,
    onOpenOutline: (OutlineKey) -> Unit,
    onRetry: () -> Unit
) {
    val outline = outlineKeys.orEmpty()
    val outlineUsed = outline.sumOf { it.usedBytes }
    val activeKeys = outline.count { key ->
        val expiry = store.expiryNote(key.id)
        expiry == null || Util.daysLeft(expiry) >= 0
    }
    val expiring = buildList {
        outline.forEach { key ->
            val expiry = store.expiryNote(key.id)
            if (expiry != null) {
                val days = Util.daysLeft(expiry)
                if (days in 0..7) {
                    add(
                        ExpiringItem(
                            name = key.name,
                            detail = "Outline · ${Util.usedLimitText(key.usedBytes, key.limitBytes)}",
                            daysLeft = days,
                            outlineKey = key
                        )
                    )
                }
            }
        }
    }.sortedBy { it.daysLeft }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Column {
            Text(
                "SUMMARY HOME",
                color = palette.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                "Overview",
                color = palette.text,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                "Your Outline server at a glance",
                color = palette.muted,
                fontSize = 13.sp
            )
        }

        if (outlineLoading && outlineKeys == null) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(color = palette.accent)
            }
        }
        if (outlineError != null && outlineKeys == null) {
            ErrorBox("Outline: $outlineError", palette, onRetry)
        }
        if (!store.outlineConfigured) {
            InfoText(
                "Outline server မချိတ်ရသေးပါ။ Outline tab မှာ ချိတ်ပြီးရင် ဒီမှာ အချက်အလက်တွေ ပေါ်မယ်။",
                palette
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryStatCard(
                label = "TOTAL KEYS",
                value = outline.size.toString(),
                subtitle = "Access keys on this server",
                palette = palette,
                modifier = Modifier.weight(1f)
            )
            SummaryStatCard(
                label = "TOTAL DATA USED",
                value = Util.formatBytes(outlineUsed),
                subtitle = "All keys combined",
                palette = palette,
                modifier = Modifier.weight(1f)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryStatCard(
                label = "ACTIVE KEYS",
                value = activeKeys.toString(),
                subtitle = "Not past their expiry note",
                palette = palette,
                modifier = Modifier.weight(1f)
            )
            SummaryStatCard(
                label = "EXPIRING SOON",
                value = expiring.size.toString(),
                subtitle = "Within the next 7 days",
                palette = palette,
                valueColor = Color(0xFFFBBF24),
                modifier = Modifier.weight(1f)
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .glass(palette, RoundedCornerShape(24.dp), strong = true)
                .padding(15.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "သက်တမ်းကုန်ခါနီး key",
                    color = palette.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${expiring.size} ခု",
                    color = Color(0xFFFDE68A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .glass(palette, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
            if (expiring.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "၇ ရက်အတွင်း သက်တမ်းကုန်ခါနီး key မရှိပါ။",
                    color = palette.muted,
                    fontSize = 13.sp
                )
            } else {
                expiring.take(5).forEach { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenOutline(item.outlineKey) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.30f),
                                            palette.accent.copy(alpha = 0.24f)
                                        )
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.36f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                Util.initialOf(item.name),
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.name, color = palette.text, fontWeight = FontWeight.Bold)
                            Text(item.detail, color = palette.muted, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                if (item.daysLeft == 0) "ဒီနေ့" else "${item.daysLeft} ရက်",
                                color = Color(0xFFFDE68A),
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text("ကျန်", color = palette.muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        SummaryServiceCard(
            title = "Outline",
            value = "${outline.size} keys",
            subtitle = "${Util.formatBytes(outlineUsed)} used",
            titleColor = Color(0xFF2EE6A8),
            palette = palette,
            modifier = Modifier.fillMaxWidth()
        ) { onOpenKeys() }
        Spacer(Modifier.height(88.dp))
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    subtitle: String,
    palette: Palette,
    modifier: Modifier = Modifier,
    valueColor: Color = Color.White
) {
    Column(
        modifier
            .height(110.dp)
            .glass(palette, RoundedCornerShape(25.dp), strong = true)
            .padding(horizontal = 15.dp, vertical = 15.dp)
    ) {
        Text(label, color = palette.muted, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        Text(value, color = valueColor, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, color = palette.muted, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun SummaryServiceCard(
    title: String,
    value: String,
    subtitle: String,
    titleColor: Color,
    palette: Palette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .glass(palette, RoundedCornerShape(22.dp), strong = true)
            .clickable { onClick() }
            .padding(13.dp)
    ) {
        Text(title, color = titleColor, fontWeight = FontWeight.ExtraBold)
        Text(value, color = palette.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, color = palette.muted, fontSize = 12.sp)
    }
}

@Composable
private fun ListHead(eyebrow: String, palette: Palette) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                eyebrow,
                color = palette.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                "Keys",
                color = palette.text,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Row(
            Modifier
                .glass(palette, RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
            Spacer(Modifier.width(6.dp))
            Text("Online", color = palette.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun OutlineList(
    store: Store,
    palette: Palette,
    keys: List<OutlineKey>?,
    error: String?,
    loading: Boolean,
    searchOpen: Boolean,
    search: String,
    onSearchChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    homeSignal: Int,
    onDetail: (OutlineKey) -> Unit,
    onCreate: () -> Unit,
    onRetry: () -> Unit,
    onSetup: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(homeSignal) {
        if (homeSignal > 0) listState.animateScrollToItem(0)
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!store.outlineConfigured) {
            InfoText("Outline server မချိတ်ရသေးပါ။ ချိတ်ပြီးရင် key list ဒီမှာ ပေါ်မယ်။", palette)
            PressButton("Outline ချိတ်မယ် (Set up)", palette, Modifier.fillMaxWidth()) { onSetup() }
            return@Column
        }
        ListHead("OUTLINE", palette)
        if (searchOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Field(
                    "Key နာမည် ရှာမယ်",
                    search,
                    palette,
                    Modifier.weight(1f)
                ) { onSearchChange(it) }
                HeaderIconButton("×", palette, onCloseSearch)
            }
        }
        when {
            loading && keys == null -> Row(
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(color = palette.accent)
            }
            error != null && keys == null -> ErrorBox(error, palette, onRetry)
            keys.isNullOrEmpty() -> InfoText(
                "Key တစ်ခုမှ မရှိသေးပါ။ အောက်က + ခလုတ်နဲ့ အသစ်ထုတ်ပါ။", palette
            )
            else -> {
                if (error != null) ErrorBox(error, palette, onRetry)
                val filtered = keys.filter {
                    search.isBlank() || it.name.contains(search.trim(), ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    InfoText("\"$search\" နဲ့ ကိုက်တာ မတွေ့ပါ။", palette)
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    items(filtered, key = { it.id }) { key ->
                        val expiry = store.expiryNote(key.id)
                        KeyRow(
                            name = key.name,
                            subtitle = Util.usedLimitText(key.usedBytes, key.limitBytes) +
                                (key.peakDevices?.takeIf { it > 0 }
                                    ?.let { " · Peak $it device" } ?: ""),
                            usedBytes = key.usedBytes,
                            limitBytes = key.limitBytes,
                            daysLeft = expiry?.let { Util.daysLeft(it) },
                            palette = palette,
                            statusText = if (key.activityKnown)
                                Util.statusText(key.lastSeenMillis) else null,
                            isActive = Util.isActive(key.lastSeenMillis)
                        ) { onDetail(key) }
                    }
                    item { Spacer(Modifier.height(88.dp)) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Biometric / device-credential lock
// ---------------------------------------------------------------------------

private fun canUseDeviceLock(activity: FragmentActivity): Boolean {
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL
    return BiometricManager.from(activity).canAuthenticate(authenticators) ==
        BiometricManager.BIOMETRIC_SUCCESS
}

private fun showBiometricPrompt(activity: FragmentActivity, onSuccess: () -> Unit) {
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }
            // On error/cancel the lock screen stays; user taps Unlock to retry.
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Key Manager")
        .setSubtitle("လက်ဗွေ ဒါမှမဟုတ် ဖုန်း PIN နဲ့ ဖွင့်ပါ")
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        .setConfirmationRequired(false)
        .build()
    prompt.authenticate(info)
}
