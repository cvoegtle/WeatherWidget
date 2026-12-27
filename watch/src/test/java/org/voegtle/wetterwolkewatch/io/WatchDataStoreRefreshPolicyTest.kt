package org.voegtle.wetterwolkewatch.io

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchDataStoreRefreshPolicyTest {

    private val minuteMs = 60 * 1000L
    private val now = 1_700_000_000_000L

    @Test
    fun noDataAndNeverRequested_shouldRefresh() {
        assertTrue(
            WatchDataStore.shouldRequestRefresh(
                hasData = false,
                lastSyncTimestampMillis = 0L,
                lastRefreshRequestMillis = 0L,
                nowMillis = now
            )
        )
    }

    @Test
    fun noDataAndRequestedWithinCooldown_shouldNotRefresh() {
        assertFalse(
            WatchDataStore.shouldRequestRefresh(
                hasData = false,
                lastSyncTimestampMillis = 0L,
                lastRefreshRequestMillis = now - 60_000L,
                nowMillis = now
            )
        )
    }

    @Test
    fun freshDataAndNoRecentRequest_shouldNotRefresh() {
        assertFalse(
            WatchDataStore.shouldRequestRefresh(
                hasData = true,
                lastSyncTimestampMillis = now - 10 * minuteMs,
                lastRefreshRequestMillis = 0L,
                nowMillis = now
            )
        )
    }

    @Test
    fun justSyncedTwoSecondsAgo_preventsLoop() {
        assertFalse(
            WatchDataStore.shouldRequestRefresh(
                hasData = true,
                lastSyncTimestampMillis = now - 2_000L,
                lastRefreshRequestMillis = now - 5 * minuteMs,
                nowMillis = now
            )
        )
    }

    @Test
    fun staleDataAndCooldownElapsed_shouldRefresh() {
        assertTrue(
            WatchDataStore.shouldRequestRefresh(
                hasData = true,
                lastSyncTimestampMillis = now - 15 * minuteMs,
                lastRefreshRequestMillis = now - 3 * minuteMs,
                nowMillis = now
            )
        )
    }

    @Test
    fun staleDataAndRequestedWithinCooldown_shouldNotRefresh() {
        assertFalse(
            WatchDataStore.shouldRequestRefresh(
                hasData = true,
                lastSyncTimestampMillis = now - 20 * minuteMs,
                lastRefreshRequestMillis = now - 2 * minuteMs,
                nowMillis = now
            )
        )
    }

    @Test
    fun backwardsClockSkew_recoversGracefully() {
        assertTrue(
            WatchDataStore.shouldRequestRefresh(
                hasData = true,
                lastSyncTimestampMillis = now + 5 * minuteMs,
                lastRefreshRequestMillis = now + 5 * minuteMs,
                nowMillis = now
            )
        )
    }
}
