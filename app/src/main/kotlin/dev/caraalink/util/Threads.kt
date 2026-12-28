package dev.caraalink.util

import android.os.HandlerThread
import android.os.Process

object Threads {

    fun urgentThread(runnable: Runnable, name: String): Thread =
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
            runnable.run()
        }, name).apply { isDaemon = true }

    fun setDisplayPriority() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
    }

    fun urgentHandlerThread(name: String): HandlerThread =
        HandlerThread(name, Process.THREAD_PRIORITY_URGENT_DISPLAY).apply { start() }
}
