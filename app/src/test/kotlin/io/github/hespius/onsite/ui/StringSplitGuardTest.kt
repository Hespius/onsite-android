package io.github.hespius.onsite.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guards the split of strings.xml into per-feature files: no key may be lost or exist in one locale only. */
class StringSplitGuardTest {
    private fun keys(dir: String): Set<String> {
        val res = File("src/main/res/$dir")
        assertTrue("missing ${res.absolutePath}", res.isDirectory)
        val regex = Regex("""<string\s[^>]*name="([^"]+)"""")
        return res
            .listFiles { f -> f.name.startsWith("strings") && f.name.endsWith(".xml") }!!
            .flatMap { regex.findAll(it.readText()).map { m -> m.groupValues[1] }.toList() }
            .also { all -> assertEquals("duplicate keys in $dir", all.size, all.toSet().size) }
            .toSet()
    }

    @Test
    fun englishAndPortugueseHaveTheSameKeys() {
        assertEquals(keys("values"), keys("values-pt"))
    }

    @Test
    fun noKeyFromBaseCommitWasLostInTheSplit() {
        val missing = BASE_KEYS - keys("values")
        val missingPt = BASE_KEYS - keys("values-pt")

        assertTrue("missing in values: $missing", missing.isEmpty())
        assertTrue("missing in values-pt: $missingPt", missingPt.isEmpty())
    }

    @Test
    fun keysReplacedByTheRedesignAreGone() {
        val present = REMOVED_KEYS.filter { it in keys("values") || it in keys("values-pt") }

        assertTrue("old keys still present: $present", present.isEmpty())
    }

    private companion object {
        val REMOVED_KEYS =
            """
            calendar_month_count settings_privacy health_grant settings_health settings_health_ok home_remaining
            home_goal_met home_month_total home_history home_history_empty home_setup_title home_setup_text
            home_setup_action
            """.trim().split(Regex("\\s+")).toSet()

        val BASE_KEYS =
            """
            app_name calendar_legend_absence calendar_legend_auto calendar_legend_manual
            calendar_legend_vacation calendar_mark_vacation calendar_next calendar_previous cancel
            day_absence day_attended day_clear day_not_attended day_status_absence day_status_auto
            day_status_manual day_status_none day_status_removed day_status_vacation day_vacation goals_add
            goals_cadence_monthly goals_cadence_weekly goals_delete goals_empty goals_explanation
            goals_in_force goals_per_month goals_per_week goals_since goals_start goals_target
            health_background health_background_hint health_battery health_battery_hint health_location
            health_location_hint health_notifications health_notifications_hint home_no_goal home_set_goal
            home_this_week home_vacation_adjusted home_week_of nav_calendar nav_goals nav_home nav_settings
            ok save settings_behind_time settings_clear_office settings_locating settings_location_failed
            settings_notifications settings_notify_behind settings_notify_presence settings_office
            settings_office_not_set settings_office_set settings_radius settings_save_radius
            settings_use_current_location vacation_range_title
            """.trim().split(Regex("\\s+")).toSet()
    }
}
