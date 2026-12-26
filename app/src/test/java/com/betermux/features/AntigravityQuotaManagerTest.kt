package com.betermux.features

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AntigravityQuotaManagerTest {

    @Test
    fun parseAgyUsageJsonParsesGroupsAndStripsLogPrefix() {
        val raw = """
            ERROR: logging before google.Init: I1214 22:18:01.788437       1 server_zerog.go:66] Initialized Android local timezone
            {"status":"SUCCESS","command":{"name":"usage","data":{"groups":[{"name":"Gemini Models","description":"Gemini","buckets":[{"id":"gemini-weekly","name":"Weekly Limit Remaining","description":"desc","window":"weekly","remaining_fraction":0.86,"reset_time":"2026-12-20T18:50:21Z"},{"id":"gemini-5h","name":"Five Hour Limit Remaining","description":"desc2","window":"5h","remaining_fraction":0.95,"reset_time":"2026-12-14T16:39:44Z"}]},{"name":"Claude and GPT models","description":"3P","buckets":[{"id":"3p-weekly","name":"Weekly Limit Remaining","description":"desc3","window":"weekly","remaining_fraction":0,"reset_time":"2026-12-17T00:46:14Z"}]}]}}}
        """.trimIndent()

        val result = parseAgyUsageJson(raw)
        assertTrue(result.isSuccess)
        val groups = result.getOrThrow()
        assertEquals(2, groups.size)
        assertEquals("Gemini Models", groups[0].name)
        assertEquals(2, groups[0].buckets.size)
        assertEquals("gemini-weekly", groups[0].buckets[0].id)
        assertEquals(0.86, groups[0].buckets[0].remainingFraction, 0.0001)
        assertEquals("2026-12-20T18:50:21Z", groups[0].buckets[0].resetTimeIso)
    }

    @Test
    fun computeDailyBudgetDividesIntoSixDaysAndDetectsLimitReached() {
        val initialBucket = AgyBucket(
            id = "gemini-weekly",
            name = "Weekly Limit Remaining",
            description = "",
            window = "weekly",
            remainingFraction = 0.86,
            resetTimeIso = "2026-12-20T18:50:21Z",
            disabled = false
        )

        // Start of day: baseline = 0.86, daily budget = 1/6 (~0.1667)
        val first = computeDailyBudget(
            bucket = initialBucket,
            groupName = "Gemini Models",
            targetDays = 6,
            todayKey = "2026-12-14",
            storedDateKey = null,
            storedCycleResetTime = null,
            storedDayStartRemaining = null
        )
        assertTrue(first.baselineUpdated)
        assertEquals(1.0 / 6.0, first.budget.dailyBudgetFraction, 0.0001)
        assertEquals(0.0, first.budget.usedTodayFraction, 0.0001)
        assertFalse(first.budget.isDailyLimitReached)

        // Mid-day: used 10% (remaining 0.76) -> still under 16.67% daily limit
        val midDay = computeDailyBudget(
            bucket = initialBucket.copy(remainingFraction = 0.76),
            groupName = "Gemini Models",
            targetDays = 6,
            todayKey = "2026-12-14",
            storedDateKey = "2026-12-14",
            storedCycleResetTime = "2026-12-20T18:50:21Z",
            storedDayStartRemaining = first.dayStartRemaining
        )
        assertFalse(midDay.baselineUpdated)
        assertEquals(0.10, midDay.budget.usedTodayFraction, 0.0001)
        assertFalse(midDay.budget.isDailyLimitReached)

        // Exceeded daily budget: used 17% (remaining 0.69) >= 16.67% -> limit reached!
        val overLimit = computeDailyBudget(
            bucket = initialBucket.copy(remainingFraction = 0.69),
            groupName = "Gemini Models",
            targetDays = 6,
            todayKey = "2026-12-14",
            storedDateKey = "2026-12-14",
            storedCycleResetTime = "2026-12-20T18:50:21Z",
            storedDayStartRemaining = first.dayStartRemaining
        )
        assertTrue(overLimit.budget.isDailyLimitReached)
        assertEquals(0.0, overLimit.budget.remainingTodayFraction, 0.0001)

        // Next day: resets baseline to 0.69
        val nextDay = computeDailyBudget(
            bucket = initialBucket.copy(remainingFraction = 0.69),
            groupName = "Gemini Models",
            targetDays = 6,
            todayKey = "2026-12-15",
            storedDateKey = "2026-12-14",
            storedCycleResetTime = "2026-12-20T18:50:21Z",
            storedDayStartRemaining = first.dayStartRemaining
        )
        assertTrue(nextDay.baselineUpdated)
        assertEquals(0.0, nextDay.budget.usedTodayFraction, 0.0001)
        assertFalse(nextDay.budget.isDailyLimitReached)
    }

    @Test
    fun isSameQuotaCycleMatchesEquivalentIsoTimestampsAcrossFormats() {
        assertTrue(isSameQuotaCycle("2026-12-20T18:50:21Z", "2026-12-20T18:50:21+00:00"))
        assertTrue(isSameQuotaCycle("2026-12-20T18:50:21.123Z", "2026-12-20T18:50:21Z"))
        assertTrue(isSameQuotaCycle("2026-12-20T19:50:21+01:00", "2026-12-20T18:50:21Z"))
        assertFalse(isSameQuotaCycle("2026-12-20T18:50:21Z", "2026-12-27T18:50:21Z"))
    }

    @Test
    fun doubleRawBitsPreserveExactBaselineWithoutFloatRoundingReset() {
        val precise = 0.8612345678901234
        val asFloat = precise.toFloat().toDouble()
        // Confirm Float loses precision while Double bits stay identical
        assertFalse(asFloat == precise)
        val restored = java.lang.Double.longBitsToDouble(java.lang.Double.doubleToRawLongBits(precise))
        assertEquals(precise, restored, 0.0)

        val bucket = AgyBucket(
            id = "gemini-weekly",
            name = "Weekly",
            description = "",
            window = "weekly",
            remainingFraction = precise,
            resetTimeIso = "2026-12-20T18:50:21Z",
            disabled = false
        )
        val result = computeDailyBudget(
            bucket = bucket,
            groupName = "Gemini Models",
            targetDays = 6,
            todayKey = "2026-12-14",
            storedDateKey = "2026-12-14",
            storedCycleResetTime = "2026-12-20T18:50:21+00:00",
            storedDayStartRemaining = restored
        )
        assertFalse(result.baselineUpdated)
        assertEquals(0.0, result.budget.usedTodayFraction, 0.0)
    }

    @Test
    fun parseAgyUsageJsonGuardsAgainstNaNFraction() {
        val raw = """
            {"status":"SUCCESS","command":{"name":"usage","data":{"groups":[{"name":"G","description":"","buckets":[{"id":"b1","name":"Weekly","description":"","window":"weekly","remaining_fraction":"not-a-number","reset_time":"2026-12-20T18:50:21Z"}]}]}}}
        """.trimIndent()
        val parsed = parseAgyUsageJson(raw).getOrThrow()
        val fraction = parsed[0].buckets[0].remainingFraction
        assertTrue(fraction.isFinite())
        assertEquals(0.0, fraction, 0.0)
    }
}
