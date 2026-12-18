package com.goblinvpn

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TunnelLogStore {
    private const val LOG_FILE = "xray.log"
    private const val MAX_LOG_BYTES = 2L * 1024 * 1024

    @Synchronized
    fun append(context: Context, message: String) {
        val file = logFile(context)
        file.parentFile?.mkdirs()
        val line = "${System.currentTimeMillis()}\t${CrashReporter.sanitize(message).take(4000)}\n"
        file.appendText(line, Charsets.UTF_8)
        val retention = retentionMillis(
            context.getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
                .getString("log_duration", "1 час").orEmpty()
        )
        prune(file, retention)
    }

    @Synchronized
    fun read(context: Context): String {
        val file = logFile(context)
        if (!file.exists()) return ""
        val retention = retentionMillis(
            context.getSharedPreferences("goblin_app", Context.MODE_PRIVATE)
                .getString("log_duration", "1 час").orEmpty()
        )
        val cutoff = retention?.let { System.currentTimeMillis() - it }
        val formatter = SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault())
        val sourceLines = file.useLines(Charsets.UTF_8) { it.toList() }
        val entries = sourceLines.mapNotNull { line ->
            val timestamp = line.substringBefore('\t').toLongOrNull() ?: return@mapNotNull null
            if (cutoff != null && timestamp < cutoff) return@mapNotNull null
            line to "${formatter.format(Date(timestamp))}  ${line.substringAfter('\t', "")}"
        }
        if (entries.size != sourceLines.size) {
            file.writeText(entries.map { it.first }
                .joinToString(separator = "\n", postfix = if (entries.isEmpty()) "" else "\n"))
        }
        return entries.joinToString("\n") { it.second }
    }

    @Synchronized
    fun clear(context: Context) {
        val file = logFile(context)
        if (file.exists() && !file.delete()) {
            throw IllegalStateException("Could not clear tunnel log")
        }
    }

    private fun logFile(context: Context): File =
        File(File(context.filesDir, "logs"), LOG_FILE)

    private fun prune(file: File, retention: Long?) {
        val cutoff = retention?.let { System.currentTimeMillis() - it }
        val validLines = file.useLines(Charsets.UTF_8) { lines ->
            lines.filter { entry ->
                val timestamp = entry.substringBefore('\t').toLongOrNull()
                timestamp != null && (cutoff == null || timestamp >= cutoff)
            }.toList()
        }
        val retained = ArrayDeque<String>()
        var retainedBytes = 0L
        validLines.asReversed().forEach { line ->
            val lineBytes = line.toByteArray(Charsets.UTF_8).size + 1
            if (retainedBytes + lineBytes <= MAX_LOG_BYTES) {
                retained.addFirst(line)
                retainedBytes += lineBytes
            }
        }
        file.writeText(retained.joinToString(separator = "\n", postfix = if (retained.isEmpty()) "" else "\n"))
    }

    private fun retentionMillis(value: String): Long? = when (value.lowercase(Locale.ROOT)) {
        "1 час", "1 hour" -> 60 * 60 * 1000L
        "6 часов", "6 hours" -> 6 * 60 * 60 * 1000L
        "24 часа", "24 hours" -> 24 * 60 * 60 * 1000L
        "7 дней", "7 days" -> 7 * 24 * 60 * 60 * 1000L
        "всегда", "always" -> null
        else -> 60 * 60 * 1000L
    }
}
