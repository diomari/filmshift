package tech.filmshift.filmshift.ui

import androidx.compose.runtime.Composable

/**
 * Returns a launcher that opens the platform video picker and calls [onPicked]
 * with the chosen content URIs. Multi-select, per F-01.
 */
@Composable
expect fun rememberMediaPicker(onPicked: (List<String>) -> Unit): () -> Unit
