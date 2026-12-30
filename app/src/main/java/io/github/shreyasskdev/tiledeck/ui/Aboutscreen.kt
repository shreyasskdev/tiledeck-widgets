package io.github.shreyasskdev.tiledeck.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import io.github.shreyasskdev.tiledeck.R
import io.github.shreyasskdev.tiledeck.data.AttendancePrefs
import io.github.shreyasskdev.tiledeck.data.Developer
import io.github.shreyasskdev.tiledeck.data.DevelopersRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.VisibilityOff

private const val REPO_URL = "https://github.com/shreyasskdev/tiledeck-widgets"

private sealed interface DevState {
    data object Loading : DevState
    data object Failed : DevState
    data class Ready(val developers: List<Developer>) : DevState
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val college = remember { AttendancePrefs(context).getAccount()?.college }
    val version = remember { appVersionName(context).substringBefore('-') }
    // Some phones have no browser, which makes openUri throw.
    val open = { url: String -> runCatching { uriHandler.openUri(url) }; Unit }

    var devState by remember { mutableStateOf<DevState>(DevState.Loading) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var showSheet by remember { mutableStateOf(false) }

    LaunchedEffect(reloadKey) {
        // An older list is better than a spinner, or than an error when offline.
        val known = DevelopersRepository.cached?.let { DevState.Ready(it) }
        devState = known ?: DevState.Loading
        devState = DevelopersRepository.load(force = reloadKey > 0).fold(
            onSuccess = { DevState.Ready(it) },
            onFailure = { known ?: DevState.Failed },
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { ScreenHeader("About & privacy", onBack = onBack) },
    ) { innerPadding ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = PagePadding, top = 4.dp, end = PagePadding, bottom = 12.dp + navBarBottom),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { AboutHero() }

            item { GroupLabel("Made by") }
            item {
                DevelopersCard(
                    state = devState,
                    onClick = {
                        when (devState) {
                            is DevState.Ready -> showSheet = true
                            DevState.Failed -> reloadKey++
                            DevState.Loading -> Unit
                        }
                    },
                )
            }

            item { GroupLabel("App") }
            item {
                GroupedList(
                    rows = listOf(
                        {
                            GroupedRow(
                                position = GroupPosition.Top,
                                title = "What's new",
                                subtitle = "Release notes for version $version",
                                leading = { Icon(Icons.Outlined.NewReleases, null) },
                                onClick = { open("$REPO_URL/releases/tag/v$version") },
                            )
                        },
                        {
                            GroupedRow(
                                position = GroupPosition.Middle,
                                title = "Report a problem",
                                subtitle = "Something wrong, or your college doesn't work? Tell us on GitHub",
                                leading = { Icon(Icons.Outlined.BugReport, null) },
                                onClick = { open("$REPO_URL/issues") },
                            )
                        },
                        {
                            GroupedRow(
                                position = GroupPosition.Bottom,
                                title = "Source code",
                                subtitle = "Free and open source, GPL-3.0",
                                leading = { Icon(Icons.Outlined.Code, null) },
                                onClick = { open(REPO_URL) },
                            )
                        },
                    ),
                )
            }

            item { GroupLabel("Privacy") }
            item {
                GroupedList(
                    rows = listOf(
                        {
                            GroupedRow(
                                position = GroupPosition.Top,
                                title = "Kept on this phone",
                                subtitle = "Your login and latest results are encrypted here",
                                leading = { Icon(Icons.Outlined.Lock, null) },
                            )
                        },
                        {
                            GroupedRow(
                                position = GroupPosition.Middle,
                                title = "Login sent only to Etlab",
                                subtitle = "${college?.host ?: "Your college's Etlab"}, or api2.students.etlab.app as a backup",
                                leading = { Icon(Icons.Outlined.Cloud, null) },
                            )
                        },
                        {
                            GroupedRow(
                                position = GroupPosition.Bottom,
                                title = "No ads or tracking",
                                subtitle = "Besides Etlab, the app only contacts GitHub, for updates and the developers list",
                                leading = { Icon(Icons.Outlined.VisibilityOff, null) },
                            )
                        },
                    ),
                )
            }

            item {
                Text(
                    text = "TileDeck is unofficial. It isn't affiliated with Etlab, Etuwa Concepts or any college.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
        }
    }

    val ready = devState as? DevState.Ready
    if (showSheet && ready != null) {
        DevelopersSheet(
            developers = ready.developers,
            onDismiss = { showSheet = false },
        )
    }
}

// ───────────────────────────── Hero ─────────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AboutHero() {
    val context = LocalContext.current
    val versionName = remember { appVersionName(context) }
    val reduced = rememberReducedMotion()
    val scope = rememberCoroutineScope()

    // The icon shape only rotates: a slow endless spin, plus an extra spin kick on tap.
    val spin by rememberInfiniteTransition(label = "logoSpin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing), RepeatMode.Restart),
        label = "logoSpinAngle",
    )
    val kick = remember { Animatable(0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(160.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Rotating shape (the text is NOT inside this layer, so it stays upright).
            Surface(
                onClick = {
                    if (!reduced) {
                        scope.launch {
                            kick.animateTo(
                                kick.value + 360f,
                                spring<Float>(dampingRatio = 0.8f, stiffness = 15f),
                            )
                        }
                    }
                },
                shape = MaterialShapes.Cookie9Sided.toShape(),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = if (reduced) 0f else spin + kick.value },
            ) {}

            // The real app icon: the launcher's monochrome layer (the one Android uses for
            // themed icons), in the app's own colors.
            Icon(
                painter = painterResource(R.mipmap.ic_launcher_monochrome),
                contentDescription = "TileDeck logo",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(190.dp),
            )
        }

        Spacer(Modifier.height(20.dp))

        // App name: the ONLY animated text. Plays once. Every letter animates its own
        // weight, width, roundness, grade, slant and optical size, starting a little after
        // the letter before it, so the motion travels left to right like a wave.
        AnimatedFlexText(
            text = "TileDeck",
            targetWeight = 700,
            initialWeight = 100,
            targetRond = 0f,
            initialRond = 100f,
            targetGrad = 100f,
            initialGrad = -100f,
            targetWdth = 100f,
            initialWdth = 45f,
            targetSlnt = 0f,
            initialSlnt = -10f,
            targetOpsz = 40f,
            initialOpsz = 8f,
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
            startDelayMs = 500,
            letterGapMs = 110,
            timeScale = 1.8f,
        )

        Spacer(Modifier.height(10.dp))

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            StaticFlexText(
                text = "Version $versionName",
                weight = 600,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        Spacer(Modifier.height(12.dp))

        StaticFlexText(
            text = "Know before you skip.",
            weight = 550,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

// ─────────────────────────── Developers ───────────────────────────

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DevelopersCard(state: DevState, onClick: () -> Unit) {
    val shape = AppCardShape
    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    val onContainer = MaterialTheme.colorScheme.onSurface

    Surface(
        onClick = onClick,
        enabled = state !is DevState.Loading,
        shape = shape,
        color = container,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Grows when there are three or four pictures.
            Box(modifier = Modifier.widthIn(min = 96.dp).padding(end = 14.dp), contentAlignment = Alignment.CenterStart) {
                when (state) {
                    DevState.Loading -> LoadingIndicator(modifier = Modifier.size(44.dp))
                    DevState.Failed -> Text("⚠", style = MaterialTheme.typography.headlineMedium)
                    is DevState.Ready -> AvatarStack(state.developers.take(4), ringColor = container)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                StaticFlexText(
                    text = "Developers",
                    weight = 700,
                    style = MaterialTheme.typography.titleLarge,
                    color = onContainer,
                )
                when (state) {
                    DevState.Loading -> Text(
                        text = "Loading from GitHub…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onContainer.copy(alpha = 0.8f),
                    )
                    DevState.Failed -> Text(
                        text = "Couldn't load. Tap to retry.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = onContainer.copy(alpha = 0.8f),
                    )
                    is DevState.Ready -> {
                        val n = state.developers.size
                        val label = if (n == 1) "1 person built this" else "$n people built this"
                        StaticFlexText(
                            text = label,
                            weight = 650,
                            style = MaterialTheme.typography.bodyMedium,
                            color = onContainer.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            if (state is DevState.Ready) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = onContainer,
                )
            }
        }
    }
}

@Composable
private fun AvatarStack(developers: List<Developer>, ringColor: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) {
        developers.forEach { dev ->
            DeveloperAvatar(
                dev = dev,
                size = 44.dp,
                modifier = Modifier.border(2.dp, ringColor, CircleShape),
            )
        }
    }
}

@Composable
private fun DeveloperAvatar(dev: Developer, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = dev.name.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        AsyncImage(
            model = dev.avatarUrl,
            contentDescription = "${dev.name}'s profile picture",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevelopersSheet(developers: List<Developer>, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
                StaticFlexText(
                    text = "Developers",
                    weight = 700,
                    style = MaterialTheme.typography.headlineSmall,
                )
                StaticFlexText(
                    text = "Tap a profile to open it on GitHub",
                    weight = 450,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(developers, key = { _, dev -> dev.login }) { index, dev ->
                    DeveloperRow(
                        dev = dev,
                        position = groupPosition(index, developers.size),
                        onClick = { runCatching { uriHandler.openUri(dev.profileUrl) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun DeveloperRow(dev: Developer, position: GroupPosition, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = groupShape(position),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DeveloperAvatar(dev = dev, size = 56.dp)

            Column(modifier = Modifier.weight(1f)) {
                StaticFlexText(
                    text = dev.name,
                    weight = 600,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "@${dev.login}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(
                    text = "${dev.contributions} commits",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

private fun appVersionName(context: Context): String = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(0L),
        ).versionName
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }
}.getOrNull() ?: "1.0.0"

// ═════════════════════════════════════════════════════════════════════════════
//  Variable-font text animation (private to this file)
//
//  Each font axis gets its own animation:
//    wght weight · wdth width · ROND roundness · slnt slant · opsz optical size
//
//  AnimatedFlexText  plays ONCE: every axis has its own spring/tween, start delay and
//                    letter-by-letter stagger (words for long text)
//  StaticFlexText    fixed axis values, no animation (cheap)
//
//  Uses the variable TTF of Google Sans Flex.
// ═════════════════════════════════════════════════════════════════════════════

private data class AxisKey(
    val w: Int, val wd: Int, val ro: Int, val g: Int, val s: Int, val o: Int,
)

private fun axisKey(
    w: Float, wd: Float, ro: Float, g: Float, s: Float, o: Float,
    fine: Boolean = false,
): AxisKey {
    // Animated text snaps to small steps so the typeface cache gets hits.
    fun q(v: Float, step: Int): Int =
        if (fine) v.roundToInt() else (v / step).roundToInt() * step
    return AxisKey(
        w = q(w, 10).coerceIn(1, 1000),
        wd = q(wd, 2).coerceAtLeast(1),
        ro = q(ro, 5).coerceIn(0, 100),
        g = q(g, 5),
        s = q(s, 1),
        o = q(o, 2).coerceAtLeast(1),
    )
}

private val familyCache = HashMap<AxisKey, FontFamily>()

@OptIn(ExperimentalTextApi::class)
private fun familyFor(k: AxisKey): FontFamily {
    if (familyCache.size > 800) familyCache.clear()
    return familyCache.getOrPut(k) {
        FontFamily(
            Font(
                resId = R.font.google_sans_flex,
                weight = FontWeight(k.w),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(k.w),
                    FontVariation.width(k.wd.toFloat()),
                    FontVariation.opticalSizing(k.o.sp),
                    FontVariation.slant(k.s.toFloat().coerceIn(-90f, 90f)),
                    FontVariation.grade(k.g),
                    FontVariation.Setting("ROND", k.ro.toFloat()),
                ),
            )
        )
    }
}

private fun autoOpsz(style: TextStyle): Float =
    if (style.fontSize.isSp) style.fontSize.value else 16f

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Short text staggers per letter, long text per word. */
private fun unitMap(text: String): Pair<IntArray, Int> {
    if (text.length <= 18) return IntArray(text.length) { it } to text.length.coerceAtLeast(1)
    var u = 0
    val arr = IntArray(text.length)
    text.forEachIndexed { i, c ->
        arr[i] = u
        if (c == ' ') u++
    }
    return arr to (u + 1)
}

/** Static text with explicit axis values (no animation). */
@Composable
private fun StaticFlexText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    weight: Int = 400,
    rond: Float = 0f,
    grad: Float = 0f,
    wdth: Float = 100f,
    slnt: Float = 0f,
    opsz: Float = Float.NaN,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign = TextAlign.Unspecified,
) {
    val key = axisKey(
        weight.toFloat(), wdth, rond, grad, slnt,
        if (opsz.isNaN()) autoOpsz(style) else opsz,
        fine = true,
    )
    Text(
        text = text,
        modifier = modifier,
        color = color,
        style = style.copy(fontFamily = familyFor(key), fontWeight = FontWeight(key.w)),
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign,
    )
}

private const val IDX_WGHT = 0
private const val IDX_WDTH = 1
private const val IDX_ROND = 2
private const val IDX_GRAD = 3
private const val IDX_SLNT = 4
private const val IDX_OPSZ = 5

/**
 * One axis' motion curve. Either a damped spring ([zeta] > 0, can overshoot) or an
 * eased tween. [letterFactor] makes each axis ripple across the letters at its own pace.
 */
private class AxisSpec(
    val zeta: Float,
    val stiffness: Float,
    val tweenMs: Float,
    val baseDelayMs: Int,
    val letterFactor: Float,
) {
    /** Progress at [tMs] after this axis/letter starts: 0 before, ~1 after. */
    fun at(tMs: Float): Float {
        if (tMs <= 0f) return 0f
        return if (zeta > 0f) {
            val t = tMs / 1000f
            val w = sqrt(stiffness)
            val wd = w * sqrt(1f - zeta * zeta)
            val e = exp(-zeta * w * t)
            1f - e * (cos(wd * t) + (zeta * w / wd) * sin(wd * t))
        } else {
            FastOutSlowInEasing.transform((tMs / tweenMs).coerceIn(0f, 1f))
        }
    }

    fun settleMs(): Float =
        if (zeta > 0f) 4500f / (zeta * sqrt(stiffness)) else tweenMs
}

// ───────────────────────── Smooth-animation plumbing ─────────────────────────

/**
 * Builds the animated typefaces OFF the main thread and keeps them in our own cache.
 *
 * Why: Compose's own font cache only holds ~16 typefaces, so every animation frame (16 letters,
 * each with different axis values) used to create brand-new typefaces on the main thread.
 * That is what made the animation feel like 60fps while the rest of the UI ran at 120.
 */
private object FlexTypefaces {
    private const val MAX_ENTRIES = 2400
    private val lock = Any()
    private var fontFile: File? = null

    private val cache = object : LinkedHashMap<AxisKey, FontFamily>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<AxisKey, FontFamily>?): Boolean =
            size > MAX_ENTRIES
    }

    /** Copies the variable TTF out of res/font once, so typefaces can be built from a file. */
    private fun fontFile(context: Context): File? = synchronized(lock) {
        fontFile ?: runCatching {
            val out = File(context.cacheDir, "GoogleSansFlex_anim.ttf")
            if (!out.exists() || out.length() == 0L) {
                val tmp = File(context.cacheDir, "GoogleSansFlex_anim.ttf.tmp")
                context.resources.openRawResource(R.font.google_sans_flex).use { input ->
                    tmp.outputStream().use { input.copyTo(it) }
                }
                tmp.renameTo(out)
            }
            out
        }.getOrNull()?.also { fontFile = it }
    }

    fun prepare(context: Context) {
        fontFile(context)
    }

    fun get(context: Context, k: AxisKey): FontFamily {
        synchronized(lock) { cache[k] }?.let { return it }
        val built = build(context, k)          // built outside the lock
        synchronized(lock) { cache[k] = built }
        return built
    }

    private fun build(context: Context, k: AxisKey): FontFamily {
        val file = fontFile(context) ?: return familyFor(k)
        val typeface = runCatching {
            Typeface.Builder(file)
                .setFontVariationSettings(
                    "'wght' ${k.w}, 'wdth' ${k.wd}, 'opsz' ${k.o}, " +
                            "'slnt' ${k.s}, 'GRAD' ${k.g}, 'ROND' ${k.ro}"
                )
                .build()
        }.getOrNull() ?: return familyFor(k)
        return FontFamily(typeface)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Android's adaptive refresh rate drops idle animations to 60Hz unless the app asks for more.
 * While [active], ask for the highest refresh rate so the text animation runs at 120Hz.
 */
@Composable
private fun HighFrameRate(active: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, active) {
        if (!active) return@DisposableEffect onDispose { }

        val window = view.context.findActivity()?.window
        val oldPreferred = window?.attributes?.preferredRefreshRate ?: 0f

        if (Build.VERSION.SDK_INT >= 35) {
            view.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
        }
        val maxRate = view.display?.supportedModes?.maxOfOrNull { it.refreshRate }
        if (window != null && maxRate != null) {
            window.attributes = window.attributes.apply { preferredRefreshRate = maxRate }
        }

        onDispose {
            if (Build.VERSION.SDK_INT >= 35) {
                view.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
            }
            if (window != null) {
                window.attributes = window.attributes.apply { preferredRefreshRate = oldPreferred }
            }
        }
    }
}

/**
 * Plays once. EVERY LETTER gets its own delayed animation on EVERY axis: one shared
 * clock drives all of them, and each letter starts [letterGapMs] after the previous
 * one, with each axis rippling at its own speed (weight, width, roundness, grade,
 * slant, optical size). Replays only if [text] or [triggerKey] changes.
 *
 *  timeScale     3f = everything plays 3x slower
 *  axisGapMs     > 0: axes start one after another, this many ms apart
 *  startDelayMs  pause before anything starts
 *  letterGapMs   delay between one letter and the next (words for long text)
 *
 * Smoothness: typefaces for the next ~0.9s are built on a background thread while the
 * animation plays (see [FlexTypefaces]), and the screen is asked to run at its top refresh rate.
 */
@Composable
private fun AnimatedFlexText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    targetWeight: Int = 500,
    initialWeight: Int = 100,
    targetRond: Float = 100f,
    initialRond: Float = 0f,
    targetGrad: Float = 0f,
    initialGrad: Float = -50f,
    targetWdth: Float = 100f,
    initialWdth: Float = 80f,
    targetSlnt: Float = 0f,
    initialSlnt: Float = -8f,
    targetOpsz: Float = Float.NaN,
    initialOpsz: Float = Float.NaN,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    textAlign: TextAlign = TextAlign.Unspecified,
    triggerKey: Any? = null,
    timeScale: Float = 1f,
    axisGapMs: Int = 0,
    startDelayMs: Int = 0,
    letterGapMs: Int = 60,
) {
    val reduced = rememberReducedMotion()
    val appContext = LocalContext.current.applicationContext
    val ts = timeScale.coerceAtLeast(0.1f)
    val specs = remember(ts) {
        listOf(
            AxisSpec(0.42f, 70f / (ts * ts), 0f, 0, 1.0f),     // weight: bouncy
            AxisSpec(0.60f, 55f / (ts * ts), 0f, 90, 0.8f),    // width: softer
            AxisSpec(0.75f, 35f / (ts * ts), 0f, 180, 1.3f),   // roundness: silky
            AxisSpec(0f, 0f, 900f * ts, 120, 0.6f),            // grade: eased
            AxisSpec(0.30f, 110f / (ts * ts), 0f, 240, 1.6f),  // slant: wobbly
            AxisSpec(0f, 0f, 1100f * ts, 60, 0.5f),            // optical size: long ease
        )
    }
    val (unitOf, units) = remember(text) { unitMap(text) }

    fun axisDelay(i: Int): Float =
        (startDelayMs + if (axisGapMs > 0) i * axisGapMs else (specs[i].baseDelayMs * ts).toInt()).toFloat()

    val totalMs = remember(specs, units, startDelayMs, axisGapMs, letterGapMs) {
        specs.indices.maxOf { i ->
            axisDelay(i) + (units - 1) * letterGapMs * specs[i].letterFactor + specs[i].settleMs()
        } + 100f
    }

    val tOpsz = if (targetOpsz.isNaN()) autoOpsz(style) else targetOpsz
    val iOpsz = if (initialOpsz.isNaN()) (tOpsz * 0.4f).coerceAtLeast(6f) else initialOpsz

    /** Axis values of letter [index] at time [tMs] on the animation clock. */
    fun keyAt(tMs: Float, index: Int): AxisKey {
        val u = unitOf[index]
        fun p(i: Int): Float =
            if (reduced) 1f
            else specs[i].at(tMs - axisDelay(i) - u * letterGapMs * specs[i].letterFactor)
        return axisKey(
            w = mix(initialWeight.toFloat(), targetWeight.toFloat(), p(IDX_WGHT)),
            wd = mix(initialWdth, targetWdth, p(IDX_WDTH)),
            ro = mix(initialRond, targetRond, p(IDX_ROND)),
            g = mix(initialGrad, targetGrad, p(IDX_GRAD)),
            s = mix(initialSlnt, targetSlnt, p(IDX_SLNT)),
            o = mix(iOpsz, tOpsz, p(IDX_OPSZ)),
        )
    }

    val clock = remember { Animatable(0f) }
    LaunchedEffect(text, triggerKey, reduced, totalMs) {
        if (reduced) {
            clock.snapTo(totalMs)
            return@LaunchedEffect
        }
        clock.snapTo(0f)

        // Build typefaces ahead of the clock on a background thread, ~0.9s of animation ahead.
        val lookAheadMs = 900f
        val firstWindowReady = CompletableDeferred<Unit>()
        val prewarm = launch(Dispatchers.Default) {
            FlexTypefaces.prepare(appContext)
            var t = 0f
            while (t <= totalMs) {
                if (t >= lookAheadMs) firstWindowReady.complete(Unit)
                while (t > clock.value + lookAheadMs) delay(16)
                for (index in text.indices) FlexTypefaces.get(appContext, keyAt(t, index))
                t += 8f
            }
            firstWindowReady.complete(Unit)
        }
        // Start once the first window is ready (or after 2.5s at most, building keeps going).
        withTimeoutOrNull(2500) { firstWindowReady.await() }

        clock.animateTo(totalMs, tween(totalMs.toInt(), easing = LinearEasing))
        prewarm.cancel()
    }
    val now = clock.value

    HighFrameRate(active = !reduced && now < totalMs)

    val annotated = buildAnnotatedString {
        text.forEachIndexed { index, ch ->
            val family = FlexTypefaces.get(appContext, keyAt(now, index))
            withStyle(
                SpanStyle(
                    fontFamily = family,
                    fontWeight = FontWeight.Normal,
                    fontSynthesis = FontSynthesis.None,
                )
            ) {
                append(ch)
            }
        }
    }

    Text(
        text = annotated,
        modifier = modifier,
        color = color,
        style = style,
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign,
    )
}