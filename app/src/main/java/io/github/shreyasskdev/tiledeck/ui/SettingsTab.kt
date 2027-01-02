@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.shreyasskdev.tiledeck.ui

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.shreyasskdev.tiledeck.data.NoticePrefs
import io.github.shreyasskdev.tiledeck.work.canNotify
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.outlined.Share
import android.content.Intent
import android.content.Context
import io.github.shreyasskdev.tiledeck.ui.theme.hasWallpaperColors
import androidx.compose.material3.Switch
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import kotlin.math.roundToInt
import io.github.shreyasskdev.tiledeck.ui.theme.ThemeMode
import io.github.shreyasskdev.tiledeck.data.Cutoffs
import androidx.compose.material3.rememberRangeSliderState
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.shreyasskdev.tiledeck.BuildConfig
import io.github.shreyasskdev.tiledeck.data.College
import io.github.shreyasskdev.tiledeck.data.UpdateStatus
import io.github.shreyasskdev.tiledeck.ui.theme.FlexText
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Widgets

private val PASSWORD_SHAPES = listOf(
    MaterialShapes.Cookie4Sided,
    MaterialShapes.Sunny,
    MaterialShapes.Clover4Leaf,
    MaterialShapes.Gem,
    MaterialShapes.Cookie9Sided,
)

private val REFRESH_OPTIONS = listOf(
    60L to "1h",
    120L to "2h",
    240L to "4h",
    720L to "12h",
    1440L to "24h",
)

private const val DEFAULT_REFRESH_MINUTES = 60L

private const val CUTOFF_MIN = 50f
private const val CUTOFF_MAX = 99f

@Composable
internal fun SettingsTab(
    signInCard: @Composable () -> Unit,
    displayName: String,
    onDisplayNameChange: (String) -> Unit,
    cutoffs: Cutoffs,
    onCutoffsChange: (Cutoffs) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    wallpaperColors: Boolean,
    onWallpaperColorsChange: (Boolean) -> Unit,
    notices: NoticePrefs,
    onNoticesChange: (NoticePrefs) -> Unit,
    refreshInterval: Long,
    onIntervalSelected: (Long) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenWidgets: () -> Unit,
    updateStatus: UpdateStatus?,
    lastCheckedAt: Long?,
    onCheckForUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
) {

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = tabPadding(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionTile(Icons.Outlined.Widgets, "Add widgets", onOpenWidgets, Modifier.weight(1f).fillMaxHeight())
                ActionTile(Icons.Outlined.Info, "About", onOpenAbout, Modifier.weight(1f).fillMaxHeight())
            }
            Spacer(Modifier.height(8.dp))
            val context = LocalContext.current
            ActionTile(Icons.Outlined.Share, "Share TileDeck with friends", { shareApp(context) }, Modifier.fillMaxWidth())
        }

        item {
            Section("Account") {
                signInCard()
            }
        }

        item {
            Section("Personal") {
                TileColumn(count = if (hasWallpaperColors) 4 else 3) { index, position ->
                    when (index) {
                        0 -> NameCard(displayName, onDisplayNameChange, groupShape(position))
                        1 -> CutoffsCard(cutoffs, onCutoffsChange, groupShape(position))
                        2 -> ThemeCard(themeMode, onThemeModeChange, groupShape(position))
                        else -> GroupedRow(
                            position = position,
                            title = "Use wallpaper colors",
                            subtitle = "Off makes the app black, white and gray",
                            leading = { Icon(Icons.Outlined.Palette, null) },
                            onClick = { onWallpaperColorsChange(!wallpaperColors) },
                            trailing = { Switch(checked = wallpaperColors, onCheckedChange = onWallpaperColorsChange) },
                        )
                    }
                }
            }
        }

        item {
            Section("Notifications") { NotificationRows(notices, onNoticesChange) }
        }

        item {
            Section("Sync") {
                BackgroundRefreshCard(
                    currentMinutes = refreshInterval,
                    onIntervalSelected = onIntervalSelected,
                )
            }
        }

        item {
            Section("App") {
                VersionCard(
                    status = updateStatus,
                    lastCheckedAt = lastCheckedAt,
                    onCheckForUpdates = onCheckForUpdates,
                    onInstallUpdate = onInstallUpdate,
                )
            }
        }
    }
}

// ───────────────────────────── Credentials ─────────────────────────────

@Composable
internal fun CredentialsCard(
    college: College?,
    onCollegeChange: (College) -> Unit,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    /** This student's password is saved, so the field can stay empty. */
    passwordSaved: Boolean,
    loading: Boolean,
    error: String?,
    onSave: () -> Unit,
) {
    val focusManager = LocalFocusManager.current

    AppCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Text(
            text = "Etlab credentials",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Encrypted and stored only on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        CollegeField(college, onCollegeChange)

        Spacer(Modifier.height(12.dp))

        ExpressiveField(
            value = username,
            onValueChange = onUsernameChange,
            placeholder = "Etlab username",
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Next,
        )

        Spacer(Modifier.height(12.dp))

        PasswordShapeField(
            value = password,
            onValueChange = onPasswordChange,
            placeholder = if (passwordSaved) "Password saved" else "Etlab password",
            onDone = { focusManager.clearFocus() },
        )

        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        Spacer(Modifier.height(20.dp))

        Button(
            onClick = onSave,
            enabled = !loading && college != null && username.isNotBlank() && (passwordSaved || password.isNotBlank()),
            shape = ControlShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            FlexText(
                text = if (loading) "Checking…" else "Save & fetch attendance",
                weight = 600,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
internal fun ExpressiveField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
) {
    var focused by remember { mutableStateOf(false) }

    Surface(
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceBright,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = imeAction,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { field ->
                    if (value.isEmpty()) FieldHint(placeholder)
                    field()
                },
            )
        }
    }
}

/** Belongs inside the field's decoration box, so screen readers read it with the field. */
@Composable
private fun FieldHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
    )
}

@Composable
private fun PasswordShapeField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onDone: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(value.length, showPassword) {
        withFrameNanos { }
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Surface(
        shape = ControlShape,
        color = MaterialTheme.colorScheme.surfaceBright,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = if (showPassword) MaterialTheme.colorScheme.onSurface
                        else Color.Transparent,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(
                        if (showPassword) MaterialTheme.colorScheme.primary
                        else Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onDone() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(scrollState),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (value.isEmpty()) FieldHint(placeholder)
                            if (!showPassword && value.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.align(Alignment.CenterStart),
                                ) {
                                    repeat(value.length) { index ->
                                        PasswordShapeGlyph(index)
                                    }
                                }
                            }
                            innerTextField()
                        }
                    },
                )
            }

            IconButton(
                onClick = { showPassword = !showPassword },
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = if (showPassword) Icons.Outlined.VisibilityOff
                    else Icons.Outlined.Visibility,
                    contentDescription = if (showPassword) "Hide password" else "Show password",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun PasswordShapeGlyph(index: Int) {
    val polygon = PASSWORD_SHAPES[index % PASSWORD_SHAPES.size]
    val tint = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .size(12.dp)
            .clip(polygon.toShape())
            .background(tint),
    )
}

// ───────────────────────────── Personal ─────────────────────────────

@Composable
private fun CardHeading(title: String, text: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun NameCard(name: String, onChange: (String) -> Unit, shape: Shape) {
    AppCard(shape = shape) {
        CardHeading("Your name", "Greets you on the overview. Only kept on this phone.")
        ExpressiveField(
            value = name,
            onValueChange = { onChange(it.take(20)) },
            placeholder = "Not set",
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Done,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CutoffsCard(cutoffs: Cutoffs, onChange: (Cutoffs) -> Unit, shape: Shape) {
    // Follows the finger; saved when it lifts.
    val range = rememberRangeSliderState(
        startValue = cutoffs.safe.toFloat(),
        endValue = cutoffs.excellent.toFloat(),
        trackRange = CUTOFF_MIN..CUTOFF_MAX,
    )
    val safe = range.startValue.roundToInt()
    val excellent = range.endValue.roundToInt()

    AppCard(shape = shape) {
        CardHeading("Attendance cutoffs", "What counts as safe and excellent, for the advice, colors and widgets.")
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip("Safe from $safe%", ChipTone.Neutral)
            Chip("Excellent from $excellent%", ChipTone.Good)
        }
        Spacer(Modifier.height(8.dp))
        RangeSlider(
            state = range,
            onValueChange = { new ->
                // Keep the two apart, so "safe" is always a range of its own.
                if (new.endInclusive - new.start >= 1f) {
                    range.startValue = new.start
                    range.endValue = new.endInclusive
                }
            },
            onValueChangeFinished = { onChange(Cutoffs(range.startValue.roundToInt(), range.endValue.roundToInt())) },
        )
    }
}

@Composable
private fun ThemeCard(mode: ThemeMode, onChange: (ThemeMode) -> Unit, shape: Shape) {
    AppCard(shape = shape) {
        CardHeading("App theme", "Widgets always follow your phone's theme.")
        ChoicePills(ThemeMode.entries.map { it to it.label }, mode, onChange)
    }
}

// ───────────────────────────── Notifications ─────────────────────────────

@Composable
private fun NotificationRows(notices: NoticePrefs, onChange: (NoticePrefs) -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(canNotify(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = canNotify(context)   // it may have been changed in Android's settings
        onPauseOrDispose {}
    }
    var wanted by remember { mutableStateOf<NoticePrefs?>(null) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = canNotify(context)
        refused = !allowed
        if (allowed) wanted?.let(onChange)
        wanted = null
    }
    val change: (NoticePrefs) -> Unit = { new ->
        val turnsOn = new.any && !allowed
        when {
            !turnsOn -> onChange(new)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                wanted = new
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> refused = true
        }
    }
    // A switch that is on but can't do anything would be a lie.
    val shown = if (allowed) notices else NoticePrefs()
    val blocked = !allowed && (refused || notices.any)

    TileColumn(count = if (blocked) 4 else 3) { index, position ->
        when (index) {
            0 -> NotificationRow(position, "New absences", "When you're marked absent", Icons.Outlined.EventBusy, shown.absences) { change(notices.copy(absences = it)) }
            1 -> NotificationRow(position, "Low attendance", "When a subject drops below your cutoff", Icons.AutoMirrored.Outlined.TrendingDown, shown.lowAttendance) { change(notices.copy(lowAttendance = it)) }
            2 -> NotificationRow(position, "Assignments due", "At 6 pm the day before", Icons.AutoMirrored.Outlined.Assignment, shown.assignments) { change(notices.copy(assignments = it)) }
            else -> GroupedRow(
                position = position,
                title = "Notifications are blocked",
                subtitle = "Tap to allow them in Android's settings",
                leading = { Icon(Icons.Outlined.NotificationsOff, null, tint = MaterialTheme.colorScheme.error) },
                onClick = { openNotificationSettings(context) },
            )
        }
    }
    Hint("Absences and low attendance are noticed at the next background refresh, so they can come an hour or more later.")
}

@Composable
private fun NotificationRow(position: GroupPosition, title: String, subtitle: String, icon: ImageVector, on: Boolean, onChange: (Boolean) -> Unit) {
    GroupedRow(
        position = position,
        title = title,
        subtitle = subtitle,
        leading = { Icon(icon, null) },
        onClick = { onChange(!on) },
        trailing = { Switch(checked = on, onCheckedChange = onChange) },
    )
}

private fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
}

// ───────────────────────────── Background refresh ─────────────────────────────

@Composable
private fun BackgroundRefreshCard(
    currentMinutes: Long,
    onIntervalSelected: (Long) -> Unit,
) {
    val displayedMinutes = if (REFRESH_OPTIONS.any { it.first == currentMinutes }) {
        currentMinutes
    } else {
        DEFAULT_REFRESH_MINUTES
    }

    AppCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Text(
            text = "Background refresh",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "New attendance is fetched automatically, even when the app is closed.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(16.dp))

        ChoicePills(REFRESH_OPTIONS, displayedMinutes, onIntervalSelected)
    }
}

// ───────────────────────────── Version ─────────────────────────────

@Composable
private fun VersionCard(
    status: UpdateStatus?,
    lastCheckedAt: Long?,
    onCheckForUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    val currentVersion = remember {
        runCatching { BuildConfig.VERSION_NAME }.getOrDefault("unknown")
    }

    val headline = when (status) {
        null -> "Checking for updates…"
        is UpdateStatus.UpToDate -> "You're on the latest version"
        is UpdateStatus.Available -> "Update available — v${status.version}"
        is UpdateStatus.Error -> "Couldn't check for updates"
    }
    val chipText = when (status) {
        null -> "Checking"
        is UpdateStatus.UpToDate -> "Up to date"
        is UpdateStatus.Available -> "Update"
        is UpdateStatus.Error -> "Offline"
    }
    val chipTone = when (status) {
        null, is UpdateStatus.Available -> ChipTone.Neutral
        is UpdateStatus.UpToDate -> ChipTone.Good
        is UpdateStatus.Error -> ChipTone.Bad
    }
    val supportingText = when (status) {
        null -> "Fetching the latest release info from GitHub."
        is UpdateStatus.UpToDate -> lastCheckedAt?.let { "Last checked ${relativeTime(it)}" }
            ?: "Auto-checks once per hour."
        is UpdateStatus.Available ->
            status.releaseNotes?.takeIf { it.isNotBlank() }?.take(180) ?: "Tap to download and install."
        is UpdateStatus.Error -> status.message
    }

    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("App version", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Chip(chipText, chipTone)
        }

        Spacer(Modifier.height(12.dp))

        FlexText(
            text = "v$currentVersion",
            weight = 700,
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = headline,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = supportingText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(16.dp))

        val available = status as? UpdateStatus.Available
        if (available != null) {
            Button(
                onClick = onInstallUpdate,
                shape = ControlShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Text(
                    text = "Get v${available.version}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(8.dp))
        }

        FilledTonalButton(
            onClick = onCheckForUpdates,
            enabled = status != null,
            shape = ControlShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
        ) {
            if (status == null) {
                LoadingIndicator(modifier = Modifier.size(28.dp))
            } else {
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (status == null) "Checking…" else "Check for updates",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun relativeTime(epochMs: Long): String {
    val minutes = (System.currentTimeMillis() - epochMs) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 60 * 24 -> "${minutes / 60}h ago"
        else -> "${minutes / (60 * 24)}d ago"
    }
}

private const val INSTALL_PAGE = "https://tiledeck.github.io/"

/** Opens Android's share menu with a short message and the page that explains how to install the app. */
private fun shareApp(context: Context) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TITLE, "Share TileDeck")
        .putExtra(Intent.EXTRA_TEXT, "See your Etlab attendance and timetable on your home screen with TileDeck. Install it here: $INSTALL_PAGE")
    context.startActivity(Intent.createChooser(send, null))
}
