package com.goblinvpn

import org.junit.Assert.assertEquals
import org.junit.Test

class TrafficCountersTest {
    @Test
    fun mapsNativeByteCountersToUploadAndDownload() {
        val stats = TunnelTrafficStats.fromNativeCounters(longArrayOf(7, 1200, 9, 3400))

        assertEquals(1200L, stats.uploadBytes)
        assertEquals(3400L, stats.downloadBytes)
    }

    @Test
    fun computesDeltasAndHandlesCounterReset() {
        val previous = TunnelTrafficStats(uploadBytes = 100, downloadBytes = 500)

        assertEquals(
            TunnelTrafficStats(uploadBytes = 25, downloadBytes = 40),
            TunnelTrafficStats(uploadBytes = 125, downloadBytes = 540).deltaSince(previous)
        )
        assertEquals(
            TunnelTrafficStats(uploadBytes = 3, downloadBytes = 10),
            TunnelTrafficStats(uploadBytes = 3, downloadBytes = 10).deltaSince(previous)
        )
    }

    @Test
    fun invalidNativeCountersReturnZero() {
        assertEquals(TunnelTrafficStats.ZERO, TunnelTrafficStats.fromNativeCounters(longArrayOf(1, 2)))
    }
}
