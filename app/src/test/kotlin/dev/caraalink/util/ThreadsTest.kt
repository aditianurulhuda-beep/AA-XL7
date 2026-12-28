package dev.caraalink.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThreadsTest {

    @Test
    fun newThreadDefaultsToNonDaemonAndKeepsName() {
        val thread = Threads.newThread(Runnable { }, "threads-test")
        try {
            assertEquals("threads-test", thread.name)
            assertFalse(thread.isDaemon)
        } finally {
            thread.interrupt()
        }
    }

    @Test
    fun newThreadHonoursDaemonFlag() {
        val thread = Threads.newThread(Runnable { }, "threads-test-daemon", daemon = true)
        try {
            assertEquals("threads-test-daemon", thread.name)
            assertTrue(thread.isDaemon)
        } finally {
            thread.interrupt()
        }
    }
}
