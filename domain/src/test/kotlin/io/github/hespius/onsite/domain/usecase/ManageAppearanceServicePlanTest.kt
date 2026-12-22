package io.github.hespius.onsite.domain.usecase

import app.cash.turbine.test
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ThemeMode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class ManageAppearanceServicePlanTest {
    private val defaultSeed = ColorSource.Seed(0xFFB8F28B.toInt())
    private val companyColor = ColorSource.Seed(0xFF1E88E5.toInt())

    private fun standard() = TestEnvironment().apply { plans.plan = Plan.STANDARD }

    @Test
    fun `the preset seeds are the eight of the appearance screen, the default first`() {
        ColorSource.PRESETS shouldBe
            listOf(0xFFB8F28B, 0xFF7CC7FF, 0xFFFFB86B, 0xFFF5A3D0, 0xFFC4B5FD, 0xFF5EEAD4, 0xFFFDE047, 0xFFFCA5A5)
                .map { ColorSource.Seed(it.toInt()) }
        ColorSource.PRESETS.first() shouldBe Appearance.DEFAULT.colorSource
        ColorSource.PRESETS shouldContain defaultSeed
    }

    @Test
    fun `on standard every preset is saved and published`() =
        runTest {
            ColorSource.PRESETS.forEach { preset ->
                val env = standard()
                val chosen = Appearance(ThemeMode.LIGHT, preset)

                env.manageAppearance.save(chosen)

                env.appearances.observe().first() shouldBe chosen
                env.appearancePublisher.published shouldBe listOf(chosen)
            }
        }

    @Test
    fun `on standard the wallpaper and the theme mode are saved and published`() =
        runTest {
            val env = standard()
            val wallpaper = Appearance(ThemeMode.SYSTEM, ColorSource.Wallpaper)
            val lightPreset = Appearance(ThemeMode.LIGHT, ColorSource.PRESETS[2])

            env.manageAppearance.save(wallpaper)
            env.manageAppearance.save(lightPreset)

            env.appearances.observe().first() shouldBe lightPreset
            env.appearancePublisher.published shouldBe listOf(wallpaper, lightPreset)
            env.manageAppearance.observe().first() shouldBe lightPreset
        }

    @Test
    fun `on standard saving a company color fails and neither saves nor publishes`() =
        runTest {
            val env = standard()

            shouldThrow<IllegalStateException> { env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor)) }

            env.appearances.observe().first() shouldBe null
            env.appearancePublisher.published.shouldBeEmpty()
        }

    @Test
    fun `on standard a stored company color shows as the default color with the stored theme mode`() =
        runTest {
            val env = TestEnvironment()
            env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor))
            env.plans.plan = Plan.STANDARD

            env.manageAppearance.observe().first() shouldBe Appearance(ThemeMode.LIGHT, defaultSeed)
            env.appearances.observe().first() shouldBe Appearance(ThemeMode.LIGHT, companyColor)
        }

    @Test
    fun `the company color comes back when the plan becomes pro while observing`() =
        runTest {
            val env = TestEnvironment()
            env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor))
            env.plans.plan = Plan.STANDARD

            env.manageAppearance.observe().test {
                awaitItem() shouldBe Appearance(ThemeMode.LIGHT, defaultSeed)
                env.plans.plan = Plan.PRO
                awaitItem() shouldBe Appearance(ThemeMode.LIGHT, companyColor)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `on standard saving only another theme mode keeps the stored company color and publishes the effective one`() =
        runTest {
            val env = TestEnvironment()
            env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor))
            env.plans.plan = Plan.STANDARD
            env.appearancePublisher.published.clear()

            // The screen only knew the effective appearance, so it saves the default color with the new mode.
            env.manageAppearance.save(Appearance(ThemeMode.SYSTEM, defaultSeed))

            env.appearances.observe().first() shouldBe Appearance(ThemeMode.SYSTEM, companyColor)
            env.appearancePublisher.published shouldBe listOf(Appearance(ThemeMode.SYSTEM, defaultSeed))
            env.manageAppearance.observe().first() shouldBe Appearance(ThemeMode.SYSTEM, defaultSeed)
        }

    @Test
    fun `on standard the kept company color comes back on pro with the new theme mode`() =
        runTest {
            val env = TestEnvironment()
            env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor))
            env.plans.plan = Plan.STANDARD
            env.manageAppearance.save(Appearance(ThemeMode.SYSTEM, defaultSeed))

            env.plans.plan = Plan.PRO

            env.manageAppearance.observe().first() shouldBe Appearance(ThemeMode.SYSTEM, companyColor)
        }

    @Test
    fun `on standard saving a different preset replaces the stored company color`() =
        runTest {
            val env = TestEnvironment()
            env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor))
            env.plans.plan = Plan.STANDARD
            val chosen = Appearance(ThemeMode.LIGHT, ColorSource.PRESETS[1])

            env.manageAppearance.save(chosen)

            env.appearances.observe().first() shouldBe chosen
            env.plans.plan = Plan.PRO
            env.manageAppearance.observe().first() shouldBe chosen
        }

    @Test
    fun `on standard saving the wallpaper replaces the stored company color`() =
        runTest {
            val env = TestEnvironment()
            env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor))
            env.plans.plan = Plan.STANDARD
            val chosen = Appearance(ThemeMode.LIGHT, ColorSource.Wallpaper)

            env.manageAppearance.save(chosen)

            env.appearances.observe().first() shouldBe chosen
            env.plans.plan = Plan.PRO
            env.manageAppearance.observe().first() shouldBe chosen
        }

    @Test
    fun `on pro a company color is saved, published and observed`() =
        runTest {
            val env = TestEnvironment()
            val chosen = Appearance(ThemeMode.SYSTEM, companyColor)

            env.manageAppearance.save(chosen)

            env.appearances.observe().first() shouldBe chosen
            env.appearancePublisher.published shouldBe listOf(chosen)
            env.manageAppearance.observe().first() shouldBe chosen
        }

    @Test
    fun `publish sends the effective appearance, the default color on standard with a company color stored`() =
        runTest {
            val env = TestEnvironment()
            env.manageAppearance.save(Appearance(ThemeMode.LIGHT, companyColor))
            env.plans.plan = Plan.STANDARD
            env.appearancePublisher.published.clear()

            env.manageAppearance.publish()

            env.appearancePublisher.published shouldBe listOf(Appearance(ThemeMode.LIGHT, defaultSeed))
        }

    @Test
    fun `publish with nothing saved sends the default appearance`() =
        runTest {
            val env = standard()

            env.manageAppearance.publish()

            env.appearancePublisher.published shouldBe listOf(Appearance.DEFAULT)
        }
}
