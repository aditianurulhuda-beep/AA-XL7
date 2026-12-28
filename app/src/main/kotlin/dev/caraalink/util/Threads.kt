package dev.caraalink.util

import android.os.HandlerThread
import android.os.Process

/**
 * Shared helpers so the video and touch paths all use the same display
 * (urgent) thread priority instead of each site inlining it.
 */
object Threads {

    fun urgentThread(runnable: Runnable, name: String): Thread =
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
            runnable.run()
        }, name).apply { isDaemon = true }

    fun setDisplayPriority() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
    }

    fun startUrgentHandlerThread(name: String): HandlerThread =
        HandlerThread(name, Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }
}
