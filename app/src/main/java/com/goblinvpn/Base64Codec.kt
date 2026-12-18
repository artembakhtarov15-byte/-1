package com.goblinvpn

object Base64Codec {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun encode(bytes: ByteArray): String = buildString((bytes.size + 2) / 3 * 4) {
        var index = 0
        while (index < bytes.size) {
            val first = bytes[index++].toInt() and 0xff
            val hasSecond = index < bytes.size
            val second = if (hasSecond) bytes[index++].toInt() and 0xff else 0
            val hasThird = index < bytes.size
            val third = if (hasThird) bytes[index++].toInt() and 0xff else 0

            append(ALPHABET[first ushr 2])
            append(ALPHABET[((first and 0x03) shl 4) or (second ushr 4)])
            append(if (hasSecond) ALPHABET[((second and 0x0f) shl 2) or (third ushr 6)] else '=')
            append(if (hasThird) ALPHABET[third and 0x3f] else '=')
        }
    }

    fun decode(value: String): ByteArray? {
        val compact = value.filterNot(Char::isWhitespace)
        if (compact.isEmpty()) return byteArrayOf()
        val paddingAt = compact.indexOf('=')
        val data = if (paddingAt < 0) compact else compact.substring(0, paddingAt)
        val padding = compact.length - data.length
        if (padding > 2 || (padding > 0 && compact.length % 4 != 0)) return null
        if (padding > 0 && compact.substring(data.length).any { it != '=' }) return null
        if (data.length % 4 == 1) return null

        val output = ByteArray(data.length * 3 / 4 + 2)
        var outputIndex = 0
        var accumulator = 0
        var bitCount = 0
        for (char in data) {
            val normalized = when (char) {
                '-' -> '+'
                '_' -> '/'
                else -> char
            }
            val digit = ALPHABET.indexOf(normalized)
            if (digit < 0) return null
            accumulator = (accumulator shl 6) or digit
            bitCount += 6
            if (bitCount >= 8) {
                bitCount -= 8
                output[outputIndex++] = (accumulator ushr bitCount).toByte()
                accumulator = accumulator and ((1 shl bitCount) - 1)
            }
        }
        val decoded = output.copyOf(outputIndex)
        if (padding > 0 && decoded.size != compact.length / 4 * 3 - padding) return null
        return decoded
    }
}
