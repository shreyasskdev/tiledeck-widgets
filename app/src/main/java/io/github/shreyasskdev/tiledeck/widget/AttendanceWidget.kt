package io.github.shreyasskdev.tiledeck.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontFamily
import androidx.glance.text.FontStyle
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.shreyasskdev.tiledeck.data.noClassesYet
import io.github.shreyasskdev.tiledeck.data.percentText
import io.github.shreyasskdev.tiledeck.R
import io.github.shreyasskdev.tiledeck.data.AttendancePrefs
import io.github.shreyasskdev.tiledeck.data.AttendanceResult
import io.github.shreyasskdev.tiledeck.data.Cutoffs
import io.github.shreyasskdev.tiledeck.data.SubjectAttendance
import io.github.shreyasskdev.tiledeck.ui.MainActivity

val ATTENDANCE_WIDGET_UPDATE_KEY = longPreferencesKey("widget_update_timestamp")

class AttendanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<Preferences> = PreferencesGlanceStateDefinition

    /**
     * Tells the preview renderer which sizes to run the composable at.
     *
     * Default is `SizeMode.Single`, which renders at the widget's minimum
     * size only — so a 4×2 widget placed on a home screen shows a preview
     * that looks like a 4×1 (missing the bottom row of subjects).
     *
     * `SizeMode.Responsive` runs the composable at each DpSize listed and
     * sends all of them to the launcher, so the widget picker renders the
     * one that matches the cell size the user drags it into.
     */
    override val previewSizeMode: PreviewSizeMode
        get() = SizeMode.Responsive(
            setOf(
                DpSize(280.dp, 140.dp), // 4×2 — full layout with all subjects
                DpSize(140.dp, 140.dp), // 2×2 — same layout, squeezed
            )
        )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext

        provideContent {
            val glanceState = currentState<Preferences>()
            val updateTime = glanceState[ATTENDANCE_WIDGET_UPDATE_KEY] ?: 0L

            val prefs = remember(updateTime) { AttendancePrefs(appContext) }
            val result = prefs.getLastResultForDisplay()
            val updatedText = prefs.getLastUpdatedText()
            val stopped = prefs.updatesStopped()
            val hasCredentials = prefs.hasCredentials()
            val subjectNameOverrides = prefs.getSubjectNames()
            val useCustomNames = prefs.getUseCustomNames()

            GlanceTheme {
                WidgetContent(hasCredentials, result, updatedText, stopped, subjectNameOverrides, useCustomNames, prefs.getCutoffs())
            }
        }
    }

    /**
     * Android 15+ path. Called by the system when the launcher wants to
     * render the widget picker preview. Unlike [provideGlance], this runs
     * once — no recomposition, no effects.
     */
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val appContext = context.applicationContext

        provideContent {
            val prefs = AttendancePrefs(appContext)
            val result = prefs.getLastResultForDisplay()
            val updatedText = prefs.getLastUpdatedText()
            val stopped = prefs.updatesStopped()
            val hasCredentials = prefs.hasCredentials()
            val subjectNameOverrides = prefs.getSubjectNames()
            val useCustomNames = prefs.getUseCustomNames()

            GlanceTheme {
                WidgetContent(hasCredentials, result, updatedText, stopped, subjectNameOverrides, useCustomNames, prefs.getCutoffs())
            }
        }
    }

    @Composable
    internal fun WidgetContent(
        hasCredentials: Boolean,
        result: AttendanceResult?,
        updatedText: String,
        stopped: Boolean,
        subjectNameOverrides: Map<String, String>,
        useCustomNames: Boolean,
        cutoffs: Cutoffs,
    ) {
        val context = LocalContext.current

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.background)
                .cornerRadius(24.dp)
                .padding(8.dp)
        ) {
            if (!hasCredentials || result == null) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Tap to set up",
                        style = TextStyle(color = GlanceTheme.colors.onBackground, fontSize = 12.sp)
                    )
                }
            } else {
                Row(modifier = GlanceModifier.fillMaxSize()) {
                    SummaryCard(
                        cutoffs = cutoffs,
                        overallPercent = result.overallPercent,
                        noClassesYet = result.noClassesYet,
                        updatedText = updatedText,
                        stopped = stopped,
                        modifier = GlanceModifier
                            .width(84.dp)
                            .fillMaxHeight()
                            .clickable(actionStartActivity(Intent(context, MainActivity::class.java)))
                    )

                    Spacer(modifier = GlanceModifier.width(7.dp))

                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .fillMaxHeight()
                    ) {
                        // Glance fails with more than 10 rows, so beyond 20 subjects the best ones are left out.
                        val rows = result.subjects.sortedBy { if (it.noClassesYet) Double.MAX_VALUE else it.percent }.take(20)
                            .toSet().let { shown -> result.subjects.filter { it in shown } }.chunked(2)
                        rows.forEachIndexed { index, pair ->
                            val isTopRow = (index == 0)
                            val isBottomRow = (index == rows.size - 1)

                            Row(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .defaultWeight()
                                    .padding(bottom = if (index < rows.size - 1) 7.dp else 0.dp)
                            ) {
                                if (pair.size == 2) {
                                    SubjectCard(
                                        subject = pair[0],
                                        cutoffs = cutoffs,
                                        label = labelFor(pair[0], subjectNameOverrides, useCustomNames),
                                        context = context,
                                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                                        isTopRight = false,
                                        isBottomRight = false
                                    )
                                    Spacer(modifier = GlanceModifier.width(7.dp))
                                    SubjectCard(
                                        subject = pair[1],
                                        cutoffs = cutoffs,
                                        label = labelFor(pair[1], subjectNameOverrides, useCustomNames),
                                        context = context,
                                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                                        isTopRight = isTopRow,
                                        isBottomRight = isBottomRow
                                    )
                                } else {
                                    SubjectCard(
                                        subject = pair[0],
                                        cutoffs = cutoffs,
                                        label = labelFor(pair[0], subjectNameOverrides, useCustomNames),
                                        context = context,
                                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                                        isTopRight = isTopRow,
                                        isBottomRight = isBottomRow
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun labelFor(
        subject: SubjectAttendance,
        overrides: Map<String, String>,
        useCustomNames: Boolean
    ): String {
        if (useCustomNames) {
            overrides[subject.code]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        if (subject.name.isNotBlank()) return subject.name
        return subject.code
    }

    @Composable
    private fun SummaryCard(
        cutoffs: Cutoffs,
        overallPercent: Double,
        noClassesYet: Boolean,
        updatedText: String,
        stopped: Boolean,
        modifier: GlanceModifier
    ) {
        val statusLabel = if (stopped) "Sign in again" else if (noClassesYet) "No classes" else if (overallPercent >= cutoffs.safe) "On Track" else "Low"
        val labelColorProvider = GlanceTheme.colors.primaryContainer

        Box(
            modifier = modifier
                .background(
                    imageProvider = ImageProvider(R.drawable.bg_card_summary),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
                )
                .padding(10.dp)
        ) {
            Column(modifier = GlanceModifier.fillMaxSize()) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalAlignment = Alignment.End
                ) {
                    RotatedText(
                        text = "SUMMARY",
                        fontSize = 12.sp,
                        color = labelColorProvider,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    RotatedText(
                        text = "ATTENDANCE",
                        fontSize = 12.sp,
                        color = labelColorProvider,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = GlanceModifier.defaultWeight())

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        if (noClassesYet) "–" else overallPercent.percentText(),
                        style = TextStyle(
                            color = labelColorProvider,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif
                        )
                    )
                    if (!noClassesYet) Text(
                        "%",
                        style = TextStyle(
                            color = labelColorProvider,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Serif
                        )
                    )
                }
                Text(
                    statusLabel,
                    style = TextStyle(color = labelColorProvider, fontSize = 10.sp)
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    updatedText,
                    style = TextStyle(color = labelColorProvider, fontSize = 7.sp),
                )
            }
        }
    }

    @Composable
    private fun RotatedText(
        text: String,
        fontSize: TextUnit,
        color: ColorProvider,
        fontWeight: FontWeight = FontWeight.Normal,
    ) {
        val context = LocalContext.current
        val density = context.resources.displayMetrics.density
        val scaledDensity = context.resources.displayMetrics.scaledDensity

        val paint = systemTextPaint(fontSize.value * scaledDensity, fontWeight.value)

        val textWidth = paint.measureText(text).toInt().coerceAtLeast(1)
        val fm = paint.fontMetrics
        val textHeight = (fm.descent - fm.ascent).toInt().coerceAtLeast(1)

        val upright = Bitmap.createBitmap(textWidth, textHeight, Bitmap.Config.ARGB_8888)
        Canvas(upright).drawText(text, 0f, -fm.ascent, paint)

        val matrix = Matrix().apply { postRotate(-90f) }
        val rotated = Bitmap.createBitmap(upright, 0, 0, textWidth, textHeight, matrix, true)
        upright.recycle()

        val widthDp: Dp = (textHeight / density).dp
        val heightDp: Dp = (textWidth / density).dp

        Image(
            provider = ImageProvider(rotated),
            contentDescription = text,
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.tint(color),
            modifier = GlanceModifier.size(widthDp, heightDp)
        )
    }

    @Composable
    private fun SubjectCard(
        subject: SubjectAttendance,
        cutoffs: Cutoffs,
        label: String,
        context: Context,
        modifier: GlanceModifier,
        isTopRight: Boolean = false,
        isBottomRight: Boolean = false
    ) {
        val backgroundDrawable = when {
            isTopRight && isBottomRight -> R.drawable.bg_card_outer_top_bottom_right
            isTopRight -> R.drawable.bg_card_outer_top_right
            isBottomRight -> R.drawable.bg_card_outer_bottom_right
            else -> R.drawable.bg_card_inner
        }
        val background = when {
            subject.percent >= cutoffs.excellent -> GlanceTheme.colors.tertiaryContainer
            subject.percent >= cutoffs.safe || subject.noClassesYet -> GlanceTheme.colors.secondaryContainer
            else -> GlanceTheme.colors.errorContainer
        }
        val onBackground = when {
            subject.percent >= cutoffs.excellent -> GlanceTheme.colors.onTertiaryContainer
            subject.percent >= cutoffs.safe || subject.noClassesYet -> GlanceTheme.colors.onSecondaryContainer
            else -> GlanceTheme.colors.onErrorContainer
        }

        Box(
            modifier = modifier
                .background(
                    imageProvider = ImageProvider(backgroundDrawable),
                    colorFilter = ColorFilter.tint(background)
                )
                .padding(horizontal = 8.dp)
                .clickable(
                    actionStartActivity(
                        Intent(context, MainActivity::class.java)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        subject.code,
                        style = TextStyle(color = onBackground, fontSize = 8.sp),
                        maxLines = 1,
                    )
                    Text(
                        label,
                        style = TextStyle(
                            color = onBackground,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 3,
                    )
                }
                Spacer(modifier = GlanceModifier.width(2.dp))
                Text(
                    if (subject.noClassesYet) "–" else subject.percent.percentText(),
                    style = TextStyle(
                        color = onBackground,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic
                    )
                )
            }
        }
    }
}