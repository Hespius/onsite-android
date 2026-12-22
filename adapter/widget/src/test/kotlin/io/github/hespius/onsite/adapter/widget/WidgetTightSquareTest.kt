package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.content.res.Configuration
import android.util.TypedValue
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Cadence
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * The tight Squares (130 dp wide at 117, 160, 220 and 300 high) in every state, as a launcher draws them: every visible
 * text is whole, inside the box and clear of the others, none is under the 9 sp floor, and what must never be dropped
 * (count, bar, main footer line, "Set goal", hint) is there. English and Portuguese, font scales 1.0 and 1.3.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetTightSquareTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val fromMedium = squareSteps.drop(1)

    private fun paint(
        state: WidgetState,
        size: DpSize,
        scale: Float,
        dpi: Int = BASE_DENSITY_DPI,
    ): PaintedWidget = paint(context, state, size, scale, dpi)

    // --- tight Squares: every state, at all four steps, 1.0 and 1.3, in English and Portuguese ---

    private val weekStart = LocalDate.of(2026, 12, 14)

    private val tightCases: List<Pair<String, WidgetState>> =
        listOf(
            "no goal" to monthState(5, 8).copy(target = null),
            "no goal, no visit" to monthState(5, 8).copy(target = null, lastVisit = null),
            "no goal, 12 visits" to monthState(12, 16).copy(target = null),
            "weekly 2 of 3" to monthState(2, 3).copy(cadence = Cadence.WEEKLY, periodStart = weekStart, attendedThisMonth = 12),
            "weekly 3 of 3" to monthState(3, 3).copy(cadence = Cadence.WEEKLY, periodStart = weekStart, attendedThisMonth = 12),
            "detection stopped with a goal" to monthState(5, 8).copy(canDetect = false),
            "detection stopped without a goal" to monthState(5, 8).copy(canDetect = false, target = null),
            "monthly 5 of 8" to monthState(5, 8),
            "monthly 8 of 8" to monthState(8, 8),
            "monthly 12 of 16" to monthState(12, 16),
        )

    /** The px of 9 sp at [scale] and [dpi]: no text may be drawn under it (the floor is 9 sp before scaling). */
    private fun floorPx(
        scale: Float,
        dpi: Int,
    ): Float {
        val configuration =
            Configuration(context.resources.configuration).apply {
                fontScale = scale
                densityDpi = dpi
            }
        val metrics = context.createConfigurationContext(configuration).resources.displayMetrics
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, MIN_TEXT_SP, metrics)
    }

    private fun floorProblems(
        label: String,
        painted: PaintedWidget,
        scale: Float,
        dpi: Int,
    ): List<String> =
        contentViews(painted.root).mapNotNull { placed ->
            val view = placed.view as? TextView ?: return@mapNotNull null
            val floor = floorPx(scale, dpi)
            "$label: '${view.text}' is ${view.textSize / painted.density} dp, under the 9 sp floor (${floor / painted.density} dp)".takeIf {
                view.textSize < floor - 0.5f
            }
        }

    /** What must never be dropped: the count, its "of N", the title, the bar, the main footer line, "Set goal", the hint. */
    private fun missingProblems(
        label: String,
        state: WidgetState,
        painted: PaintedWidget,
    ): List<String> {
        val texts = WidgetTexts(context, state)
        val shown = contentViews(painted.root).mapNotNull { it.text }
        val required =
            buildList {
                add(texts.attended)
                texts.ofTarget?.let { add(it) }
                when {
                    !state.canDetect -> add(texts.detectionStopped)
                    state.target == null -> addAll(listOf(texts.visitsThisMonth, texts.setGoal))
                    else -> {
                        add(texts.periodTitle)
                        add(if (state.isGoalMet) texts.goalMet else texts.remaining.orEmpty())
                    }
                }
            }
        val problems = required.filter { it !in shown }.map { "$label: '$it' is missing" }.toMutableList()
        if (!state.canDetect && texts.detectionHint !in shown && texts.detectionHintShort !in shown) problems += "$label: no hint shown"
        val hasBar =
            contentViews(painted.root).any {
                it.view is ImageView &&
                    it.view.width >= BAR_MIN_DP * painted.density &&
                    it.view.height < BAR_MAX_HEIGHT_DP * painted.density
            }
        if (state.canDetect && state.target != null && !hasBar) problems += "$label: no bar"
        return problems
    }

    private fun tightProblems(): List<String> =
        testDensities.flatMap { dpi ->
            fontScales.flatMap { scale ->
                tightCases.flatMap { (name, state) ->
                    squareSteps.flatMap { (step, size) ->
                        val label = "$name, $step, font scale $scale, $dpi dpi"
                        val painted = paint(state, size, scale, dpi)
                        fitProblems(label, painted, size) + floorProblems(label, painted, scale, dpi) + missingProblems(label, state, painted)
                    }
                }
            }
        }

    private fun countNeverShrinksProblems(): List<String> =
        testDensities.flatMap { dpi ->
            fontScales.flatMap { scale ->
                tightCases.mapNotNull { (name, state) ->
                    val sizes = squareSteps.map { (_, size) -> textView(paint(state, size, scale, dpi), state.attended.toString()).textSize }
                    "$name at font scale $scale, $dpi dpi: $sizes px".takeIf { sizes.zipWithNext().any { (a, b) -> b < a } }
                }
            }
        }

    @Test
    fun everyTextOfEveryTightSquareStateIsWholeInsideTheBoxAndClearOfTheOthersInEnglish() {
        tightProblems() shouldBe emptyList()
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun everyTextOfEveryTightSquareStateIsWholeInsideTheBoxAndClearOfTheOthersInPortuguese() {
        tightProblems() shouldBe emptyList()
    }

    @Test
    fun theCountOfEveryTightSquareStateNeverShrinksFromOneStepToTheNextInEnglish() {
        countNeverShrinksProblems() shouldBe emptyList()
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun theCountOfEveryTightSquareStateNeverShrinksFromOneStepToTheNextInPortuguese() {
        countNeverShrinksProblems() shouldBe emptyList()
    }

    private fun shownTexts(
        state: WidgetState,
        size: DpSize,
        scale: Float,
        dpi: Int = BASE_DENSITY_DPI,
    ) = contentViews(paint(state, size, scale, dpi).root).mapNotNull { it.text }

    /** The steps from Medium up (at both densities) where [text] is not shown at font scale 1. */
    private fun missingFromMedium(
        state: WidgetState,
        text: String,
    ) = testDensities.flatMap { dpi -> fromMedium.filter { (_, size) -> text !in shownTexts(state, size, 1f, dpi) }.map { "${it.first} at $dpi dpi" } }

    @Test
    fun theLastVisitStillShowsInTheMonthlySquareFromMediumUpAtFontScaleOne() {
        val short = WidgetTexts(context, monthState(5, 8)).lastVisitShort
        short shouldBe "Last: Dec 16"
        val missing = missingFromMedium(monthState(5, 8), short.orEmpty())
        missing shouldBe emptyList()
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun theLastVisitStillShowsInThePortugueseMonthlySquareFromMediumUpAtFontScaleOne() {
        val missing = missingFromMedium(monthState(5, 8), "Última: 16 de dez.")
        missing shouldBe emptyList()
    }

    @Test
    fun theLastVisitStillShowsInTheMediumSquareAtFontScaleOnePointThree() {
        shownTexts(monthState(5, 8), WidgetSizes.SquareMedium, 1.3f).contains("Last: Dec 16") shouldBe true
    }

    @Test
    fun theMonthTotalShowsInTheWeeklySquareFromMediumUpAtFontScaleOne() {
        val weekly = monthState(2, 3).copy(cadence = Cadence.WEEKLY, periodStart = weekStart, attendedThisMonth = 12)
        val missing = missingFromMedium(weekly, "12 visits this month")
        missing shouldBe emptyList()
    }

    private val stopped = monthState(5, 8).copy(canDetect = false)

    @Test
    fun theDetectionStoppedSquareShowsTheWholeLongHintAtRegularAndTallAndTheShortOneAtCompactAndMedium() {
        val texts = WidgetTexts(context, stopped)
        texts.detectionHintShort shouldBe "Tap to fix."
        val problems =
            testDensities.flatMap { dpi ->
                squareSteps.mapNotNull { (step, size) ->
                    val shown = shownTexts(stopped, size, 1f, dpi)
                    val roomy = step == WidgetStep.Regular || step == WidgetStep.Tall
                    val expected = if (roomy) texts.detectionHint else texts.detectionHintShort
                    val other = if (roomy) texts.detectionHintShort else texts.detectionHint
                    "$step at $dpi dpi: shows $shown, expected '$expected' and not '$other'".takeIf { expected !in shown || other in shown }
                }
            }
        problems shouldBe emptyList()
    }

    private fun titleSizeProblems(): List<String> =
        testDensities.flatMap { dpi ->
            val title = WidgetTexts(context, stopped).detectionStopped
            fromMedium.mapNotNull { (step, size) ->
                val painted = paint(stopped, size, 1f, dpi)
                val sp = textView(painted, title).textSize / painted.density
                "$step at $dpi dpi: '$title' is drawn at $sp sp, expected more than ${MIN_TEXT_SP}".takeIf { sp <= MIN_TEXT_SP + 0.5f }
            }
        }

    @Test
    fun theStoppedTitleIsDrawnAboveTheFloorFromMediumUpAtFontScaleOneInEnglish() {
        titleSizeProblems() shouldBe emptyList()
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun theStoppedTitleIsDrawnAboveTheFloorFromMediumUpAtFontScaleOneInPortuguese() {
        titleSizeProblems() shouldBe emptyList()
    }

    private fun compactSecondaryProblems(): List<String> {
        val weekly = monthState(2, 3).copy(cadence = Cadence.WEEKLY, periodStart = weekStart, attendedThisMonth = 12)
        return testDensities.flatMap { dpi ->
            listOf(monthState(5, 8) to "Last: Dec 16", weekly to "12 visits this month").mapNotNull { (state, text) ->
                "$dpi dpi: '$text' is missing from the Compact square".takeIf { text !in shownTexts(state, WidgetSizes.SquareCompact, 1f, dpi) }
            }
        }
    }

    @Test
    fun theSecondaryLineShowsInTheCompactSquareAtFontScaleOneAtBothDensities() {
        compactSecondaryProblems() shouldBe emptyList()
    }

    @Test
    fun thePhoneDensityPaintsTheBoxAtTwoPointSixTwoFiveTimesThePixels() {
        val base = paint(context, monthState(5, 8), WidgetSizes.SquareMedium, 1f, BASE_DENSITY_DPI)
        val phone = paint(context, monthState(5, 8), WidgetSizes.SquareMedium, 1f, PHONE_DENSITY_DPI)
        base.density shouldBe 1f
        phone.density shouldBe 2.625f
        phone.bitmap.width shouldBe (130 * 2.625f).toInt()
    }

    private companion object {
        const val MIN_TEXT_SP = 9f
        const val BAR_MIN_DP = 60
        const val BAR_MAX_HEIGHT_DP = 24
    }
}
