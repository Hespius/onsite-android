package io.github.hespius.onsite.domain.usecase

import app.cash.turbine.test
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class ManageAppearanceServiceTest {
    private val default = Appearance(ThemeMode.DARK, ColorSource.Seed(0xFFB8F28B.toInt()))

    @Test
    fun `observing with nothing saved emits the default dark appearance`() =
        runTest {
            val env = TestEnvironment()

            env.manageAppearance.observe().test {
                awaitItem() shouldBe default
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `saving persists the appearance and observe emits it`() =
        runTest {
            val env = TestEnvironment()
            val chosen = Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFF1E88E5.toInt()))

            env.manageAppearance.observe().test {
                awaitItem() shouldBe default
                env.manageAppearance.save(chosen)
                awaitItem() shouldBe chosen
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `saving publishes the saved appearance to the widget`() =
        runTest {
            val env = TestEnvironment()
            val chosen = Appearance(ThemeMode.SYSTEM, ColorSource.Seed(0xFFE53935.toInt()))

            env.manageAppearance.save(chosen)

            env.appearancePublisher.published shouldBe listOf(chosen)
        }

    @Test
    fun `the wallpaper color source round-trips`() =
        runTest {
            val env = TestEnvironment()
            val chosen = Appearance(ThemeMode.SYSTEM, ColorSource.Wallpaper)

            env.manageAppearance.save(chosen)

            env.manageAppearance.observe().test {
                awaitItem() shouldBe chosen
                cancelAndIgnoreRemainingEvents()
            }
            env.appearancePublisher.published shouldBe listOf(chosen)
        }

    @Test
    fun `a seed color with transparency is rejected`() {
        shouldThrow<IllegalArgumentException> { ColorSource.Seed(0x80B8F28B.toInt()) }
    }
}
