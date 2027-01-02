package io.github.shreyasskdev.tiledeck.ui

import io.github.shreyasskdev.tiledeck.data.percentText
import io.github.shreyasskdev.tiledeck.ui.theme.ThemeMode
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.glance.state.PreferencesGlanceStateDefinition
import io.github.shreyasskdev.tiledeck.AppScope
import io.github.shreyasskdev.tiledeck.data.ApkDownloader
import io.github.shreyasskdev.tiledeck.data.Account
import io.github.shreyasskdev.tiledeck.data.AttendancePrefs
import io.github.shreyasskdev.tiledeck.data.findCollege
import io.github.shreyasskdev.tiledeck.data.AttendanceResult
import io.github.shreyasskdev.tiledeck.data.etlabSource
import io.github.shreyasskdev.tiledeck.data.InvalidCredentialsException
import io.github.shreyasskdev.tiledeck.data.isRejectedLogin
import io.github.shreyasskdev.tiledeck.data.planSkip
import io.github.shreyasskdev.tiledeck.data.UpdateChecker
import io.github.shreyasskdev.tiledeck.data.UpdateStatus
import io.github.shreyasskdev.tiledeck.ui.theme.AttendanceTheme
import io.github.shreyasskdev.tiledeck.widget.ATTENDANCE_WIDGET_UPDATE_KEY
import io.github.shreyasskdev.tiledeck.widget.AttendanceWidget
import io.github.shreyasskdev.tiledeck.widget.TOTAL_WIDGET_UPDATE_KEY
import io.github.shreyasskdev.tiledeck.widget.TotalPercentageWidget
import io.github.shreyasskdev.tiledeck.widget.TIMETABLE_WIDGET_UPDATE_KEY
import io.github.shreyasskdev.tiledeck.widget.TimetableWidget
import io.github.shreyasskdev.tiledeck.widget.enqueueWidgetRefresh
import io.github.shreyasskdev.tiledeck.widget.refreshStyledWidgets
import io.github.shreyasskdev.tiledeck.widget.scheduleNextTimetableTick
import io.github.shreyasskdev.tiledeck.work.AttendanceWorker
import io.github.shreyasskdev.tiledeck.work.clearNotifications
import io.github.shreyasskdev.tiledeck.work.updateAssignmentReminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private const val UI_PREFS = "attendance_ui_prefs"
private const val KEY_USE_SHORTHAND = "use_shorthand"
private const val KEY_SKIPPED_SETUP = "skipped_setup"
private const val TAG = "AttendanceUI"

/** Opening the app gets new attendance when the saved one is older than this. */
private const val STALE_MS = 15 * 60_000L

/** Opening it again and again, for example without internet, doesn't ask more often than this. */
private const val OPEN_RETRY_MS = 60_000L

/** When opening the app last fetched attendance. Outlives the screen, which is rebuilt when it is rotated. */
private var openedFetchAt = 0L

internal enum class SaveState { Idle, Saving, Saved }

private enum class Screen { Setup, Main, About, Widgets }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.enableEdgeToEdge(window)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        setContent {
            val prefs = remember { AttendancePrefs(this) }
            var themeMode by remember { mutableStateOf(ThemeMode.from(prefs.getThemeMode())) }
            var wallpaperColors by remember { mutableStateOf(prefs.getWallpaperColors()) }
            val darkTheme = themeMode.isDark()

            AttendanceTheme(darkTheme = darkTheme, wallpaperColors = wallpaperColors) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AttendanceExpressiveApp(
                        themeMode = themeMode,
                        onThemeModeChange = { mode ->
                            themeMode = mode
                            AppScope.scope.launch { prefs.saveThemeMode(mode.name) }
                        },
                        wallpaperColors = wallpaperColors,
                        onWallpaperColorsChange = { use ->
                            wallpaperColors = use
                            AppScope.scope.launch { prefs.saveWallpaperColors(use) }
                        },
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Reduced motion
// ─────────────────────────────────────────────────────────────────────────────

@Composable
internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

internal fun motionSpecMillis(reducedMotion: Boolean, normal: Int): Int =
    if (reducedMotion) 0 else normal

// ─────────────────────────────────────────────────────────────────────────────
//  Reliable widget refresh
// ─────────────────────────────────────────────────────────────────────────────

suspend fun refreshAttendanceWidgets(context: Context) {
    try {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()

        val attendanceManager = GlanceAppWidgetManager(appContext)
        val attendanceIds = attendanceManager.getGlanceIds(AttendanceWidget::class.java)
        attendanceIds.forEach { glanceId ->
            runCatching {
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[ATTENDANCE_WIDGET_UPDATE_KEY] = now
                    }
                }
                AttendanceWidget().update(appContext, glanceId)
            }
        }

        val totalIds = attendanceManager.getGlanceIds(TotalPercentageWidget::class.java)
        totalIds.forEach { glanceId ->
            runCatching {
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[TOTAL_WIDGET_UPDATE_KEY] = now
                    }
                }
                TotalPercentageWidget().update(appContext, glanceId)
            }
        }

        val timetableIds = attendanceManager.getGlanceIds(TimetableWidget::class.java)
        timetableIds.forEach { glanceId ->
            runCatching {
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[TIMETABLE_WIDGET_UPDATE_KEY] = now
                    }
                }
                TimetableWidget().update(appContext, glanceId)
            }
        }

        val styledTimetables = refreshStyledWidgets(appContext)

        // Keep the clock-driven timetable updates (period highlight, header) ticking.
        if (timetableIds.isNotEmpty() || styledTimetables > 0) scheduleNextTimetableTick(appContext)
    } catch (e: Exception) {
        Log.e(TAG, "refreshAttendanceWidgets failed", e)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  Root screen
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AttendanceExpressiveApp(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    wallpaperColors: Boolean,
    onWallpaperColorsChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { AttendancePrefs(context) }
    val uiPrefs = remember { context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE) }
    val reducedMotion = rememberReducedMotion()
    val tabScope = rememberCoroutineScope()

    val pagerState = rememberPagerState(pageCount = { AppTab.entries.size })
    val selectedTab = AppTab.entries[pagerState.currentPage]
    val calendarState = remember { CalendarState(prefs, tabScope) }
    val courseworkState = remember { CourseworkState(prefs, tabScope) }
    val semesterState = remember { SemesterState(prefs, tabScope) }

    var showAbout by remember { mutableStateOf(false) }
    var showWidgets by rememberSaveable { mutableStateOf(false) }
    var skippedSetup by remember { mutableStateOf(uiPrefs.getBoolean(KEY_SKIPPED_SETUP, false)) }

    var account by remember { mutableStateOf(prefs.getAccount()) }
    var collegeId by rememberSaveable { mutableStateOf(account?.college?.id) }
    var username by rememberSaveable { mutableStateOf(account?.username ?: "") }
    // The saved password is never put back in the field, where the eye button would show it.
    var password by remember { mutableStateOf("") }
    var signInError by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var saveState by remember { mutableStateOf(SaveState.Idle) }

    var result by remember { mutableStateOf(prefs.getLastResult()) }
    var timetable by remember { mutableStateOf(prefs.getLastTimetable()) }
    /** Etlab turned down the saved login, so nothing new comes in until the student signs in again. */
    var loginRejected by remember { mutableStateOf(prefs.getRejectedLogins() > 0) }
    // A background refresh, or one started before the screen was rotated, also lands here.
    val fetches by AttendancePrefs.fetches.collectAsState()
    LaunchedEffect(fetches) {
        val (savedAccount, savedResult, savedTimetable) =
            withContext(Dispatchers.IO) { Triple(prefs.getAccount(), prefs.getLastResult(), prefs.getLastTimetable()) }
        account = savedAccount
        result = savedResult
        timetable = savedTimetable
        loginRejected = prefs.getRejectedLogins() > 0
        if (prefs.updatesStopped()) enqueueWidgetRefresh(context)   // the widgets say so too
        semesterState.loadList()
    }
    var nameOverrides by remember { mutableStateOf(prefs.getSubjectNames()) }
    var useCustomNames by remember { mutableStateOf(prefs.getUseCustomNames()) }
    var refreshInterval by remember { mutableStateOf(prefs.getRefreshIntervalMinutes()) }
    var useShorthand by remember {
        mutableStateOf(uiPrefs.getBoolean(KEY_USE_SHORTHAND, false))
    }

    var displayName by remember { mutableStateOf(prefs.getDisplayName()) }
    var cutoffs by remember { mutableStateOf(prefs.getCutoffs()) }
    var includeDutyLeave by remember { mutableStateOf(prefs.getIncludeDutyLeave()) }
    var notices by remember { mutableStateOf(prefs.getNoticePrefs()) }
    val semesterResult = if (semesterState.past == null) result else semesterState.result
    val shownResult = remember(semesterResult, includeDutyLeave) { semesterResult?.view(includeDutyLeave) }

    val today = LocalDate.now()
    val skipPlan = remember(timetable, shownResult, today) { planSkip(timetable, shownResult, today) }

    var updateStatus by remember { mutableStateOf<UpdateStatus?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<ApkDownloader.Progress?>(null) }
    var downloadError by remember { mutableStateOf<String?>(null) }
    var lastCheckedAt by remember { mutableStateOf<Long?>(null) }

    // Native toast for status messages (success / error / credentials).
    // The effect clears `status` after showing it so it doesn't re-fire.
    StatusToastEffect(
        status = status,
        onStatusShown = { status = null },
    )

    val onCheckForUpdates: () -> Unit = {
        AppScope.scope.launch {
            updateStatus = null
            val checked = UpdateChecker.check(context.applicationContext, force = true)
            updateStatus = checked
            lastCheckedAt = System.currentTimeMillis()
            if (checked is UpdateStatus.Available) {
                showUpdateDialog = true
            }
        }
    }

    // Every time the app is opened, also when it was still running in the background.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (showUpdateDialog) return@repeatOnLifecycle   // back from the install permission or the installer
            val checked = UpdateChecker.check(context.applicationContext)
            // Being offline now doesn't undo an update that was already found.
            if (checked !is UpdateStatus.Error || updateStatus !is UpdateStatus.Available) updateStatus = checked
            lastCheckedAt = UpdateChecker.lastCheckedAt(context.applicationContext)
            if (checked is UpdateStatus.Available && UpdateChecker.shouldRemind()) {
                showUpdateDialog = true
            }
        }
    }

    // "9m ago" keeps counting while the app is open, and is right again when it is reopened.
    val updatedText by produceState(prefs.getLastUpdatedText(), fetches, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = prefs.getLastUpdatedText()
                delay(30_000)
            }
        }
    }

    BackHandler(enabled = showAbout) { showAbout = false }
    BackHandler(enabled = showWidgets) { showWidgets = false }

    // [quiet] is for fetches nobody asked for: they only show their result.
    val fetchFor: (Account?, Boolean) -> Unit = { target, quiet ->
        if (target == null) {
            status = "Sign in with your college, username and password first."
        } else {
            loading = true
            status = null
            signInError = null
            val signingIn = target !== account
            val showError: (String) -> Unit = { if (signingIn) signInError = it else if (!quiet) status = it }
            val appContext = context.applicationContext
            AppScope.scope.launch {
                try {
                    val repo = etlabSource(target.college)
                    val fetchResult = repo.fetchAttendance(target.username, target.password)
                    val fetched: AttendanceResult = fetchResult.attendance

                    val switchedUser = !target.isSameStudentAs(prefs.getAccount())
                    prefs.saveSignIn(target, fetchResult)
                    if (switchedUser) clearNotifications(appContext)

                    refreshAttendanceWidgets(appContext)
                    AttendanceWorker.schedulePeriodic(appContext)
                    if (switchedUser) AppScope.scope.launch { updateAssignmentReminders(appContext) }

                    withContext(Dispatchers.Main) {
                        account = target
                        if (signingIn) password = ""
                        result = fetched
                        if (switchedUser) {
                            calendarState.reset()
                            courseworkState.reset()
                        }
                        if (!quiet) status = "Attendance fetched successfully! (${fetched.view(includeDutyLeave).overallPercent.percentText()}%)"
                    }
                } catch (e: InvalidCredentialsException) {
                    if (!signingIn) prefs.addRejectedLogin(target)
                    withContext(Dispatchers.Main) { showError("Wrong username or password.") }
                } catch (e: Exception) {
                    if (!signingIn && e.isRejectedLogin) prefs.addRejectedLogin(target)
                    withContext(Dispatchers.Main) { showError(friendlyError(e)) }
                } finally {
                    withContext(Dispatchers.Main) { loading = false }
                }
            }
        }
    }

    // Refreshing is for whoever is signed in. What is typed in the form counts once it is saved.
    val onFetchAttendance: () -> Unit = { fetchFor(account, false) }

    // Android may hold background updates back for hours, so opening the app catches up.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val now = System.currentTimeMillis()
            val fresh = now - prefs.getLastUpdated() in 0 until STALE_MS
            val justTried = now - openedFetchAt in 0 until OPEN_RETRY_MS
            if (account == null || loading || fresh || justTried || prefs.getRejectedLogins() > 0) return@repeatOnLifecycle
            openedFetchAt = now
            fetchFor(account, true)
        }
    }

    val signInCard: @Composable () -> Unit = {
        val college = findCollege(collegeId)
        // Changing the college or username asks for that student's own password.
        val saved = account?.takeIf { college != null && Account(college, username.trim(), "").isSameStudentAs(it) }
        CredentialsCard(
            college = college,
            onCollegeChange = { collegeId = it.id },
            username = username,
            onUsernameChange = { username = it },
            password = password,
            onPasswordChange = {
                password = it
                signInError = null
            },
            passwordSaved = saved != null,
            loading = loading,
            error = signInError,
            onSave = { college?.let { fetchFor(Account(it, username.trim(), password.ifEmpty { saved?.password.orEmpty() }), false) } },
        )
    }

    if (showUpdateDialog) {
        val available = updateStatus as? UpdateStatus.Available
        if (available != null) {
            AlertDialog(
                onDismissRequest = {
                    if (!downloading) {
                        showUpdateDialog = false
                        UpdateChecker.postpone()
                    }
                },
                title = { Text("Update available") },
                text = {
                    Column {
                        Text(
                            text = "Version ${available.version} is available.",
                            style = MaterialTheme.typography.bodyMedium,
                        )

                        if (!available.releaseNotes.isNullOrBlank()) {
                            Spacer(Modifier.height(12.dp))
                            val changelogScrollState = rememberScrollState()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .verticalScroll(changelogScrollState)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = available.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (downloading) {
                            val p = downloadProgress
                            Spacer(Modifier.height(16.dp))

                            val percent = p?.percent ?: 0
                            val totalUnknown = p == null || p.isTotalUnknown

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Downloading…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (!totalUnknown) {
                                    Text(
                                        text = "$percent%",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }

                            Spacer(Modifier.height(8.dp))

                            if (totalUnknown) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                )
                            } else {
                                LinearProgressIndicator(
                                    progress = { percent / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                )
                            }

                            Spacer(Modifier.height(8.dp))

                            val downloadedMb = (p?.bytesDownloaded ?: 0L) / 1024.0 / 1024.0
                            val totalMb = (p?.totalBytes ?: 0L) / 1024.0 / 1024.0
                            val speedMbps = (p?.bytesPerSecond ?: 0L) / 1024.0 / 1024.0

                            val detail = if (!totalUnknown) {
                                "%.1f of %.1f MB  •  %.1f MB/s".format(downloadedMb, totalMb, speedMbps)
                            } else {
                                "%.1f MB  •  %.1f MB/s".format(downloadedMb, speedMbps)
                            }

                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (downloadError != null) {
                            Spacer(Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = downloadError!!,
                                    modifier = Modifier.padding(12.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !downloading,
                        onClick = {
                            if (!canInstallPackages(context)) {
                                openInstallPermissionSettings(context)
                                return@TextButton
                            }
                            downloading = true
                            downloadProgress = null
                            downloadError = null
                            AppScope.scope.launch {
                                val ok = ApkDownloader.downloadAndInstall(
                                    context = context.applicationContext,
                                    downloadUrl = available.downloadUrl,
                                    onProgress = { downloadProgress = it },
                                )
                                withContext(Dispatchers.Main) {
                                    downloading = false
                                    if (ok) {
                                        showUpdateDialog = false
                                        downloadProgress = null
                                    } else {
                                        downloadError = "Download failed. Check your connection and try again."
                                    }
                                }
                            }
                        },
                    ) { Text(if (downloading) "Downloading…" else "Update") }
                },
                dismissButton = {
                    TextButton(
                        enabled = !downloading,
                        onClick = {
                            showUpdateDialog = false
                            UpdateChecker.postpone()
                        },
                    ) { Text("Later") }
                },
            )
        }
    }

    AnimatedContent(
        targetState = when {
            account == null && !skippedSetup -> Screen.Setup
            showAbout -> Screen.About
            showWidgets -> Screen.Widgets
            else -> Screen.Main
        },
        transitionSpec = {
            val duration = motionSpecMillis(reducedMotion, 320)
            if (targetState != Screen.Main) {
                slideInHorizontally(tween(duration)) { it } + fadeIn(tween(duration)) togetherWith
                        fadeOut(tween(motionSpecMillis(reducedMotion, 120)))
            } else {
                fadeIn(tween(duration)) togetherWith
                        slideOutHorizontally(tween(duration)) { it } + fadeOut(tween(duration))
            }
        },
        label = "ScreenTransition",
    ) { screen ->
        if (screen == Screen.Setup) {
            SetupGuide(signInCard, onSkip = {
                skippedSetup = true
                uiPrefs.edit().putBoolean(KEY_SKIPPED_SETUP, true).apply()
            })
        } else if (screen == Screen.About) {
            AboutScreen(onBack = { showAbout = false })
        } else if (screen == Screen.Widgets) {
            WidgetsScreen(onBack = { showWidgets = false })
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    ScreenHeader(
                        if (selectedTab == AppTab.Overview && displayName.isNotBlank()) "Hey, ${displayName.trim()}!" else selectedTab.title,
                    ) {
                        val refresh: Triple<String, Boolean, () -> Unit>? = when (selectedTab) {
                            AppTab.Calendar -> Triple("Refresh calendar", calendarState.loading, calendarState::retry)
                            AppTab.Work -> Triple("Refresh assignments and marks", courseworkState.loading, courseworkState::retry)
                            else -> null
                        }
                        refresh?.let { (description, busy, onRefresh) ->
                            CircleIconButton(
                                onClick = onRefresh,
                                icon = Icons.Outlined.Refresh,
                                contentDescription = description,
                                loading = busy,
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding()),
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            when (AppTab.entries[page]) {
                                AppTab.Overview -> OverviewTab(
                                    result = shownResult,
                                    semesters = semesterState,
                                    updatedText = if (semesterState.past == null) updatedText
                                    else semesterState.result?.let { "Updated ${ago(it.updatedAt)}" } ?: "Not loaded yet",
                                    loading = if (semesterState.past == null) loading else semesterState.loading,
                                    nameOverrides = nameOverrides,
                                    useCustomNames = useCustomNames,
                                    cutoffs = cutoffs,
                                    includeDutyLeave = includeDutyLeave.takeIf { semesterResult?.hasDutyLeave == true },
                                    onIncludeDutyLeaveChange = { include ->
                                        includeDutyLeave = include
                                        val appContext = context.applicationContext
                                        AppScope.scope.launch {
                                            prefs.saveIncludeDutyLeave(include)
                                            refreshAttendanceWidgets(appContext)
                                        }
                                    },
                                    onRefresh = { if (semesterState.past == null) onFetchAttendance() else semesterState.retry() },
                                    signInCard = signInCard.takeIf { account == null },
                                    loginRejected = loginRejected,
                                    onSignInAgain = { tabScope.launch { pagerState.animateScrollToPage(AppTab.Settings.ordinal) } },
                                    skipPlan = skipPlan.takeIf { semesterState.past == null },
                                    timetable = timetable,
                                )
                                AppTab.Calendar -> CalendarTab(calendarState)
                                AppTab.Work -> CourseworkTab(courseworkState, semesterState)
                                AppTab.Customize -> CustomizationTab(
                                    result = result,
                                    useCustomNames = useCustomNames,
                                    onUseCustomNamesChange = { checked ->
                                        useCustomNames = checked
                                        val appContext = context.applicationContext
                                        AppScope.scope.launch {
                                            prefs.saveUseCustomNames(checked)
                                            refreshAttendanceWidgets(appContext)
                                        }
                                    },
                                    useShorthand = useShorthand,
                                    onUseShorthandChange = { checked ->
                                        useShorthand = checked
                                        uiPrefs.edit().putBoolean(KEY_USE_SHORTHAND, checked).apply()
                                        val currentResult = result ?: return@CustomizationTab
                                        val updated = nameOverrides.toMutableMap()
                                        currentResult.subjects.forEach { subject ->
                                            val original = subject.name.ifBlank { subject.code }
                                            val shorthand = toShorthand(original)
                                            if (checked) {
                                                if (updated[subject.code].isNullOrBlank()) {
                                                    updated[subject.code] = shorthand
                                                }
                                            } else {
                                                if (updated[subject.code] == shorthand) {
                                                    updated.remove(subject.code)
                                                }
                                            }
                                        }
                                        nameOverrides = updated
                                        val appContext = context.applicationContext
                                        AppScope.scope.launch {
                                            prefs.saveSubjectNames(updated)
                                            refreshAttendanceWidgets(appContext)
                                        }
                                    },
                                    nameOverrides = nameOverrides,
                                    onOverrideChange = { code, value ->
                                        nameOverrides = nameOverrides.toMutableMap().apply { put(code, value) }
                                    },
                                    saveState = saveState,
                                    onSave = {
                                        saveState = SaveState.Saving
                                        val appContext = context.applicationContext
                                        AppScope.scope.launch {
                                            prefs.saveSubjectNames(nameOverrides)
                                            refreshAttendanceWidgets(appContext)
                                            enqueueWidgetRefresh(appContext)
                                            withContext(Dispatchers.Main) { saveState = SaveState.Saved }
                                            delay(1500)
                                            withContext(Dispatchers.Main) { saveState = SaveState.Idle }
                                        }
                                    },
                                )
                                AppTab.Settings -> SettingsTab(
                                    signInCard = signInCard,
                                    displayName = displayName,
                                    onDisplayNameChange = {
                                        displayName = it
                                        prefs.saveDisplayName(it)
                                    },
                                    cutoffs = cutoffs,
                                    onCutoffsChange = { new ->
                                        cutoffs = new
                                        val appContext = context.applicationContext
                                        AppScope.scope.launch {
                                            prefs.saveCutoffs(new)
                                            refreshAttendanceWidgets(appContext)
                                        }
                                    },
                                    themeMode = themeMode,
                                    onThemeModeChange = onThemeModeChange,
                                    wallpaperColors = wallpaperColors,
                                    onWallpaperColorsChange = onWallpaperColorsChange,
                                    notices = notices,
                                    onNoticesChange = { new ->
                                        notices = new
                                        prefs.saveNoticePrefs(new)
                                        val appContext = context.applicationContext
                                        AppScope.scope.launch { updateAssignmentReminders(appContext) }
                                    },
                                    refreshInterval = refreshInterval,
                                    onIntervalSelected = { minutes ->
                                        refreshInterval = minutes
                                        prefs.saveRefreshIntervalMinutes(minutes)
                                        AttendanceWorker.schedulePeriodic(context.applicationContext, minutes)
                                    },
                                    onOpenAbout = { showAbout = true },
                                    onOpenWidgets = { showWidgets = true },
                                    updateStatus = updateStatus,
                                    lastCheckedAt = lastCheckedAt,
                                    onCheckForUpdates = onCheckForUpdates,
                                    onInstallUpdate = {
                                        if (updateStatus is UpdateStatus.Available) {
                                            downloadError = null
                                            showUpdateDialog = true
                                        }
                                    },
                                )
                            }
                        }
                    }

                    FloatingTabBar(
                        selectedTab = selectedTab,
                        onTabSelected = { tab ->
                            tabScope.launch {
                                pagerState.animateScrollToPage(tab.ordinal)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 16.dp),
                    )
                }
            }
        }
    }
}
