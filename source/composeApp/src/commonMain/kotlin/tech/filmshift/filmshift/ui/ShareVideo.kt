package tech.filmshift.filmshift.ui

import androidx.compose.runtime.Composable

/**
 * Hands a finished export to the system share sheet. The URI is a MediaStore
 * entry Filmshift created, so no extra permission or FileProvider is involved.
 */
@Composable
expect fun rememberVideoSharer(): (uri: String) -> Unit
