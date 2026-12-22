package io.github.hespius.onsite.adapter.widget

import android.content.Context
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayVisit
import io.kotest.matchers.comparables.shouldBeGreaterThan
import io.kotest.matchers.comparables.shouldBeGreaterThanOrEqualTo
import io.kotest.matchers.comparables.shouldBeLessThanOrEqualTo
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * Contract for the implementer (all `internal`, package io.github.hespius.onsite.adapter.widget):
 *
 *  - `enum class WidgetStep { Compact, Medium, Regular, Tall }`, in that order.
 *  - `fun stepFor(size: DpSize): WidgetStep`: the step of the declared size Glance picks for [size].
 *  - `class WidgetMetrics(val count: TextUnit, val title: TextUnit, val footer: TextUnit, val small: TextUnit,
 *    val dayTileHeight: Dp, val dayText: TextUnit, val dayLabel: TextUnit, val segmentThickness: Dp,
 *    val verticalPadding: Dp)` and `fun metricsFor(step: WidgetStep): WidgetMetrics`.
 *    `dayLabel` is the weekday label under a tile.
 *    `small` is the week title, previous periods and secondary lines.
 *  - `fittedCount(base: TextUnit, digits: Int, ofText: String?, ofSp: Float, width: Float, scale: Float): TextUnit` and the
 *    helpers it is fed with, `ofTargetSize(step): TextUnit`, `squarePadding(step): Dp`, `largePadding(step): Dp` and
 *    `largeBodyWidth(step, withWeek: Boolean): Float`, all internal in WidgetLayouts.kt.
 *  - `WidgetTexts.previousPeriods: List<String>` (replaces `previous`) and `WidgetTexts.lastVisitShort: String?`.
 *  - `fun squareCount(step: WidgetStep): TextUnit` (WidgetLayouts.kt, task M3): the Square's base count, 34, 52, 64 and
 *    80 sp at Compact, Medium, Regular and Tall. `metricsFor(step).count` stays 34, 44, 56 and 68 for the Large layout.
 *  - `WidgetSizes.SquareMedium` (130x160), `SquareTall` (130x300), `LargeMedium` (276x160), `LargeTall` (276x300),
 *    all in `WidgetSizes.layouts` / `all`; `Square` (130x220) and `Large` (276x220) are the regular step.
 */
@RunWith(RobolectricTestRunner::class)
class WidgetStepTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val month =
        WidgetState(
            periodStart = LocalDate.of(2026, 12, 1),
            cadence = Cadence.MONTHLY,
            attended = 5,
            target = 8,
            attendedThisMonth = 5,
            lastVisit = LocalDate.of(2026, 12, 16),
            remainingWorkdays = 8,
            lastWeek = (14..18).map { DayVisit(LocalDate.of(2026, 12, it), visited = it == 16) },
            previousPeriods =
                listOf(
                    WidgetPeriodResult(LocalDate.of(2026, 11, 1), Cadence.MONTHLY, attended = 9, target = 8),
                    WidgetPeriodResult(LocalDate.of(2026, 10, 1), Cadence.MONTHLY, attended = 7, target = 8),
                ),
            canDetect = true,
            appearance = Appearance.DEFAULT,
        )

    private fun render(
        state: WidgetState,
        size: DpSize,
        check: GlanceAppWidgetUnitTest.() -> Unit,
    ) = runWidgetTest {
        setContext(context)
        setAppWidgetSize(size)
        provideComposable { WidgetContent(state) }
        check()
    }

    private fun GlanceAppWidgetUnitTest.shows(vararg texts: String) = texts.forEach { onNode(hasTextEqualTo(it)).assertExists() }

    private fun GlanceAppWidgetUnitTest.hidden(vararg texts: String) = texts.forEach { onNode(hasText(it)).assertDoesNotExist() }

    private val steps = listOf(WidgetStep.Compact, WidgetStep.Medium, WidgetStep.Regular, WidgetStep.Tall)

    // --- criterion 1: declared sizes ---

    @Test
    fun theMediumAndTallStepsAreDeclaredForBothTheSquareAndTheLargeLayout() {
        WidgetSizes.SquareMedium shouldBe DpSize(130.dp, 160.dp)
        WidgetSizes.SquareTall shouldBe DpSize(130.dp, 300.dp)
        WidgetSizes.LargeMedium shouldBe DpSize(276.dp, 160.dp)
        WidgetSizes.LargeTall shouldBe DpSize(276.dp, 300.dp)
        listOf(WidgetSizes.SquareMedium, WidgetSizes.SquareTall).forEach { WidgetSizes.layouts.getValue(it) shouldBe WidgetLayout.Square }
        listOf(WidgetSizes.LargeMedium, WidgetSizes.LargeTall).forEach { WidgetSizes.layouts.getValue(it) shouldBe WidgetLayout.Large }
    }

    @Test
    fun theExistingDeclaredSizesStay() {
        WidgetSizes.Ring shouldBe DpSize(57.dp, 51.dp)
        WidgetSizes.Wide shouldBe DpSize(130.dp, 51.dp)
        WidgetSizes.Strip shouldBe DpSize(276.dp, 51.dp)
        WidgetSizes.SquareCompact shouldBe DpSize(130.dp, 117.dp)
        WidgetSizes.Square shouldBe DpSize(130.dp, 220.dp)
        WidgetSizes.LargeCompact shouldBe DpSize(276.dp, 117.dp)
        WidgetSizes.Large shouldBe DpSize(276.dp, 220.dp)
    }

    @Test
    fun atMostSixteenSizesAreDeclaredForTheResponsiveRemoteViews() {
        WidgetSizes.all.size shouldBeLessThanOrEqualTo 16
        WidgetSizes.all.size shouldBe WidgetSizes.layouts.size
    }

    // --- criterion 2: real launcher boxes ---

    @Test
    fun aFourByTwoOnATallPhoneGetsTheLargeLayoutAtTheMediumStep() {
        listOf(DpSize(334.dp, 173.dp), DpSize(358.dp, 185.dp)).forEach { box ->
            declaredSizeFor(box) shouldBe WidgetSizes.LargeMedium
            layoutFor(box) shouldBe WidgetLayout.Large
            stepFor(box) shouldBe WidgetStep.Medium
        }
    }

    @Test
    fun aTwoByTwoOnATallPhoneGetsTheSquareLayoutAtTheMediumStep() {
        listOf(DpSize(155.dp, 173.dp), DpSize(170.dp, 185.dp)).forEach { box ->
            declaredSizeFor(box) shouldBe WidgetSizes.SquareMedium
            layoutFor(box) shouldBe WidgetLayout.Square
            stepFor(box) shouldBe WidgetStep.Medium
        }
    }

    @Test
    fun theRegularStepIsKeptForTheClassicTwoByTwoAndFourByTwo() {
        stepFor(DpSize(276.dp, 220.dp)) shouldBe WidgetStep.Regular
        stepFor(DpSize(130.dp, 220.dp)) shouldBe WidgetStep.Regular
        stepFor(DpSize(334.dp, 299.dp)) shouldBe WidgetStep.Regular
    }

    @Test
    fun aBoxFromThreeHundredHighGetsTheTallStep() {
        stepFor(DpSize(334.dp, 300.dp)) shouldBe WidgetStep.Tall
        stepFor(DpSize(358.dp, 340.dp)) shouldBe WidgetStep.Tall
        stepFor(DpSize(155.dp, 300.dp)) shouldBe WidgetStep.Tall
        layoutFor(DpSize(334.dp, 300.dp)) shouldBe WidgetLayout.Large
        layoutFor(DpSize(155.dp, 300.dp)) shouldBe WidgetLayout.Square
    }

    @Test
    fun landscapeBoxesStayCompact() {
        stepFor(DpSize(553.dp, 117.dp)) shouldBe WidgetStep.Compact
        stepFor(DpSize(269.dp, 117.dp)) shouldBe WidgetStep.Compact
        layoutFor(DpSize(553.dp, 117.dp)) shouldBe WidgetLayout.Large
        layoutFor(DpSize(269.dp, 117.dp)) shouldBe WidgetLayout.Square
    }

    @Test
    fun everyDeclaredSquareAndLargeSizeMapsToItsOwnStep() {
        stepFor(WidgetSizes.SquareCompact) shouldBe WidgetStep.Compact
        stepFor(WidgetSizes.LargeCompact) shouldBe WidgetStep.Compact
        stepFor(WidgetSizes.SquareMedium) shouldBe WidgetStep.Medium
        stepFor(WidgetSizes.LargeMedium) shouldBe WidgetStep.Medium
        stepFor(WidgetSizes.Square) shouldBe WidgetStep.Regular
        stepFor(WidgetSizes.Large) shouldBe WidgetStep.Regular
        stepFor(WidgetSizes.SquareTall) shouldBe WidgetStep.Tall
        stepFor(WidgetSizes.LargeTall) shouldBe WidgetStep.Tall
    }

    // --- criterion 3: content at 334x173 ---

    @Test
    fun theFourByTwoOnATallPhoneShowsLastWeekAndThePreviousPeriods() =
        render(month, DpSize(334.dp, 173.dp)) {
            shows("Last week", "Mon", "Tue", "Wed", "Thu", "Fri", "14", "15", "16", "17", "18")
            shows("November 9/8 ✓", "October 7/8")
            shows("December", "5", "of 8")
        }

    @Test
    fun aMetGoalOnTheMediumFourByTwoStillShowsItsCountAndTheGoalMetText() =
        render(
            month.copy(periodStart = LocalDate.of(2026, 11, 1), attended = 9, target = 8, remainingWorkdays = 0),
            DpSize(334.dp, 173.dp),
        ) {
            shows("November", "9", "of 8", "Goal met")
            shows("Last week", "November 9/8 ✓", "October 7/8")
        }

    @Test
    fun theTwoByTwoOnATallPhoneShowsTheCountAndWhatIsLeft() =
        render(month, DpSize(155.dp, 173.dp)) {
            shows("December", "5", "of 8", "3 to go", "Last: Dec 16")
            hidden("Last visit: Wed, Dec 16")
        }

    // --- criterion 4: metrics grow with the height ---

    private fun metrics() = steps.map { metricsFor(it) }

    @Test
    fun textAndTileSizesNeverShrinkAsTheHeightGrows() {
        metrics().zipWithNext().forEach { (smaller, larger) ->
            larger.count.value shouldBeGreaterThanOrEqual smaller.count.value
            larger.title.value shouldBeGreaterThanOrEqual smaller.title.value
            larger.footer.value shouldBeGreaterThanOrEqual smaller.footer.value
            larger.small.value shouldBeGreaterThanOrEqual smaller.small.value
            larger.dayTileHeight.value shouldBeGreaterThanOrEqual smaller.dayTileHeight.value
            larger.dayText.value shouldBeGreaterThanOrEqual smaller.dayText.value
            larger.segmentThickness.value shouldBeGreaterThanOrEqual smaller.segmentThickness.value
        }
    }

    @Test
    fun theCountAndTheDayTileAreStrictlyLargerAtTheMediumStepThanAtTheCompactOne() {
        metricsFor(WidgetStep.Medium).count.value shouldBeGreaterThan metricsFor(WidgetStep.Compact).count.value
        metricsFor(WidgetStep.Medium).dayTileHeight.value shouldBeGreaterThan metricsFor(WidgetStep.Compact).dayTileHeight.value
    }

    @Test
    fun theCountAndTheDayTileAreStrictlyLargerAtTheTallStepThanAtTheRegularOne() {
        metricsFor(WidgetStep.Tall).count.value shouldBeGreaterThan metricsFor(WidgetStep.Regular).count.value
        metricsFor(WidgetStep.Tall).dayTileHeight.value shouldBeGreaterThan metricsFor(WidgetStep.Regular).dayTileHeight.value
    }

    @Test
    fun theDayTileIsAboutThirtySixDpHighAtTheRegularStep() {
        val tile = metricsFor(WidgetStep.Regular).dayTileHeight.value
        (tile in 32f..40f) shouldBe true
    }

    /**
     * A tile's width is fluid: a fifth of the week panel minus 2dp each side. At the narrowest Large box (276 wide, paddings
     * of at most 14, 1dp divider, two 8dp gaps) the panel is 115.5dp, so a tile is 19.1dp wide. A two-digit bold number
     * is about 0.6 x its sp size per digit and must fit.
     */
    @Test
    fun aTwoDigitDayNumberFitsTheNarrowestDayTileAtEveryStep() {
        val panelWidth = (276f - 2 * 14f - 1f - 2 * 8f) / 2
        val tileWidth = panelWidth / 5 - 4f
        steps.forEach { step ->
            (2 * 0.6f * metricsFor(step).dayText.value) shouldBeLessThanOrEqualTo tileWidth
        }
    }

    // --- criterion 5: the content of each step fits its declared height ---

    private val lineFactor = 1.3f
    private val minGap = 4f
    private val tileLabelGap = 2f

    private fun line(sp: Float) = lineFactor * sp

    private fun Dp.v() = value

    /**
     * The room kept between the title, count, bar and footer: three [minGap]s, except at Compact where the spacers
     * above the count and below the bar collapse (they are weights with no minimum) and only the 4dp above the bar stays.
     */
    private fun gaps(step: WidgetStep) = if (step == WidgetStep.Compact) minGap else 3 * minGap

    /** Left half of the Large layout: title, count, segment bar and one footer line, with the [gaps] between. */
    private fun stateBodyHeight(step: WidgetStep): Float {
        val m = metricsFor(step)
        return 2 * m.verticalPadding.v() + line(m.title.value) + line(m.count.value) + m.segmentThickness.v() + line(m.footer.value) + gaps(step)
    }

    /** Right half of the Large layout: week title, tile row with day labels, and (from Medium) two lines of previous periods. */
    private fun weekPanelHeight(step: WidgetStep): Float {
        val m = metricsFor(step)
        val previous = if (step == WidgetStep.Compact) 0f else minGap + 2 * line(m.small.value)
        return 2 * m.verticalPadding.v() + line(m.small.value) + minGap + m.dayTileHeight.v() + tileLabelGap + line(m.dayLabel.value) + previous
    }

    @Test
    fun theLargeContentOfEachStepFitsItsDeclaredHeight() {
        mapOf(
            WidgetStep.Compact to 117f,
            WidgetStep.Medium to 160f,
            WidgetStep.Regular to 220f,
            WidgetStep.Tall to 300f,
        ).forEach { (step, height) ->
            stateBodyHeight(step) shouldBeLessThanOrEqualTo height
            weekPanelHeight(step) shouldBeLessThanOrEqualTo height
        }
    }

    // --- weekday labels ---

    @Test
    fun theWeekdayLabelNeverGoesBelowNineSp() {
        steps.forEach { metricsFor(it).dayLabel.value shouldBeGreaterThanOrEqualTo 9f }
    }

    /** "Mon" in the regular weight is about 2.0em; the narrowest column is 115.5 / 5 = 23.1dp, at a 1.15 font scale. */
    @Test
    fun theWeekdayLabelFitsTheNarrowestColumnAtFontScaleOnePointOneFive() {
        steps.forEach { step ->
            (2.0f * metricsFor(step).dayLabel.value * 1.15f) shouldBeLessThanOrEqualTo 23.1f
        }
    }

    // --- M3: the Square's own count ---

    @Test
    fun theSquareCountIsThirtyFourFiftyTwoSixtyFourAndEightySpAtCompactMediumRegularAndTall() {
        steps.map { squareCount(it).value } shouldBe listOf(34f, 52f, 64f, 80f)
    }

    @Test
    fun theLargeMetricsKeepTheirCounts() {
        steps.map { metricsFor(it).count.value } shouldBe listOf(34f, 44f, 56f, 68f)
    }

    @Test
    fun theSquareCountNeverShrinksAsTheStepGrows() {
        steps.map { squareCount(it).value }.zipWithNext().forEach { (a, b) -> b shouldBeGreaterThanOrEqual a }
    }

    // --- the fitted count never shrinks as the step grows ---

    private data class Body(
        val name: String,
        val width: (WidgetStep) -> Float,
    )

    // The Square no longer uses fittedCount: WidgetTightSquareTest checks the sizes it draws.
    private val bodies = listOf(Body("Large with week") { largeBodyWidth(it, withWeek = true) })

    private fun fittedSizes(
        body: Body,
        attended: String,
        ofText: String,
        scale: Float,
    ): List<Float> =
        steps.map { step ->
            fittedCount(metricsFor(step).count, attended.length, ofText, ofTargetSize(step).value, body.width(step), scale).value
        }

    private fun assertNeverShrinks(
        attended: String,
        ofText: String,
    ) {
        val shrinking =
            bodies.flatMap { body ->
                listOf(1f, 1.3f).mapNotNull { scale ->
                    val sizes = fittedSizes(body, attended, ofText, scale)
                    "${body.name} '$attended $ofText' at font scale $scale: $sizes".takeIf { sizes.zipWithNext().any { (a, b) -> b < a } }
                }
            }
        shrinking shouldBe emptyList()
    }

    @Test
    fun theFittedCountOfOneAndTwoDigitsNeverShrinksAsTheStepGrowsInEnglish() {
        assertNeverShrinks("5", "of 8")
        assertNeverShrinks("12", "of 16")
    }

    @Test
    fun theFittedCountOfOneAndTwoDigitsNeverShrinksAsTheStepGrowsInPortuguese() {
        assertNeverShrinks("5", "de 8")
        assertNeverShrinks("12", "de 16")
    }

    private infix fun Float.shouldBeGreaterThanOrEqual(other: Float) = (this >= other) shouldBe true
}
