package tech.filmshift.filmshift.ui.editor.panels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.adamglin.phosphoricons.regular.CircleHalf
import com.adamglin.phosphoricons.regular.Copy
import com.adamglin.phosphoricons.regular.Drop
import com.adamglin.phosphoricons.regular.MagicWand
import com.adamglin.phosphoricons.regular.Sparkle
import tech.filmshift.filmshift.model.DetailSettings
import tech.filmshift.filmshift.model.FilmEffectsSettings
import tech.filmshift.filmshift.ui.editor.EditorUiState
import tech.filmshift.filmshift.ui.editor.EditorViewModel

private enum class EffectsCategory { DETAIL, BLOOM_SHAPE, BLOOM_MIX, DIFFUSION, DIFFUSION_MIX, HALATION_SHAPE, HALATION_MIX }

@Composable
fun EffectsPanel(vm: EditorViewModel, state: EditorUiState) {
    val clip = state.selectedClip ?: return EmptyPanel("Select a clip")
    val effects = clip.look.effects
    var category by remember(clip.id) { mutableStateOf(EffectsCategory.DETAIL) }
    fun set(next: FilmEffectsSettings) = vm.updateFilmEffects(clip.id, next)

    CategorizedPanel(
        categories = listOf(
            PanelCategory(EffectsCategory.DETAIL, "Detail", PhosphorIcons.Regular.MagicWand),
            PanelCategory(EffectsCategory.BLOOM_SHAPE, "Bloom", PhosphorIcons.Regular.Sparkle),
            PanelCategory(EffectsCategory.BLOOM_MIX, "Bloom mix", PhosphorIcons.Regular.Drop),
            PanelCategory(EffectsCategory.DIFFUSION, "Diffusion", PhosphorIcons.Regular.Sparkle),
            PanelCategory(EffectsCategory.DIFFUSION_MIX, "Diffusion mix", PhosphorIcons.Regular.Drop),
            PanelCategory(EffectsCategory.HALATION_SHAPE, "Halation", PhosphorIcons.Regular.CircleHalf),
            PanelCategory(EffectsCategory.HALATION_MIX, "Halation mix", PhosphorIcons.Regular.Drop)
        ),
        selected = category,
        onSelect = { category = it },
        actions = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = { set(FilmEffectsSettings()) },
                    enabled = effects != FilmEffectsSettings(),
                    modifier = Modifier.size(44.dp)
                ) { Icon(PhosphorIcons.Regular.ArrowCounterClockwise, "Reset effects") }
                TextButton(
                    onClick = { vm.applyFilmEffectsToAllClips(effects) },
                    enabled = state.project.clips.size > 1
                ) {
                    Icon(PhosphorIcons.Regular.Copy, null, Modifier.size(18.dp))
                    Text("Apply to all", Modifier.padding(start = 6.dp))
                }
            }
        }
    ) {
        when (category) {
            EffectsCategory.DETAIL -> LabelledSlider("De-sharpen strength", null, effects.detail.strength, 0f..1f) {
                set(effects.copy(detail = DetailSettings(strength = it)))
            }
            EffectsCategory.BLOOM_SHAPE -> {
                LabelledSlider("Threshold", null, effects.bloom.threshold, 0f..1f) { set(effects.copy(bloom = effects.bloom.copy(threshold = it))) }
                LabelledSlider("Radius", null, effects.bloom.radius, 0f..1f) { set(effects.copy(bloom = effects.bloom.copy(radius = it))) }
            }
            EffectsCategory.BLOOM_MIX -> LabelledSlider("Opacity", null, effects.bloom.opacity, 0f..1f) { set(effects.copy(bloom = effects.bloom.copy(opacity = it))) }
            EffectsCategory.DIFFUSION -> {
                LabelledSlider("Blur", null, effects.diffusion.blur, 0f..1f) { set(effects.copy(diffusion = effects.diffusion.copy(blur = it))) }
                LabelledSlider("Glow", null, effects.diffusion.glow, 0f..1f) { set(effects.copy(diffusion = effects.diffusion.copy(glow = it))) }
            }
            EffectsCategory.DIFFUSION_MIX -> {
                LabelledSlider("Black lift", null, effects.diffusion.blackLift, 0f..1f) { set(effects.copy(diffusion = effects.diffusion.copy(blackLift = it))) }
                LabelledSlider("Opacity", null, effects.diffusion.opacity, 0f..1f) { set(effects.copy(diffusion = effects.diffusion.copy(opacity = it))) }
            }
            EffectsCategory.HALATION_SHAPE -> {
                LabelledSlider("Threshold", null, effects.halation.threshold, 0f..1f) { set(effects.copy(halation = effects.halation.copy(threshold = it))) }
                LabelledSlider("Radius", null, effects.halation.radius, 0f..1f) { set(effects.copy(halation = effects.halation.copy(radius = it))) }
            }
            EffectsCategory.HALATION_MIX -> LabelledSlider("Opacity", null, effects.halation.opacity, 0f..1f) { set(effects.copy(halation = effects.halation.copy(opacity = it))) }
        }
    }
}
