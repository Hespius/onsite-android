package io.github.hespius.onsite.ui

import androidx.compose.ui.graphics.Color
import com.materialkolor.dynamicColorScheme
import io.kotest.matchers.shouldNotBe
import org.junit.Test

class MaterialKolorSchemeTest {
    private val seed = Color(0xFFB8F28B)

    @Test
    fun generatesDarkSchemeFromSeed() {
        val scheme = dynamicColorScheme(seedColor = seed, isDark = true, isAmoled = false)

        scheme shouldNotBe null
        scheme.primary shouldNotBe scheme.surface
    }

    @Test
    fun generatesLightSchemeFromSeed() {
        val scheme = dynamicColorScheme(seedColor = seed, isDark = false, isAmoled = false)

        scheme.primary shouldNotBe scheme.surface
    }
}
