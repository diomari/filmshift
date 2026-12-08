package tech.filmshift.filmshift.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Dark, desaturated, and low-chroma on purpose: this is a colour-grading tool
 * and a tinted or bright UI biases the user's judgement of the image.
 */
private val Scheme = darkColorScheme(
    primary = Color(0xFFE8E4DC),
    onPrimary = Color(0xFF16161A),
    // Material's default primaryContainer is a saturated purple, and FABs and
    // filled buttons reach for it. A purple control beside the image is exactly
    // the bias this scheme exists to avoid.
    primaryContainer = Color(0xFF2E2E36),
    onPrimaryContainer = Color(0xFFE8E4DC),
    secondary = Color(0xFFBFBBB2),
    onSecondary = Color(0xFF16161A),
    secondaryContainer = Color(0xFF2E2E36),
    onSecondaryContainer = Color(0xFFE8E4DC),
    tertiary = Color(0xFFBFBBB2),
    onTertiary = Color(0xFF16161A),
    background = Color(0xFF0D0D0F),
    onBackground = Color(0xFFE4E4E6),
    surface = Color(0xFF16161A),
    onSurface = Color(0xFFE4E4E6),
    surfaceVariant = Color(0xFF232329),
    // Without this, onSurfaceVariant defaults to a near-black that is unreadable
    // on our surfaceVariant — the timeline strip's own labels vanished.
    onSurfaceVariant = Color(0xFFB6B6BC),
    surfaceContainerHighest = Color(0xFF2A2A31),
    outline = Color(0xFF55555E),
    error = Color(0xFFE0836B),
    onError = Color(0xFF16161A)
)

@Composable
fun FilmshiftTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = Scheme, content = content)
