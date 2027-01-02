package io.github.shreyasskdev.tiledeck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.shreyasskdev.tiledeck.data.Semester
import io.github.shreyasskdev.tiledeck.ui.theme.FlexText
import kotlinx.coroutines.launch

/** Names the semester on screen and opens the list of the others. */
@Composable
internal fun SemesterBar(state: SemesterState) {
    val shown = state.shown ?: return
    var choosing by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Surface(
            onClick = { choosing = true },
            shape = CircleShape,
            color = if (state.past == null) scheme.surfaceContainerHigh else scheme.secondaryContainer,
            contentColor = if (state.past == null) scheme.onSurface else scheme.onSecondaryContainer,
            modifier = Modifier.semantics {
                role = Role.Button
                contentDescription = "${shown.name}, choose semester"
            },
        ) {
            Row(
                modifier = Modifier.heightIn(min = 48.dp).padding(start = 18.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LimitTextScale { FlexText(text = shown.name, weight = 600, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
        if (state.past != null) {
            TextButton(onClick = { state.choose(null) }) {
                LimitTextScale { Text("Back to current", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1) }
            }
        }
    }

    if (choosing) SemesterSheet(state, onDismiss = { choosing = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SemesterSheet(state: SemesterState, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = PagePadding, end = PagePadding, bottom = 24.dp)) {
            Text("Choose a semester", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "Widgets always show your current semester.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            )
            Column(Modifier.selectableGroup()) {
                state.semesters.forEach { semester ->
                    val current = semester.id == state.currentId
                    SemesterRow(semester, current, selected = semester == state.shown) {
                        state.choose(semester.takeUnless { current })
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                    }
                }
            }
        }
    }
}

@Composable
private fun SemesterRow(semester: Semester, current: Boolean, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = ControlShape,
        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainerLow,
        contentColor = if (selected) scheme.onSecondaryContainer else scheme.onSurface,
        modifier = Modifier.fillMaxWidth().clip(ControlShape).selectable(selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(semester.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (current) Chip("Current", ChipTone.Good)
            Spacer(Modifier.weight(1f))
            if (selected) Icon(Icons.Outlined.Check, contentDescription = null)
        }
    }
}
