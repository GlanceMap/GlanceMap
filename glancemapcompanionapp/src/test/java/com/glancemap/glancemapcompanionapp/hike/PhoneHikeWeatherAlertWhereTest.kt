package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class PhoneHikeWeatherAlertWhereTest {
    private val walk = PhoneHikeAlertWalk(t("15:00"), t("17:07"), totalMeters = 6_600.0)

    private fun t(text: String) = Instant.parse("2026-12-20T$text:00Z")

    private fun time(text: String) = PhoneHikeAlertPart.Time(t(text))

    private fun km(meters: Double) = PhoneHikeAlertPart.Distance(meters)

    private fun stretch(
        start: String,
        end: String,
        from: Double,
        to: Double,
    ) = PhoneHikeAlertRange.Stretch(t(start), t(end), from, to)

    private fun window(
        start: String,
        end: String,
    ) = PhoneHikeAlertRange.Window(t(start), t(end))

    @Test
    fun rainOverTheWholeWalkReadsTheWholeWay() {
        assertEquals(
            PhoneHikeAlertWhere(R.string.hike_alert_where_whole_way),
            phoneHikeAlertWhere(stretch("15:00", "17:07", 0.0, 6_600.0), walk),
        )
    }

    @Test
    fun rainToTheFinishGivesOnlyWhereItStarts() {
        assertEquals(
            PhoneHikeAlertWhere(R.string.hike_alert_where_from_to_finish, listOf(time("16:10"), km(4_200.0))),
            phoneHikeAlertWhere(stretch("16:10", "17:07", 4_200.0, 6_600.0), walk),
        )
    }

    @Test
    fun rainFromTheStartGivesOnlyWhereItStops() {
        assertEquals(
            PhoneHikeAlertWhere(R.string.hike_alert_where_until_from_start, listOf(time("15:40"), km(1_800.0))),
            phoneHikeAlertWhere(stretch("15:00", "15:40", 0.0, 1_800.0), walk),
        )
    }

    @Test
    fun rainInTheMiddleKeepsBothEnds() {
        assertEquals(
            PhoneHikeAlertWhere(
                R.string.hike_alert_where_stretch,
                listOf(time("15:40"), time("16:20"), km(1_800.0), km(3_900.0)),
            ),
            phoneHikeAlertWhere(stretch("15:40", "16:20", 1_800.0, 3_900.0), walk),
        )
    }

    @Test
    fun theStartAndFinishAllowTheEdgeMargin() {
        val edge = PHONE_HIKE_ALERT_EDGE_METERS
        val nearly = stretch("15:00", "17:07", edge, 6_600.0 - edge)
        assertEquals(R.string.hike_alert_where_whole_way, phoneHikeAlertWhere(nearly, walk).text)

        val beyond = stretch("15:05", "17:00", edge + 1.0, 6_600.0 - edge - 1.0)
        assertEquals(R.string.hike_alert_where_stretch, phoneHikeAlertWhere(beyond, walk).text)
    }

    @Test
    fun aMomentAtTheFinishOrTheStartSaysSoWithItsTime() {
        assertEquals(
            PhoneHikeAlertWhere(R.string.hike_alert_where_at_finish, listOf(time("17:07"))),
            phoneHikeAlertWhere(PhoneHikeAlertRange.Moment(t("17:07"), 6_600.0), walk),
        )
        assertEquals(
            PhoneHikeAlertWhere(R.string.hike_alert_where_at_start, listOf(time("15:00"))),
            phoneHikeAlertWhere(PhoneHikeAlertRange.Moment(t("15:00"), 40.0), walk),
        )
    }

    @Test
    fun aMomentElsewhereKeepsItsTimeAndPlace() {
        assertEquals(
            PhoneHikeAlertWhere(R.string.hike_alert_where_moment, listOf(time("16:00"), km(3_100.0))),
            phoneHikeAlertWhere(PhoneHikeAlertRange.Moment(t("16:00"), 3_100.0), walk),
        )
    }

    @Test
    fun stormWindowsInWholeHoursFollowTheSameRule() {
        assertEquals(R.string.hike_alert_where_whole_way, phoneHikeAlertWhere(window("15:00", "18:00"), walk).text)
        assertEquals(
            PhoneHikeAlertWhere(R.string.hike_alert_where_until, listOf(time("16:00"))),
            phoneHikeAlertWhere(window("15:00", "16:00"), walk),
        )
        assertEquals(
            PhoneHikeAlertWhere(R.string.hike_alert_where_from, listOf(time("16:00"))),
            phoneHikeAlertWhere(window("16:00", "18:00"), walk),
        )
        assertEquals(
            PhoneHikeAlertWhere(R.string.hike_alert_where_window, listOf(time("16:00"), time("17:00"))),
            phoneHikeAlertWhere(window("16:00", "17:00"), walk),
        )
    }

    @Test
    fun withoutAWalkEveryRangeKeepsItsFullForm() {
        assertEquals(
            R.string.hike_alert_where_stretch,
            phoneHikeAlertWhere(stretch("15:00", "17:07", 0.0, 6_600.0), null).text,
        )
        assertEquals(
            R.string.hike_alert_where_moment,
            phoneHikeAlertWhere(PhoneHikeAlertRange.Moment(t("17:07"), 6_600.0), null).text,
        )
    }
}
