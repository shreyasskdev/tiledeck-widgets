package io.github.shreyasskdev.tiledeck.ui

import androidx.compose.foundation.layout.heightIn
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.shreyasskdev.tiledeck.R
import io.github.shreyasskdev.tiledeck.ui.theme.FlexText
import io.github.shreyasskdev.tiledeck.widget.AttendanceWidgetReceiver
import io.github.shreyasskdev.tiledeck.widget.TimetableWidgetReceiver
import io.github.shreyasskdev.tiledeck.widget.TotalPercentageWidgetReceiver
import io.github.shreyasskdev.tiledeck.widget.WidgetDesign
import io.github.shreyasskdev.tiledeck.widget.WidgetKind
import io.github.shreyasskdev.tiledeck.widget.WidgetShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val STEPS = 3

/** The first start: what the app does, adding a widget, then signing in. Signing in closes it. */
@Composable
internal fun SetupGuide(signInCard: @Composable () -> Unit, onSkip: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val reducedMotion = rememberReducedMotion()
    BackHandler(enabled = step > 0) { step-- }

    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.fillMaxWidth().height(58.dp).padding(horizontal = PagePadding),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) {
                CircleIconButton(onClick = { step-- }, icon = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Row(
                Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Step ${step + 1} of $STEPS" },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(STEPS) { index ->
                    val color = if (index <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest
                    Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(color))
                }
            }
            if (step < STEPS - 1) TextButton(onClick = { step = STEPS - 1 }) { Text("Skip") }
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val duration = motionSpecMillis(reducedMotion, 280)
                val direction = if (targetState > initialState) 1 else -1
                slideInHorizontally(tween(duration)) { direction * it / 4 } + fadeIn(tween(duration)) togetherWith
                        fadeOut(tween(motionSpecMillis(reducedMotion, 120)))
            },
            modifier = Modifier.weight(1f).widthIn(max = 600.dp),
            label = "SetupStep",
        ) { shown ->
            when (shown) {
                0 -> WelcomeStep()
                1 -> WidgetList(
                    title = "Add a widget",
                    subtitle = "Pick one or more. They fill in once you sign in.",
                )
                else -> Column(
                    Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = PagePadding, vertical = 16.dp),
                ) {
                    StepTitle("Sign in", "Use the same username and password as the Etlab app.")
                    Spacer(Modifier.height(20.dp))
                    signInCard()
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onSkip, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Not now") }
                }
            }
        }

        if (step < STEPS - 1) {
            Button(
                onClick = { step++ },
                shape = ControlShape,
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = PagePadding, vertical = 12.dp).heightIn(min = 56.dp),
            ) {
                FlexText(text = if (step == 0) "Get started" else "Next: sign in", weight = 600, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** The same list of widgets, opened from Settings. */
@Composable
internal fun WidgetsScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = PagePadding), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(onClick = onBack, icon = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
        }
        Box(Modifier.weight(1f).widthIn(max = 600.dp)) { WidgetList("Widgets", "Pick one to put it on your home screen.") }
    }
}

@Composable
private fun StepTitle(title: String, subtitle: String) {
    FlexText(
        text = title,
        weight = 700,
        style = MaterialTheme.typography.headlineLarge,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(4.dp))
    Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun WelcomeStep() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = PagePadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().clip(AppCardShape).background(MaterialTheme.colorScheme.primaryContainer).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Picture(R.drawable.preview_total_ring, Modifier.weight(1f))
                Picture(R.drawable.preview_up_next, Modifier.weight(1f))
            }
            Picture(R.drawable.preview_rings_advice, Modifier.fillMaxWidth())
        }
        Column { StepTitle("Welcome to TileDeck", "Your Etlab attendance and timetable, on your home screen.") }
        NumberedSteps(
            listOf(
                "Add a widget to your home screen",
                "Sign in with your Etlab account",
                "Done. TileDeck keeps it up to date",
            ),
        )
    }
}

@Composable
private fun NumberedSteps(steps: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        steps.forEachIndexed { index, text ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("${index + 1}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Spacer(Modifier.width(14.dp))
                Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Picture(@DrawableRes id: Int, modifier: Modifier) {
    Image(painterResource(id), contentDescription = null, contentScale = ContentScale.FillWidth, modifier = modifier)
}

// ───────────────────────────── Widget list ─────────────────────────────

private class WidgetChoice(val name: String, val receiver: Class<*>, @param:DrawableRes val preview: Int, val small: Boolean)

private val CLASSIC_WIDGETS = listOf(
    WidgetChoice("Attendance tiles", AttendanceWidgetReceiver::class.java, R.drawable.widget_preview_attendance, false),
    WidgetChoice("Timetable tiles", TimetableWidgetReceiver::class.java, R.drawable.widget_preview_timetable, false),
    WidgetChoice("Total shape", TotalPercentageWidgetReceiver::class.java, R.drawable.widget_preview_total, true),
)

@Composable
private fun WidgetList(title: String, subtitle: String) {
    val context = LocalContext.current
    val manager = remember { AppWidgetManager.getInstance(context) }
    val canAdd = remember { manager.isRequestPinAppWidgetSupported }
    val sections = WidgetKind.entries.map { kind ->
        kind.title to WidgetDesign.entries.filter { it.kind == kind }.map {
            WidgetChoice(stringResource(it.label), it.receiver, it.preview, it.shape == WidgetShape.Small)
        }
    } + ("Original tiles" to CLASSIC_WIDGETS)

    // The home screen doesn't say when a widget was added, so look while this page is open.
    var placed by remember { mutableStateOf(emptySet<Class<*>>()) }
    LaunchedEffect(Unit) {
        val all = sections.flatMap { it.second }.map { it.receiver }
        while (true) {
            placed = withContext(Dispatchers.IO) {
                all.filter { manager.getAppWidgetIds(ComponentName(context, it))?.isNotEmpty() == true }.toSet()
            }
            delay(1000)
            withFrameNanos { } // waits while the app is in the background
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = PagePadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Column { StepTitle(title, subtitle) } }
        item { HowToAdd(canAdd) }
        sections.forEach { (name, choices) ->
            item { GroupLabel(name, Modifier.padding(top = 12.dp)) }
            choices(choices, placed, canAdd) { addToHomeScreen(context, it) }
        }
    }
}

@Composable
private fun HowToAdd(canAdd: Boolean) {
    AppCard {
        Text(
            if (canAdd) "Tap Add under a widget, then confirm. If nothing happens, add it by hand:" else "Add a widget by hand:",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(14.dp))
        NumberedSteps(listOf("Hold an empty spot on your home screen", "Tap Widgets and find TileDeck", "Hold a widget and drag it into place"))
    }
}

/** Small widgets sit two in a row. */
private fun LazyListScope.choices(choices: List<WidgetChoice>, placed: Set<Class<*>>, canAdd: Boolean, onAdd: (WidgetChoice) -> Unit) {
    items(choices.filter { !it.small }) { ChoiceCard(it, it.receiver in placed, canAdd, onAdd, Modifier.fillMaxWidth()) }
    items(choices.filter { it.small }.chunked(2)) { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { ChoiceCard(it, it.receiver in placed, canAdd, onAdd, Modifier.weight(1f)) }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ChoiceCard(choice: WidgetChoice, added: Boolean, canAdd: Boolean, onAdd: (WidgetChoice) -> Unit, modifier: Modifier) {
    AppCard(modifier = modifier, contentPadding = 14.dp) {
        Picture(choice.preview, Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        val name: @Composable (Modifier) -> Unit = {
            Column(it) {
                Text(choice.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (added) Text("On your home screen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        val button: @Composable (Modifier) -> Unit = {
            if (canAdd) {
                FilledTonalButton(onClick = { onAdd(choice) }, shape = ControlShape, modifier = it.semantics { contentDescription = "Add ${choice.name}" }) {
                    Text(if (added) "Add again" else "Add", maxLines = 1)
                }
            }
        }
        if (choice.small) {
            name(Modifier)
            Spacer(Modifier.height(8.dp))
            button(Modifier.fillMaxWidth())
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                name(Modifier.weight(1f))
                button(Modifier)
            }
        }
    }
}

private fun addToHomeScreen(context: Context, choice: WidgetChoice) {
    val asked = runCatching {
        AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, choice.receiver), null, null)
    }.getOrDefault(false)
    if (!asked) Toast.makeText(context, "Your home screen didn't allow that. Add it by hand instead.", Toast.LENGTH_LONG).show()
}
