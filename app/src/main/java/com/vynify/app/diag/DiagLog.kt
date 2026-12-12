package com.vynify.app.diag

import android.content.Context
import android.util.Log
import com.vynify.app.engine.NoMatchException
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Small on-device diagnostic log for "Report a problem": playback errors, retries, skips and the
 * like. Every entry also goes to logcat. Entries are redacted ([LogRedactor]) before they are
 * stored, and the file is capped at [MAX_CHARS]: once it is full, the older half is dropped.
 * Writes happen on a background thread, so logging never blocks the caller.
 */
object DiagLog {
    /** Upper bound of the log file; trimming keeps the newest half. */
    const val MAX_CHARS = 128 * 1024

    private const val MAX_MESSAGE = 600
    private const val MAX_CAUSES = 4
    private const val FRAMES_PER_CAUSE = 4

    private val lock = Any()
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "diag-log").apply { isDaemon = true } }
    private val time = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())
    private var file: File? = null

    fun init(context: Context, startLine: String) {
        file = File(context.filesDir, "diag/log.txt").apply { parentFile?.mkdirs() }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            // Written right away: the process is about to die
            runCatching { append(entry('F', "Crash", "Uncaught exception on ${thread.name}", e)) }
            previous?.uncaughtException(thread, e)
        }
        i("App", startLine)
    }

    fun i(tag: String, message: String) {
        Log.i(tag, message)
        store('I', tag, message, null)
    }

    fun w(tag: String, message: String, error: Throwable? = null) {
        Log.w(tag, message, error)
        store('W', tag, message, error)
    }

    fun e(tag: String, message: String, error: Throwable? = null) {
        Log.e(tag, message, error)
        store('E', tag, message, error)
    }

    /** The whole log, oldest entry first. */
    suspend fun read(): String = withContext(Dispatchers.IO) {
        writer.submit<String> { synchronized(lock) { file?.takeIf { it.isFile }?.readText().orEmpty() } }.get()
    }

    fun clear() {
        writer.execute { synchronized(lock) { file?.delete() } }
    }

    private fun store(level: Char, tag: String, message: String, error: Throwable?) {
        if (file == null) return
        val entry = entry(level, tag, message, error)
        writer.execute { runCatching { append(entry) } }
    }

    private fun entry(level: Char, tag: String, message: String, error: Throwable?) =
        format(time.format(Instant.now()), level, tag, message, error)

    private fun append(entry: String) {
        synchronized(lock) {
            val f = file ?: return
            f.appendText(entry + "\n")
            if (f.length() > MAX_CHARS) f.writeText(keepTail(f.readText(), MAX_CHARS / 2))
        }
    }

    /** One redacted log entry: a line, plus a few lines for [error]'s causes and frames. */
    internal fun format(time: String, level: Char, tag: String, message: String, error: Throwable?): String =
        buildString {
            append(time).append(' ').append(level).append('/').append(tag).append(": ")
            append(LogRedactor.redact(message).take(MAX_MESSAGE))
            error?.let { append(describe(it)) }
        }

    /** The exception chain: each cause's type, redacted message and top frames. */
    internal fun describe(error: Throwable): String = buildString {
        generateSequence(error) { it.cause.takeIf { cause -> cause !== it } }.take(MAX_CAUSES).forEachIndexed { i, t ->
            append("\n  ").append(if (i == 0) "" else "caused by ").append(t.javaClass.name)
            // Our own "not on YouTube" message names the track
            val message = t.message?.takeIf { t !is NoMatchException }
            message?.let { append(": ").append(LogRedactor.redact(it).replace('\n', ' ').take(MAX_MESSAGE)) }
            t.stackTrace.take(FRAMES_PER_CAUSE).forEach { append("\n    at ").append(it) }
        }
    }

    /** The newest whole lines of [text] that fit in [maxChars]. */
    internal fun keepTail(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val tail = text.substring(text.length - maxChars)
        val firstBreak = tail.indexOf('\n')
        return if (firstBreak < 0) "" else tail.substring(firstBreak + 1)
    }
}
