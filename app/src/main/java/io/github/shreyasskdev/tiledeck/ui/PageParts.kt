package io.github.shreyasskdev.tiledeck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.shreyasskdev.tiledeck.ui.theme.FlexText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip

internal enum class ChipTone { Good, Neutral, Bad }

/** The small status pill used on subject tiles. */
@Composable
internal fun Chip(text: String, tone: ChipTone) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        ChipTone.Good -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        ChipTone.Neutral -> scheme.secondaryContainer to scheme.onSecondaryContainer
        ChipTone.Bad -> scheme.errorContainer to scheme.onErrorContainer
    }
    Surface(shape = CircleShape, color = container) {
        FlexText(
            text = text,
            weight = 600,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelMedium,
            color = content,
            maxLines = 1,
        )
    }
}

/** One choice out of a few, as pills. They wrap when they don't fit on one line. */
@Composable
internal fun <T> ChoicePills(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (value, label) ->
            val checked = value == selected
            Surface(
                shape = CircleShape,
                color = if (checked) scheme.primary else scheme.surfaceContainerHighest,
                contentColor = if (checked) scheme.onPrimary else scheme.onSurface,
                modifier = Modifier.clip(CircleShape).selectable(checked, role = Role.RadioButton) { onSelect(value) },
            ) {
                Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    FlexText(text = label, weight = 600, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun EmptyTile(text: String) {
    AppCard {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Signed out, first load and failed load, for pages that fetch their own data. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun LazyListScope.pageNotice(
    signedIn: Boolean,
    signedOutText: String,
    loading: Boolean,
    error: String?,
    savedAt: Long?,
    onRetry: () -> Unit,
) {
    when {
        !signedIn -> item { EmptyTile(signedOutText) }
        error != null -> item {
            AppCard(containerColor = MaterialTheme.colorScheme.errorContainer) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            error,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        if (savedAt != null) {
                            Text(
                                "Showing what was saved ${ago(savedAt)}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                    TextButton(onClick = onRetry) {
                        Text("Try again", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
        loading && savedAt == null -> item {
            AppCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    LoadingIndicator(Modifier.size(48.dp))
                    Text("Loading from Etlab…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
