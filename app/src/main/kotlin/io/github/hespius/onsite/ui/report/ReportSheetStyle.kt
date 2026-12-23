package io.github.hespius.onsite.ui.report

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hespius.onsite.ui.theme.Inter
import io.github.hespius.onsite.ui.theme.SpaceGrotesk

/** Test tags of the report screen. */
internal object ReportTags {
    const val SHEET = "report_sheet"
    const val SHARE = "report_share"
    const val SHARE_ERROR = "report_share_error"
    const val SHARE_ERROR_DISMISS = "report_share_error_dismiss"
    const val PREVIOUS = "report_previous"
    const val NEXT = "report_next"
    const val MONTH = "report_month"
    const val LOADING = "report_loading"
    const val FAILED = "report_failed"
    const val RETRY = "report_retry"
    const val OPEN_PRO = "report_open_pro"
    const val SUMMARY_NUMBER = "report_summary_number"
    const val SUMMARY_BAR = "report_summary_bar"
    const val CALENDAR = "report_calendar"
    const val PERIODS = "report_periods"
    const val GROUP_DETECTED = "report_group_detected"
    const val GROUP_MANUAL = "report_group_manual"
    const val GROUP_VACATION = "report_group_vacation"
    const val GROUP_OFF = "report_group_off"
    const val GROUP_HOLIDAYS = "report_group_holidays"

    fun period(index: Int) = "report_period_$index"
}

/**
 * The sheet is paper: light in every theme, with the same colours as the PDF ([Paper]), so it is not read from the app theme.
 * Sizes are in sp so that the sheet follows the font scale of the phone.
 */
internal object PaperColors {
    val ink = Color(Paper.ink)
    val inkSoft = Color(Paper.inkSoft)
    val green = Color(Paper.green)
    val error = Color(Paper.error)
    val line = Color(Paper.line)
    val faint = Color(Paper.faint)
    val dayOff = Color(Paper.dayOff)
    val vacation = Color(Paper.vacation)
    val vacationEdge = Color(Paper.vacationEdge)
    val white = Color(Paper.white)
}

internal object PaperType {
    private fun style(
        family: FontFamily,
        size: Int,
        weight: FontWeight,
        color: Color,
        spacing: Float = 0f,
        lineHeight: TextUnit = TextUnit.Unspecified,
    ) = TextStyle(fontFamily = family, fontSize = size.sp, fontWeight = weight, color = color, letterSpacing = spacing.sp, lineHeight = lineHeight)

    val wordmark = style(SpaceGrotesk, 18, FontWeight.Bold, PaperColors.ink)
    val small = style(Inter, 12, FontWeight.Normal, PaperColors.inkSoft)
    val eyebrow = style(Inter, 12, FontWeight.Bold, PaperColors.inkSoft, spacing = 1f)
    val title = style(SpaceGrotesk, 28, FontWeight.Bold, PaperColors.ink)
    val badge = style(Inter, 13, FontWeight.Bold, PaperColors.green)
    val label = style(Inter, 12, FontWeight.Bold, PaperColors.inkSoft, spacing = 0.6f)
    val big = style(SpaceGrotesk, 56, FontWeight.Bold, PaperColors.ink, lineHeight = 64.sp)
    val unit = style(SpaceGrotesk, 18, FontWeight.SemiBold, PaperColors.ink)
    val heading = style(SpaceGrotesk, 18, FontWeight.Bold, PaperColors.ink)
    val body = style(Inter, 14, FontWeight.Normal, PaperColors.ink)
    val bodyBold = style(Inter, 14, FontWeight.Bold, PaperColors.ink)
    val note = style(Inter, 13, FontWeight.Normal, PaperColors.inkSoft)
    val footnote = style(Inter, 12, FontWeight.Normal, PaperColors.inkSoft)
    val goal = style(SpaceGrotesk, 14, FontWeight.Bold, PaperColors.ink)
    val goalTail = style(Inter, 12, FontWeight.Normal, PaperColors.inkSoft)
    val weekday = style(Inter, 12, FontWeight.SemiBold, PaperColors.inkSoft)
    val weekLabel = style(Inter, 12, FontWeight.Bold, PaperColors.inkSoft)

    private const val STATUS_SIZE = 15
    private const val RESULT_SIZE = 13

    fun status(color: Color) = style(Inter, STATUS_SIZE, FontWeight.SemiBold, color)

    fun result(color: Color) = style(Inter, RESULT_SIZE, FontWeight.SemiBold, color)
}

internal fun Tone.color(): Color = Color(paperColor())

internal fun Tone.vector(): ImageVector =
    when (this) {
        Tone.OK -> Icons.Filled.Check
        Tone.BAD -> Icons.Filled.Close
        Tone.PROGRESS -> Icons.Filled.Schedule
        Tone.NEUTRAL -> Icons.Filled.Remove
    }

/** The words of the report, rebuilt when the language changes. */
@Composable
internal fun rememberReportTexts(): ReportTexts {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { ReportTexts(context) }
}

/** The pattern of vacation days: white with diagonal amber stripes and a darker edge, as on the PDF. */
internal fun Modifier.vacationHatch(radius: Dp = 4.dp): Modifier =
    drawBehind {
        val corner = CornerRadius(radius.toPx())
        val shape = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, corner)) }
        clipPath(shape) {
            drawRoundRect(PaperColors.white, size = size, cornerRadius = corner)
            val stripe = 3.dp.toPx()
            val step = 6.dp.toPx()
            var offset = -size.height
            while (offset < size.width) {
                drawLine(PaperColors.vacation, Offset(offset, size.height), Offset(offset + size.height, 0f), stripe)
                offset += step
            }
        }
        val edge = 1.dp.toPx()
        drawRoundRect(
            PaperColors.vacationEdge,
            topLeft = Offset(edge / 2f, edge / 2f),
            size = Size(size.width - edge, size.height - edge),
            cornerRadius = corner,
            style = Stroke(edge),
        )
    }

/** A small square: the swatch of a kind of day in the lists. */
@Composable
internal fun DaySwatch(
    kind: DayKind,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(4.dp)
    val base = modifier.size(14.dp)
    when (kind) {
        DayKind.DETECTED -> Box(base.background(PaperColors.green, shape))
        DayKind.MANUAL -> Box(base.border(2.dp, PaperColors.green, shape))
        DayKind.VACATION -> Box(base.vacationHatch(3.dp))
        DayKind.OFF -> Box(base.background(PaperColors.dayOff, shape).border(1.dp, PaperColors.line, shape))
        else -> Box(base, contentAlignment = Alignment.Center) { Box(Modifier.size(6.dp).background(PaperColors.ink, CircleShape)) }
    }
}
