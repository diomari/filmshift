package tech.filmshift.filmshift.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberVideoSharer(): (uri: String) -> Unit {
    val context = LocalContext.current
    return { uri ->
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null).apply {
            // Started from a Composable, which may not be an Activity context.
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
