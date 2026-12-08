package tech.filmshift.filmshift.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * PhotoPicker: no permission, no SAF dialog, and the OS grants read access to
 * exactly the URIs the user chose. This is why the manifest has no permissions.
 */
@Composable
actual fun rememberMediaPicker(onPicked: (List<String>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        // PhotoPicker grants are per-Activity-instance unless persisted. Without
        // this the clips play now and fail after a process restart, which reads
        // to the user as "the app lost my footage".
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        onPicked(uris.map { it.toString() })
    }

    return {
        launcher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }
}
