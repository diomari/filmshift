package tech.filmshift.filmshift.ui.export

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.adamglin.PhosphorIcons
import com.adamglin.phosphoricons.Regular
import com.adamglin.phosphoricons.regular.LockSimple
import tech.filmshift.filmshift.billing.FreeTierLimits
import tech.filmshift.filmshift.model.VideoCodec
import kotlin.math.min

private fun lockIconOrNull(locked: Boolean): (@Composable () -> Unit)? =
    if (!locked) null else ({ Icon(PhosphorIcons.Regular.LockSimple, contentDescription = "Requires Pro") })

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
    vm: ExportViewModel,
    onDismiss: () -> Unit,
    onShare: (String) -> Unit = {},
    onRequirePro: () -> Unit = {}
) {
    val state by vm.state.collectAsState()
    // Not dismissible by swipe mid-export: dropping the sheet would leave a
    // Transformer running with nothing showing its progress.
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !state.running }
    )

    ModalBottomSheet(
        onDismissRequest = { if (!state.running) onDismiss() },
        sheetState = sheetState
    ) {
        Column(
            Modifier.padding(20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Export", style = MaterialTheme.typography.titleLarge)

            // pricing-strategy.md §3: free is capped at 1080p H.264; a resolution
            // whose short side exceeds that, or H.265, is Pro and shows a lock instead
            // of silently refusing the tap (ExportViewModel.setResolution/setCodec would
            // no-op it either way, but that gives no feedback for why nothing happened).
            fun locked(width: Int, height: Int) =
                !vm.isPro && min(width, height) > FreeTierLimits.MAX_FREE_SHORT_SIDE

            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // The first option keeps the source-derived quality tier while
                // conforming it to the project canvas; Fit may add padding.
                FilterChip(
                    state.width == vm.sourceWidth && state.height == vm.sourceHeight,
                    {
                        if (locked(vm.sourceWidth, vm.sourceHeight)) onRequirePro()
                        else vm.setResolution(vm.sourceWidth, vm.sourceHeight)
                    },
                    { Text("Canvas original ${vm.sourceWidth}×${vm.sourceHeight}") },
                    leadingIcon = lockIconOrNull(locked(vm.sourceWidth, vm.sourceHeight))
                )
                FilterChip(
                    state.width == vm.preset1080.first,
                    { vm.setResolution(vm.preset1080.first, vm.preset1080.second) },
                    { Text("1080p") }
                )
                FilterChip(
                    state.width == vm.preset4k.first,
                    {
                        if (locked(vm.preset4k.first, vm.preset4k.second)) onRequirePro()
                        else vm.setResolution(vm.preset4k.first, vm.preset4k.second)
                    },
                    { Text(vm.highTierLabel) },
                    leadingIcon = lockIconOrNull(locked(vm.preset4k.first, vm.preset4k.second))
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    state.codec == VideoCodec.H265,
                    { if (!vm.isPro) onRequirePro() else vm.setCodec(VideoCodec.H265) },
                    { Text("H.265") },
                    enabled = vm.supportsH265,
                    leadingIcon = lockIconOrNull(!vm.isPro)
                )
                FilterChip(
                    state.codec == VideoCodec.H264,
                    { vm.setCodec(VideoCodec.H264) },
                    { Text("H.264") }
                )
            }

            if (state.codec == VideoCodec.H264) {
                Text(
                    "H.264 is more compatible but holds grain worse. Prefer H.265 unless " +
                        "something downstream needs H.264.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // §9: users accept large files when they understand the reason.
            Text(state.bitrateNote, style = MaterialTheme.typography.bodyMedium)

            when {
                state.running -> {
                    LinearProgressIndicator(
                        progress = { state.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${(state.progress * 100).toInt()}%")
                    OutlinedButton(onClick = vm::cancel) { Text("Cancel") }
                }

                state.doneUri != null -> {
                    Text("Saved to Movies/Filmshift.")
                    state.shortfallNote?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onDismiss) { Text("Done") }
                        OutlinedButton(onClick = { onShare(state.doneUri!!) }) { Text("Share") }
                    }
                }

                else -> {
                    state.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    Button(onClick = vm::start, modifier = Modifier.fillMaxWidth()) {
                        Text("Export")
                    }
                }
            }
        }
    }
}
