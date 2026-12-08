package tech.filmshift.filmshift.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FilmEffectsTest {

    @Test fun defaultsAreAllOff() {
        val effects = FilmEffectsSettings()
        assertEquals(0f, effects.detail.strength)
        assertEquals(0f, effects.bloom.opacity)
        assertEquals(0f, effects.diffusion.opacity)
        assertEquals(0f, effects.halation.opacity)
    }

    @Test fun glowSettingsIsOnReflectsOpacity() {
        assertFalse(GlowSettings(opacity = 0f).isOn)
        assertTrue(GlowSettings(opacity = 0.01f).isOn)
    }

    @Test fun detailSettingsIsOnReflectsStrength() {
        assertFalse(DetailSettings(strength = 0f).isOn)
        assertTrue(DetailSettings(strength = 0.5f).isOn)
    }

    @Test fun diffusionSettingsIsOnReflectsOpacity() {
        assertFalse(DiffusionSettings(opacity = 0f).isOn)
        assertTrue(DiffusionSettings(opacity = 0.2f).isOn)
    }

    @Test fun halationDefaultsToWarmTint() {
        // Halation's default tint must differ from Bloom's neutral default —
        // that's the one thing distinguishing the two per the design spec.
        val effects = FilmEffectsSettings()
        assertEquals(FILM_RED_ORANGE, effects.halation.tint)
        assertEquals(0xFFFFFF, effects.bloom.tint)
    }

    @Test fun filmEffectsSettingsAnyOnReflectsAllFour() {
        assertFalse(FilmEffectsSettings().anyOn)
        assertTrue(FilmEffectsSettings(detail = DetailSettings(strength = 0.3f)).anyOn)
        assertTrue(FilmEffectsSettings(bloom = GlowSettings(opacity = 0.3f)).anyOn)
        assertTrue(FilmEffectsSettings(diffusion = DiffusionSettings(opacity = 0.3f)).anyOn)
        assertTrue(FilmEffectsSettings(halation = GlowSettings(opacity = 0.3f)).anyOn)
    }

    @Test fun lookSettingsDefaultsToEffectsOff() {
        assertFalse(LookSettings().effects.anyOn)
    }
}
