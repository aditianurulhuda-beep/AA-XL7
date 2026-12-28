package dev.caraalink.util

import android.os.HandlerThread
import android.os.Process

/**
 * Shared helpers so the video and touch paths all use the same display
 * (urgent) thread priority instead of each site inlining it.
 */
object Threads {

    /**
     * Creates a plain [Thread] with the given name. Defaults to non-daemon to
     * preserve the previous raw-`Thread` behaviour; pass [daemon] = true for
     * background helpers. Prefer [urgentThread] for display-priority paths.
     */
    fun newThread(runnable: Runnable, name: String? = null, daemon: Boolean = false): Thread =
        (if (name == null) Thread(runnable) else Thread(runnable, name)).apply { isDaemon = daemon }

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

    fun startDaemonHandlerThread(name: String): HandlerThread =
        HandlerThread(name).apply { isDaemon = true; start() }
}
