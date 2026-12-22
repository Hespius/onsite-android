package io.github.hespius.onsite.adapter.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.ThemeMode
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Contract for the implementer (all `internal` in package io.github.hespius.onsite.adapter.widget):
 *
 *  - `object WidgetSizes { val Ring: DpSize; val Wide: DpSize; val Strip: DpSize; val Square: DpSize; val Large: DpSize }`
 *    the five Responsive sizes (1x1, 2x1, 4x1, 2x2, 4x2). OnsiteWidget.sizeMode is Responsive(these five).
 *  - `@Composable fun WidgetContent(state: WidgetState?)` picks the layout from LocalSize.current (one of WidgetSizes).
 *  - `data class WidgetPalette(val background: Color, val onBackground: Color, val accent: Color, ...)` and
 *    `fun widgetColors(appearance: Appearance, isSystemDark: Boolean): WidgetPalette`.
 *  - `fun widgetTapUri(state: WidgetState?): String?`: deep link a tap opens; null means just open the app.
 *
 * Expected texts are English (default Robolectric locale); the pt tests use the pt resources.
 */
@RunWith(RobolectricTestRunner::class)
class WidgetLayoutTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val december = LocalDate.of(2026, 12, 1)

    private val month =
        WidgetState(
            periodStart = december,
            cadence = Cadence.MONTHLY,
            attended = 5,
            target = 8,
            attendedThisMonth = 5,
            lastVisit = LocalDate.of(2026, 12, 16),
            remainingWorkdays = 8,
            lastWeek = (14..18).map { DayVisit(LocalDate.of(2026, 12, it), visited = it == 16) },
            canDetect = true,
            appearance = Appearance.DEFAULT,
        ).withMonth()

    private fun render(
        state: WidgetState?,
        size: DpSize,
        check: androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest.() -> Unit,
    ) = runWidgetTest {
        setContext(context)
        setAppWidgetSize(size)
        provideComposable { WidgetContent(state) }
        check()
    }

    private fun androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest.shows(vararg texts: String) =
        texts.forEach { onNode(hasTextEqualTo(it)).assertExists() }

    private fun androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest.hidden(vararg texts: String) =
        texts.forEach { onNode(hasText(it)).assertDoesNotExist() }

    // --- sizes ---

    @Test
    fun theOneByOneWidgetShowsOnlyTheCountInsideTheRing() =
        render(month, WidgetSizes.Ring) {
            shows("5/8")
            hidden("December", "3 to go", "Last visit: Wed, Dec 16")
        }

    @Test
    fun theTwoByOneWidgetShowsCountMonthAndWhatIsLeft() =
        render(month, WidgetSizes.Wide) {
            shows("5 / 8", "December", "3 to go")
            hidden("Last visit: Wed, Dec 16", "Last week")
        }

    @Test
    fun theFourByOneStripAddsWorkdaysAndTheLastVisit() =
        render(month, WidgetSizes.Strip) {
            shows("5 / 8", "3 to go in December", "8 workdays", "Last visit: Wed, Dec 16")
            hidden("Last week")
        }

    @Test
    fun theTwoByTwoWidgetShowsMonthBigCountRemainingAndLastVisit() =
        render(month, WidgetSizes.Square) {
            shows("December", "5", "of 8", "3 to go", "Last: Dec 16")
            hidden("Last week", "Last visit: Wed, Dec 16")
        }

    @Test
    fun theFourByTwoWidgetShowsTheMonthInsteadOfLastWeekAndThePreviousPeriods() =
        render(month, WidgetSizes.Large) {
            shows("December", "of 8", "3 to go", "8 workdays")
            shows("1", "14", "16", "18", "30", "31")
            hidden("Last week", "Mon", "Tue", "November 9/8", "October 7/8", "3 to go · 8 workdays")
        }

    @Test
    fun theFourByTwoFromTheMediumStepUpShowsTheMonthAtEveryDeclaredSize() {
        val sizes =
            listOf(WidgetSizes.LargeMedium, WidgetSizes.Large, WidgetSizes.LargeTall, DpSize(320.dp, 160.dp), DpSize(320.dp, 220.dp), DpSize(320.dp, 300.dp))
        sizes.forEach { size ->
            render(month, size) {
                shows("December", "of 8", "3 to go", "8 workdays", "1", "16", "31")
                hidden("Last week", "November 9/8")
            }
        }
    }

    @Test
    fun theCompactFourByTwoStillShowsLastWeekAndNoMonth() {
        listOf(WidgetSizes.LargeCompact, DpSize(553.dp, 117.dp)).forEach { size ->
            render(month, size) {
                shows("Last week", "Mon", "Tue", "Wed", "Thu", "Fri", "14", "15", "16", "17", "18")
                hidden("31", "30", "November 9/8", "October 7/8")
            }
        }
    }

    @Test
    fun aMetGoalOnTheFourByTwoFromMediumUpSaysGoalMetAndKeepsTheMonth() =
        listOf(WidgetSizes.LargeMedium, WidgetSizes.Large, DpSize(320.dp, 160.dp)).forEach { size ->
            render(month.copy(attended = 8, attendedThisMonth = 8, remainingWorkdays = 0).withMonth(), size) {
                shows("December", "of 8", "Goal met", "31")
                hidden("to go", "workday")
            }
        }

    @Test
    fun theWeeklyGoalOnTheFourByTwoSaysThisWeekAndStillShowsTheCalendarMonth() =
        listOf(WidgetSizes.LargeMedium, DpSize(320.dp, 160.dp), WidgetSizes.Large).forEach { size ->
            render(
                month.copy(periodStart = LocalDate.of(2026, 12, 14), cadence = Cadence.WEEKLY, attended = 2, target = 3, attendedThisMonth = 7).withMonth(),
                size,
            ) {
                shows("This week", "of 3", "1 to go", "1", "16", "31")
                hidden("December", "Last week")
            }
        }

    @Test
    fun withoutAGoalTheFourByTwoCountsVisitsInvitesToSetOneAndShowsTheMonth() =
        listOf(WidgetSizes.LargeMedium, DpSize(320.dp, 160.dp), WidgetSizes.Large).forEach { size ->
            render(month.copy(target = null), size) {
                shows("visits this month", "Set goal →", "16", "31")
                hidden("of 8", "to go")
            }
        }

    @Test
    fun whenDetectionStoppedTheFourByTwoSaysSoAndStillShowsTheMonth() =
        listOf(WidgetSizes.LargeMedium, DpSize(320.dp, 160.dp), WidgetSizes.Large, WidgetSizes.LargeTall).forEach { size ->
            render(month.copy(canDetect = false), size) {
                shows("Detection stopped", "16", "31")
                hidden("Last week", "3 to go")
            }
        }

    @Test
    fun withAnEmptyMonthTheFourByTwoShowsNoMonthAndNoLastWeek() =
        listOf(WidgetSizes.LargeMedium, DpSize(320.dp, 160.dp), WidgetSizes.Large).forEach { size ->
            render(month.copy(month = emptyList(), today = null), size) {
                shows("December", "5", "of 8", "3 to go", "8 workdays")
                hidden("Last week", "31", "30")
            }
        }

    @Test
    fun theFourByTwoDescriptionDoesNotChange() =
        listOf(WidgetSizes.Large, DpSize(320.dp, 160.dp), WidgetSizes.LargeCompact).forEach { size ->
            render(month, size) { onNode(hasContentDescription("5 of 8 visits in December, 3 to go")).assertExists() }
        }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun theFourByTwoMonthLayoutIsTranslatedToPortuguese() =
        render(month, DpSize(320.dp, 160.dp)) {
            shows("Dezembro", "de 8", "faltam 3", "8 dias úteis", "31")
            hidden("Semana passada")
        }

    @Test
    fun withoutAVisitTheLastVisitLineIsOmitted() =
        render(month.copy(lastVisit = null), WidgetSizes.Square) {
            shows("5", "of 8")
            hidden("Last visit: Wed, Dec 16")
        }

    @Test
    fun beforeTheFirstSnapshotEverySizeAsksToOpenTheApp() {
        listOf(WidgetSizes.Ring, WidgetSizes.Wide, WidgetSizes.Strip, WidgetSizes.Square, WidgetSizes.Large).forEach { size ->
            render(null, size) { shows("Open Onsite to start") }
        }
    }

    // --- states ---

    @Test
    fun aMetGoalSaysSoInPlaceOfWhatIsLeft() =
        render(
            month.copy(periodStart = LocalDate.of(2026, 11, 1), attended = 9, target = 8, remainingWorkdays = 0),
            WidgetSizes.Square,
        ) {
            shows("November", "9", "of 8", "Goal met")
            hidden("0 to go")
        }

    @Test
    fun aMetGoalSaysGoalMetAtEveryStepOfTheSquare() {
        val squares = listOf(WidgetSizes.SquareCompact, WidgetSizes.SquareMedium, WidgetSizes.Square, WidgetSizes.SquareTall)
        listOf(8, 9).forEach { attended ->
            squares.forEach { size ->
                render(month.copy(attended = attended, target = 8, remainingWorkdays = 0), size) {
                    shows("$attended", "of 8", "Goal met")
                    hidden("to go")
                }
            }
        }
    }

    @Test
    fun aMetGoalOnTheLargeLayoutAtTheCompactStepStillSaysGoalMet() =
        render(month.copy(attended = 8, target = 8, remainingWorkdays = 0), WidgetSizes.LargeCompact) {
            shows("8", "of 8", "Goal met")
        }

    @Test
    fun withoutAGoalTheWidgetCountsVisitsAndInvitesToSetOne() =
        render(month.copy(target = null), WidgetSizes.Square) {
            shows("5", "visits this month", "Set goal →")
            hidden("of 8")
        }

    @Test
    fun withoutAGoalAnyTapGoesToTheGoalSettings() {
        widgetTapUri(month.copy(target = null)) shouldBe "onsite://settings/goals"
        render(month.copy(target = null), WidgetSizes.Square) { onNode(androidx.glance.testing.unit.hasClickAction()).assertExists() }
    }

    @Test
    fun whenDetectionStoppedTheWidgetSaysVisitsAreNotCounted() =
        render(month.copy(canDetect = false), WidgetSizes.Square) {
            shows("Detection stopped", "5", "of 8", "Visits are not being counted. Tap to fix.")
        }

    @Test
    fun whenDetectionStoppedTheTapGoesToTheDetectionSettings() {
        widgetTapUri(month.copy(canDetect = false)) shouldBe "onsite://settings/detection"
        render(month.copy(canDetect = false), WidgetSizes.Square) { onNode(androidx.glance.testing.unit.hasClickAction()).assertExists() }
    }

    @Test
    fun detectionStoppedWinsOverMissingGoalForTheTap() {
        widgetTapUri(month.copy(canDetect = false, target = null)) shouldBe "onsite://settings/detection"
    }

    @Test
    fun aHealthyWidgetWithAGoalJustOpensTheApp() {
        widgetTapUri(month) shouldBe null
        widgetTapUri(null) shouldBe null
    }

    @Test
    fun theWeeklyGoalShowsThisWeekRemainingAndTheMonthTotal() =
        render(
            month.copy(periodStart = LocalDate.of(2026, 12, 14), cadence = Cadence.WEEKLY, attended = 2, target = 3, attendedThisMonth = 7),
            WidgetSizes.Square,
        ) {
            shows("This week", "2", "of 3", "1 to go", "7 visits this month")
        }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun theMonthlyTwoByTwoIsTranslatedToPortuguese() =
        render(month, WidgetSizes.Square) {
            shows("Dezembro", "5", "de 8", "faltam 3")
        }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun theStatesAreTranslatedToPortuguese() {
        render(month.copy(target = null), WidgetSizes.Square) { shows("idas neste mês", "Definir meta →") }
        render(month.copy(canDetect = false), WidgetSizes.Square) { shows("Detecção parada") }
        render(month.copy(attended = 8, target = 8), WidgetSizes.Square) { shows("Meta batida") }
        render(
            month.copy(periodStart = LocalDate.of(2026, 12, 14), cadence = Cadence.WEEKLY, attended = 2, target = 3),
            WidgetSizes.Square,
        ) { shows("Esta semana", "falta 1") }
    }

    // --- the short last visit (M5: the previous periods are gone, see WidgetStateTest) ---

    @Test
    fun theLastVisitHasALongFormForTheStripAndTheDescriptionAndAShortOneForTheTwoByTwo() {
        val texts = WidgetTexts(context, month)

        texts.lastVisit shouldBe "Last visit: Wed, Dec 16"
        texts.lastVisitShort shouldBe "Last: Dec 16"
        WidgetTexts(context, month.copy(lastVisit = null)).lastVisitShort shouldBe null
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun theTwoByTwoShowsTheShortLastVisitInPortuguese() {
        WidgetTexts(context, month).lastVisitShort shouldBe "Última: 16 de dez."
        render(month, DpSize(155.dp, 173.dp)) {
            shows("Última: 16 de dez.")
            hidden("Última ida")
        }
    }

    // --- theme ---

    @Test
    fun aForcedDarkThemeStaysDarkWhenTheSystemIsLight() {
        val palette = widgetColors(Appearance(ThemeMode.DARK, ColorSource.Seed(0xFFB8F28B.toInt())), isSystemDark = false)

        palette.background.luminance() shouldBeLessThan 0.2f
        palette.onBackground.luminance() shouldBeGreaterThan 0.6f
    }

    @Test
    fun aForcedLightThemeStaysLightWhenTheSystemIsDark() {
        val palette = widgetColors(Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFFB8F28B.toInt())), isSystemDark = true)

        palette.background.luminance() shouldBeGreaterThan 0.6f
        palette.onBackground.luminance() shouldBeLessThan 0.2f
    }

    @Test
    fun theSystemThemeFollowsTheSystemMode() {
        val appearance = Appearance(ThemeMode.SYSTEM, ColorSource.Seed(0xFFB8F28B.toInt()))

        widgetColors(appearance, isSystemDark = true).background.luminance() shouldBeLessThan 0.2f
        widgetColors(appearance, isSystemDark = false).background.luminance() shouldBeGreaterThan 0.6f
    }

    @Test
    fun theDefaultDarkAppearanceUsesTheDesignTokens() {
        val palette = widgetColors(Appearance.DEFAULT, isSystemDark = false)

        palette.background shouldBe Color(0xFF0E1211)
        palette.accent shouldBe Color(0xFFB8F28B)
    }

    @Test
    fun anotherSeedChangesTheAccent() {
        val lime = widgetColors(Appearance.DEFAULT, isSystemDark = true).accent
        val blue = widgetColors(Appearance(ThemeMode.DARK, ColorSource.Seed(0xFF7CC7FF.toInt())), isSystemDark = true).accent

        (lime == blue) shouldBe false
    }

    // --- real launcher sizes ---

    /** What Glance Responsive does: the largest declared size that fits, else the smallest declared one. */
    private fun glanceSelects(
        available: DpSize,
        declared: Collection<DpSize>,
    ): DpSize =
        declared
            .filter { it.width <= available.width && it.height <= available.height }
            .maxByOrNull { it.width.value * it.height.value }
            ?: declared.minBy { it.width.value * it.height.value }

    private val realSizes =
        listOf(
            Triple("portrait 1x1", DpSize(57.dp, 102.dp), WidgetLayout.Ring),
            Triple("portrait 2x1", DpSize(130.dp, 102.dp), WidgetLayout.Wide),
            Triple("portrait 4x1", DpSize(276.dp, 102.dp), WidgetLayout.Strip),
            Triple("portrait 2x2", DpSize(130.dp, 220.dp), WidgetLayout.Square),
            Triple("portrait 4x2", DpSize(276.dp, 220.dp), WidgetLayout.Large),
            Triple("landscape 2x1", DpSize(269.dp, 51.dp), WidgetLayout.Wide),
            Triple("landscape 2x2", DpSize(269.dp, 117.dp), WidgetLayout.Square),
            Triple("landscape 4x2", DpSize(553.dp, 117.dp), WidgetLayout.Large),
            Triple("tall phone 4x2", DpSize(357.dp, 185.dp), WidgetLayout.Large),
            Triple("tall phone 4x2 narrow", DpSize(300.dp, 173.dp), WidgetLayout.Large),
            Triple("tall phone 4x2 high", DpSize(357.dp, 285.dp), WidgetLayout.Large),
            Triple("tall phone 2x2", DpSize(155.dp, 173.dp), WidgetLayout.Square),
        )

    @Test
    fun theLayoutIsChosenForTheSizeTheLauncherReallyOffers() {
        realSizes.forEach { (name, size, expected) ->
            layoutFor(size) shouldBe expected
            name shouldBe name
        }
    }

    @Test
    fun theDeclaredResponsiveSizesLetGlanceReachEveryLayoutOnRealLaunchers() {
        realSizes.forEach { (name, available, expected) ->
            val selected = glanceSelects(available, WidgetSizes.all)
            "$name -> ${layoutFor(selected)}" shouldBe "$name -> $expected"
        }
    }

    @Test
    fun theDefaultTwoByTwoInPortraitShowsTheSquareLayoutNotTheRing() =
        render(month, DpSize(130.dp, 220.dp)) {
            shows("Last: Dec 16", "of 8")
            hidden("Last week", "5/8", "Last visit: Wed, Dec 16")
        }

    @Test
    fun portraitTwoByOneShowsTheWideLayout() =
        render(month, DpSize(130.dp, 102.dp)) {
            shows("5 / 8", "3 to go")
            hidden("5/8", "8 workdays")
        }

    @Test
    fun portraitFourByOneShowsTheStrip() =
        render(month, DpSize(276.dp, 102.dp)) { shows("8 workdays", "Last visit: Wed, Dec 16") }

    @Test
    fun portraitFourByTwoShowsTheMonthInsteadOfLastWeek() =
        render(month, DpSize(276.dp, 220.dp)) {
            shows("December", "3 to go", "8 workdays", "31")
            hidden("Last week", "November 9/8 ✓", "October 7/8")
        }

    @Test
    fun landscapeTwoByOneShowsTheWideLayout() =
        render(month, DpSize(269.dp, 51.dp)) { shows("5 / 8", "3 to go") }

    @Test
    fun landscapeTwoByTwoShowsTheSquareLayout() =
        render(month, DpSize(269.dp, 117.dp)) {
            shows("Last: Dec 16", "of 8")
            hidden("Last visit: Wed, Dec 16")
        }

    @Test
    fun landscapeFourByTwoShowsLastWeek() =
        render(month, DpSize(553.dp, 117.dp)) { shows("Last week") }

    // --- wording and accessibility ---

    @Test
    fun oneVisitWithoutAGoalReadsInTheSingular() =
        render(month.copy(target = null, attended = 1, attendedThisMonth = 1), WidgetSizes.Square) {
            shows("1", "visit this month")
            hidden("visits this month")
        }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun oneVisitWithoutAGoalReadsInTheSingularInPortuguese() =
        render(month.copy(target = null, attended = 1, attendedThisMonth = 1), WidgetSizes.Square) {
            shows("1", "ida neste mês")
            hidden("idas neste mês")
        }

    @Test
    fun theWidgetDescribesItsProgressInOneSentenceForScreenReaders() =
        render(month, WidgetSizes.Ring) {
            onNode(hasContentDescription("5 of 8")).assertExists()
        }

    @Test
    fun theDescriptionAlsoCoversTheLargestLayout() =
        render(month, WidgetSizes.Large) {
            onNode(hasContentDescription("5 of 8")).assertExists()
        }

    @Test
    fun detectionStoppedIsNotShownByColourAloneAtTheSmallSizes() {
        listOf(WidgetSizes.Ring, WidgetSizes.Wide, WidgetSizes.Strip).forEach { size ->
            render(month.copy(canDetect = false), size) {
                onNode(
                    hasText("Detection stopped").or(hasContentDescription("Detection stopped")),
                ).assertExists()
            }
        }
    }
}
