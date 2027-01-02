package com.goblinvpn

data class TunnelTrafficStats(
    val uploadBytes: Long,
    val downloadBytes: Long
) {
    fun deltaSince(previous: TunnelTrafficStats): TunnelTrafficStats =
        TunnelTrafficStats(
            counterDelta(uploadBytes, previous.uploadBytes),
            counterDelta(downloadBytes, previous.downloadBytes)
        )

    companion object {
        val ZERO = TunnelTrafficStats(0, 0)

        fun fromNativeCounters(values: LongArray): TunnelTrafficStats =
            if (values.size >= 4) {
                TunnelTrafficStats(
                    uploadBytes = values[1].coerceAtLeast(0),
                    downloadBytes = values[3].coerceAtLeast(0)
                )
            } else {
                ZERO
            }

        private fun counterDelta(current: Long, previous: Long): Long =
            if (current >= previous) current - previous else current.coerceAtLeast(0)
    }
}
