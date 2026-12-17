package io.wlanmask.app

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/** Lightweight, dependency-free structured logging used across the tunnel. */
object Logs {
    data class Line(val time: Long, val level: Char, val tag: String, val msg: String) {
        fun formatted(): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(time)) + " " + level + "/" + tag + ": " + msg
    }

    private const val CAPACITY = 400
    private val ring = ArrayDeque<Line>(CAPACITY)
    private val counter = AtomicLong(0)

    @Volatile
    var enabled: Boolean = BuildConfig.DEBUG
        set(value) {
            field = value
        }

    fun d(tag: String, msg: String) = add('D', tag, msg)
    fun i(tag: String, msg: String) = add('I', tag, msg)
    fun w(tag: String, msg: String) = add('W', tag, msg)
    fun e(tag: String, msg: String, t: Throwable? = null) =
        add('E', tag, if (t == null) msg else msg + " :: " + t.javaClass.simpleName + ": " + (t.message ?: ""))

    private fun add(level: Char, tag: String, msg: String) {
        counter.incrementAndGet()
        if (!enabled && level == 'D') return
        val line = Line(System.currentTimeMillis(), level, tag, msg)
        // android.util.Log is a stub in plain JVM unit tests; never let logging break a test.
        if (BuildConfig.DEBUG) runCatching { android.util.Log.println(level.code, "WLM/$tag", msg) }
        synchronized(ring) {
            if (ring.size >= CAPACITY) ring.removeFirst()
            ring.addLast(line)
        }
    }

    fun dump(): List<Line> = synchronized(ring) { ring.toList() }
    fun clear() = synchronized(ring) { ring.clear() }
    fun count(): Long = counter.get()
}
