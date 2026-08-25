package com.shrobon.diagnostics

import android.content.Context
import android.os.Build
import com.shrobon.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DiagnosticLog {
    private const val MaximumBytes = 192 * 1024
    private const val RetainedBytes = 128 * 1024
    private const val MaximumMessageLength = 2_000
    private val lock = Any()
    private var logFile: File? = null

    fun initialize(context: Context) {
        synchronized(lock) {
            if (logFile == null) {
                logFile = File(context.noBackupFilesDir, "shrobon-diagnostics.log")
            }
        }
    }

    fun verbose(component: String, message: String) {
        android.util.Log.v("Shrobon-$component", message)
        append("VERBOSE", component, message)
    }

    fun debug(component: String, message: String) {
        android.util.Log.d("Shrobon-$component", message)
        append("DEBUG", component, message)
    }

    fun info(component: String, message: String) {
        android.util.Log.i("Shrobon-$component", message)
        append("INFO", component, message)
    }

    fun warn(component: String, message: String) {
        android.util.Log.w("Shrobon-$component", message)
        append("WARN", component, message)
    }

    fun error(component: String, throwable: Throwable) {
        android.util.Log.e("Shrobon-$component", throwable.message, throwable)
        append("ERROR", component, throwable.stackTraceToString())
    }

    fun clear(context: Context) {
        initialize(context)
        synchronized(lock) {
            runCatching { logFile?.writeText("") }
        }
    }

    fun export(context: Context): String {
        initialize(context)
        val entries = synchronized(lock) {
            runCatching { logFile?.takeIf(File::isFile)?.readText().orEmpty() }.getOrDefault("")
        }
        return buildString {
            appendLine("Shrobon diagnostic log")
            appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Android API: ${Build.VERSION.SDK_INT}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("ABI: ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}")
            appendLine("Audio content: never recorded or logged")
            appendLine()
            if (entries.isBlank()) appendLine("No diagnostic events recorded.") else append(entries)
        }
    }

    private fun append(level: String, component: String, message: String) {
        val safeComponent = component.singleLine().take(48)
        val safeMessage = message.singleLine().take(MaximumMessageLength)
        val entry = "${timestamp()} $level $safeComponent: $safeMessage\n"
        synchronized(lock) {
            val file = logFile ?: return
            runCatching {
                if (file.length() + entry.length > MaximumBytes) {
                    val retained = file.takeIf(File::isFile)
                        ?.readText()
                        .orEmpty()
                        .takeLast(RetainedBytes)
                        .substringAfter('\n', "")
                    file.writeText(retained)
                }
                file.appendText(entry)
            }
        }
    }

    private fun String.singleLine(): String = replace('\r', ' ').replace('\n', ' ')

    private fun timestamp(): String = SimpleDateFormat(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        Locale.US,
    ).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date())
}
