package tech.filmshift.filmshift.ui.editor.panels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.ArrowCounterClockwise
import com.adamglin.phosphoricons.regular.Copy
import com.adamglin.phosphoricons.regular.DotsThreeOutline
import com.adamglin.phosphoricons.regular.Waves
import tech.filmshift.filmshift.model.GrainSettings
import tech.filmshift.filmshift.ui.editor.EditorUiState
import tech.filmshift.filmshift.ui.editor.EditorViewModel

private enum class GrainCategory(val label: String) {
    AMOUNT("Amount"),
    TEXTURE("Texture")
}

@Composable
fun GrainPanel(vm: EditorViewModel, state: EditorUiState) {
    val clip = state.selectedClip
    if (clip == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Text(
                "Select a clip",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    val grain = clip.look.grain
    var category by remember { mutableStateOf(GrainCategory.AMOUNT) }

    fun set(next: GrainSettings) = vm.updateLook(clip.id, clip.look.copy(grain = next))

    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = category.ordinal,
            modifier = Modifier.fillMaxWidth(),
            edgePadding = 8.dp,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            divider = {}
        ) {
            GrainCategory.entries.forEach { item ->
                Tab(
                    selected = category == item,
                    onClick = { category = item },
                    text = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                when (item) {
                                    GrainCategory.AMOUNT -> PhosphorIcons.Regular.DotsThreeOutline
                                    GrainCategory.TEXTURE -> PhosphorIcons.Regular.Waves
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(item.label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                )
            }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (category) {
                GrainCategory.AMOUNT -> LabelledSlider(
                    "Intensity",
                    null,
                    grain.intensity,
                    0f..1f
                ) { set(grain.copy(intensity = it)) }

                GrainCategory.TEXTURE -> {
                    LabelledSlider(
                        "Size",
                        null,
                        grain.size,
                        0.5f..4f
                    ) { set(grain.copy(size = it)) }
                    LabelledSlider(
                        "Roughness",
                        null,
                        grain.roughness,
                        0f..1f
                    ) { set(grain.copy(roughness = it)) }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Switch(
                checked = grain.enabled,
                onCheckedChange = { set(grain.copy(enabled = it)) }
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { set(GrainSettings.DEFAULT_ON) },
                enabled = grain != GrainSettings.DEFAULT_ON,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    PhosphorIcons.Regular.ArrowCounterClockwise,
                    contentDescription = "Reset grain"
                )
            }
            TextButton(
                onClick = { vm.applyGrainToAllClips(grain) },
                enabled = state.project.clips.size > 1
            ) {
                Icon(
                    PhosphorIcons.Regular.Copy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text("Apply to all", modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}
