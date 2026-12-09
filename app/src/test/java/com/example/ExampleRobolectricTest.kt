package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.Formatters
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("DevicePulse", appName)
    }

    @Test
    fun `formatters format bytes and speeds accurately`() {
        assertEquals("1.0 GB", Formatters.formatBytes(1024L * 1024L * 1024L))
        assertEquals("512.0 KB/s", Formatters.formatSpeed(512L * 1024L))
        assertEquals("2h 5m", Formatters.formatDurationCompact((2 * 60 + 5) * 60_000L))
    }
}
