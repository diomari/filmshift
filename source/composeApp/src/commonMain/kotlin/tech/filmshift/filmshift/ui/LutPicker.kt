package tech.filmshift.filmshift.ui

import androidx.compose.runtime.Composable

/**
 * Opens a document picker for a `.cube` file and reports its URI and display
 * name. A LUT is not a media type, so this is SAF, not the photo picker —
 * and like the photo picker it needs no manifest permission.
 */
@Composable
expect fun rememberLutPicker(onPicked: (uri: String, fileName: String) -> Unit): () -> Unit
