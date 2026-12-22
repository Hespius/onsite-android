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
import io.kotest.matchers.collections.shouldContain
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
 *    val dayText: TextUnit, val dayLabel: TextUnit, val segmentThickness: Dp,
 *    val verticalPadding: Dp)` and `fun metricsFor(step: WidgetStep): WidgetMetrics`.
 *    `dayLabel` is the weekday label under a tile.
 *    `small` is the week title and the secondary lines.
 *  - `fittedCount(base: TextUnit, digits: Int, ofText: String?, ofSp: Float, width: Float, scale: Float): TextUnit` and the
 *    helpers it is fed with, `ofTargetSize(step): TextUnit`, `squarePadding(step): Dp`, `largePadding(step): Dp` and
 *    `largeBodyWidth(step, withWeek: Boolean): Float`, all internal in WidgetLayouts.kt.
 *  - `WidgetTexts.lastVisitShort: String?` (M5: `WidgetTexts.previousPeriods` and `WidgetPeriodResult` are gone).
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
            canDetect = true,
            appearance = Appearance.DEFAULT,
        ).withMonth()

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

    // --- M5: three wider declared sizes for the Large layout (14 in total) ---

    @Test
    fun theLargeLayoutDeclaresThreeWiderSizesAndFourteenSizesInAll() {
        val wide = listOf(DpSize(320.dp, 160.dp), DpSize(320.dp, 220.dp), DpSize(320.dp, 300.dp))
        wide.forEach {
            WidgetSizes.all shouldContain it
            WidgetSizes.layouts.getValue(it) shouldBe WidgetLayout.Large
        }
        WidgetSizes.all.size shouldBe 14
        stepFor(wide[0]) shouldBe WidgetStep.Medium
        stepFor(wide[1]) shouldBe WidgetStep.Regular
        stepFor(wide[2]) shouldBe WidgetStep.Tall
    }

    @Test
    fun theNarrowLargeSizesStayDeclared() {
        listOf(WidgetSizes.LargeCompact, WidgetSizes.LargeMedium, WidgetSizes.Large, WidgetSizes.LargeTall).forEach { WidgetSizes.all shouldContain it }
    }

    // --- criterion 2: real launcher boxes ---

    @Test
    fun aFourByTwoOnATallPhoneGetsTheLargeLayoutAtTheMediumStepAtTheWiderDeclaredSize() {
        listOf(DpSize(357.dp, 185.dp), DpSize(334.dp, 173.dp), DpSize(358.dp, 185.dp)).forEach { box ->
            declaredSizeFor(box) shouldBe DpSize(320.dp, 160.dp)
            layoutFor(box) shouldBe WidgetLayout.Large
            stepFor(box) shouldBe WidgetStep.Medium
        }
    }

    @Test
    fun aNarrowerFourByTwoKeepsTheNarrowDeclaredSize() {
        declaredSizeFor(DpSize(300.dp, 173.dp)) shouldBe DpSize(276.dp, 160.dp)
        declaredSizeFor(DpSize(319.dp, 160.dp)) shouldBe WidgetSizes.LargeMedium
        declaredSizeFor(DpSize(319.dp, 300.dp)) shouldBe WidgetSizes.LargeTall
        declaredSizeFor(DpSize(276.dp, 220.dp)) shouldBe WidgetSizes.Large
    }

    @Test
    fun aTallFourByTwoGetsTheWiderRegularAndTallDeclaredSizes() {
        declaredSizeFor(DpSize(357.dp, 285.dp)) shouldBe DpSize(320.dp, 220.dp)
        declaredSizeFor(DpSize(357.dp, 220.dp)) shouldBe DpSize(320.dp, 220.dp)
        declaredSizeFor(DpSize(357.dp, 300.dp)) shouldBe DpSize(320.dp, 300.dp)
        declaredSizeFor(DpSize(400.dp, 400.dp)) shouldBe DpSize(320.dp, 300.dp)
        stepFor(DpSize(357.dp, 285.dp)) shouldBe WidgetStep.Regular
        stepFor(DpSize(357.dp, 300.dp)) shouldBe WidgetStep.Tall
    }

    @Test
    fun aBoxJustUnderTheWiderSizeKeepsTheCompactStepWhenItIsShort() {
        declaredSizeFor(DpSize(320.dp, 159.dp)) shouldBe WidgetSizes.LargeCompact
        declaredSizeFor(DpSize(553.dp, 117.dp)) shouldBe WidgetSizes.LargeCompact
        declaredSizeFor(DpSize(357.dp, 117.dp)) shouldBe WidgetSizes.LargeCompact
        stepFor(DpSize(553.dp, 117.dp)) shouldBe WidgetStep.Compact
        stepFor(DpSize(357.dp, 117.dp)) shouldBe WidgetStep.Compact
        layoutFor(DpSize(357.dp, 117.dp)) shouldBe WidgetLayout.Large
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

    // --- criterion 3: content at 334x173 and 357x185 (M5: the month replaces last week and the previous periods) ---

    private val tallPhoneBoxes = listOf(DpSize(334.dp, 173.dp), DpSize(357.dp, 185.dp))

    @Test
    fun theFourByTwoOnATallPhoneShowsTheMonthWhatIsLeftAndTheWorkdaysAndNoLastWeek() =
        tallPhoneBoxes.forEach { box ->
            render(month, box) {
                shows("December", "of 8", "3 to go", "8 workdays")
                shows("1", "16", "30", "31")
                hidden("Last week", "November 9/8", "October 7/8", "3 to go · 8 workdays")
            }
        }

    @Test
    fun aMetGoalOnTheMediumFourByTwoShowsGoalMetAndTheMonthAndNoPreviousPeriods() =
        listOf(8, 9).forEach { attended ->
            tallPhoneBoxes.forEach { box ->
                render(month.copy(attended = attended, attendedThisMonth = attended, remainingWorkdays = 0).withMonth(), box) {
                    shows("December", "of 8", "Goal met", "31")
                    hidden("Last week", "to go", "November 9/8")
                }
            }
        }

    @Test
    fun withNoWorkdaysLeftTheFooterHasOnlyTheFirstLine() =
        tallPhoneBoxes.forEach { box ->
            render(month.copy(remainingWorkdays = 0), box) {
                shows("3 to go")
                hidden("workday")
            }
        }

    @Test
    fun oneWorkdayLeftReadsInTheSingular() =
        render(month.copy(remainingWorkdays = 1), DpSize(357.dp, 185.dp)) {
            shows("3 to go", "1 workday")
            hidden("1 workdays")
        }

    @Test
    fun aMonthSavedByAnEarlierVersionHasNoMonthSoTheTextsTakeTheWholeWidthAndNothingIsDrawnInItsPlace() =
        tallPhoneBoxes.forEach { box ->
            render(month.copy(month = emptyList(), today = null), box) {
                shows("December", "5", "of 8", "3 to go", "8 workdays")
                hidden("Last week", "31", "30", "29")
            }
        }

    @Test
    fun theCompactStepKeepsLastWeekOnTheRightAndNoMonth() =
        listOf(WidgetSizes.LargeCompact, DpSize(553.dp, 117.dp), DpSize(357.dp, 117.dp)).forEach { box ->
            render(month, box) {
                shows("Last week", "14", "15", "16", "17", "18")
                hidden("31", "30", "November 9/8")
            }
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
    fun textSizesNeverShrinkAsTheHeightGrows() {
        // M5: the week day tiles (dayText) only matter at Compact, the one step that still shows last week.
        metrics().zipWithNext().forEach { (smaller, larger) ->
            larger.count.value shouldBeGreaterThanOrEqual smaller.count.value
            larger.title.value shouldBeGreaterThanOrEqual smaller.title.value
            larger.footer.value shouldBeGreaterThanOrEqual smaller.footer.value
            larger.small.value shouldBeGreaterThanOrEqual smaller.small.value
            larger.segmentThickness.value shouldBeGreaterThanOrEqual smaller.segmentThickness.value
        }
    }

    @Test
    fun theCountIsStrictlyLargerAtTheMediumStepThanAtTheCompactOne() {
        metricsFor(WidgetStep.Medium).count.value shouldBeGreaterThan metricsFor(WidgetStep.Compact).count.value
    }

    @Test
    fun theCountIsStrictlyLargerAtTheTallStepThanAtTheRegularOne() {
        metricsFor(WidgetStep.Tall).count.value shouldBeGreaterThan metricsFor(WidgetStep.Regular).count.value
    }

    /**
     * A tile's width is fluid: a fifth of the week panel minus 2dp each side. At the Compact Large box (276 wide, paddings
     * of 12, 1dp divider, two 8dp gaps; the 14 dp of the other steps is the stricter case) the panel is 115.5dp, so a tile is
     * 19.1dp wide. A two-digit bold number is about 0.6 x its sp size per digit and must fit.
     */
    @Test
    fun aTwoDigitDayNumberFitsTheNarrowestDayTileAtTheCompactStep() {
        val panelWidth = (276f - 2 * 14f - 1f - 2 * 8f) / 2
        val tileWidth = panelWidth / 5 - 4f
        (2 * 0.6f * metricsFor(WidgetStep.Compact).dayText.value) shouldBeLessThanOrEqualTo tileWidth
    }

    // --- criterion 5: the content of the Compact step fits its declared height ---
    // From Medium up the left column is fitted by bodyPlan and the month fills its panel: WidgetLargeRenderTest draws them.

    private val lineFactor = 1.3f
    private val minGap = 4f
    private val tileLabelGap = 2f
    private val compactTile = 22f

    private fun line(sp: Float) = lineFactor * sp

    private fun Dp.v() = value

    /** Left half of the Compact Large layout: title, count, segment bar and one footer line, with the 4dp above the bar between. */
    private fun compactBodyHeight(): Float {
        val m = metricsFor(WidgetStep.Compact)
        return 2 * m.verticalPadding.v() + line(m.title.value) + line(m.count.value) + m.segmentThickness.v() + line(m.footer.value) + minGap
    }

    /** Right half of the Compact Large layout: week title and the tile row (22 dp, as before) with day labels. */
    private fun compactWeekPanelHeight(): Float {
        val m = metricsFor(WidgetStep.Compact)
        return 2 * m.verticalPadding.v() + line(m.small.value) + minGap + compactTile + tileLabelGap + line(m.dayLabel.value)
    }

    @Test
    fun theLargeContentOfTheCompactStepFitsItsDeclaredHeight() {
        compactBodyHeight() shouldBeLessThanOrEqualTo 117f
        compactWeekPanelHeight() shouldBeLessThanOrEqualTo 117f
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
