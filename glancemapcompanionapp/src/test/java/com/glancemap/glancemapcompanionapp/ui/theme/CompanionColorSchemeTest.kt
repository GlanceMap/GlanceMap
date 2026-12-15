package com.glancemap.glancemapcompanionapp.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionColorSchemeTest {
    private val schemes = mapOf("light" to LightColorScheme, "dark" to DarkColorScheme)

    @Test
    fun `no neutral colour falls back to Material's purple-grey`() =
        eachScheme { name, scheme ->
            val neutrals =
                scheme.surfaces() +
                    mapOf(
                        "outline" to scheme.outline,
                        "outlineVariant" to scheme.outlineVariant,
                        "inverseSurface" to scheme.inverseSurface,
                        "inverseOnSurface" to scheme.inverseOnSurface,
                    )
            neutrals.forEach { (role, color) ->
                assertTrue("$name $role", color.green >= color.red && color.green >= color.blue)
            }
        }

    @Test
    fun `text is readable on every surface`() =
        eachScheme { name, scheme ->
            scheme.surfaces().forEach { (role, surface) ->
                assertContrast("$name onSurface on $role", scheme.onSurface, surface, TEXT)
                assertContrast("$name onSurfaceVariant on $role", scheme.onSurfaceVariant, surface, TEXT)
            }
        }

    @Test
    fun `colours of their own are readable in both themes`() =
        eachScheme { name, scheme ->
            val dialog = scheme.surfaceContainerHigh
            val watchButton = scheme.successContainer.compositeOver(dialog)
            assertContrast("$name reachable watch", scheme.success, watchButton, TEXT)
            assertContrast("$name success", scheme.success, scheme.surface, TEXT)
            assertContrast("$name freezing level", scheme.freezingLevel, scheme.surface, TEXT)
            assertContrast("$name GPS off", scheme.gpsOff, scheme.secondaryContainer, ICON)
            assertContrast("$name night", scheme.nightShade.compositeOver(scheme.surface), scheme.surface, SHADE)
        }

    private fun eachScheme(check: (String, ColorScheme) -> Unit) = schemes.forEach(check)

    private fun ColorScheme.surfaces() =
        mapOf(
            "background" to background,
            "surface" to surface,
            "surfaceVariant" to surfaceVariant,
            "surfaceDim" to surfaceDim,
            "surfaceBright" to surfaceBright,
            "surfaceContainerLowest" to surfaceContainerLowest,
            "surfaceContainerLow" to surfaceContainerLow,
            "surfaceContainer" to surfaceContainer,
            "surfaceContainerHigh" to surfaceContainerHigh,
            "surfaceContainerHighest" to surfaceContainerHighest,
        )

    private fun assertContrast(
        what: String,
        first: Color,
        second: Color,
        minimum: Float,
    ) {
        val (dark, light) = listOf(first.luminance(), second.luminance()).sorted()
        val contrast = (light + 0.05f) / (dark + 0.05f)
        assertTrue("$what: $contrast is below $minimum", contrast >= minimum)
    }

    private companion object {
        const val TEXT = 4.5f
        const val ICON = 3f
        const val SHADE = 1.3f
    }
}
