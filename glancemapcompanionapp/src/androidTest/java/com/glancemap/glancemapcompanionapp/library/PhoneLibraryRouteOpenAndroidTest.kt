package com.glancemap.glancemapcompanionapp.library

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.MainActivityMobile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

@Suppress("DEPRECATION")
class PhoneLibraryRouteOpenAndroidTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun opensAReadableCopyNamedAfterTheRouteAndLeavesGlanceMapOut() =
        runBlocking {
            val source = File(context.cacheDir, "${UUID.randomUUID()}.gpx").apply { writeText("<gpx>route</gpx>") }
            try {
                val uri = requireNotNull(stageLibraryRouteForOpening(context, Uri.fromFile(source), "Lakes loop"))
                assertEquals("Lakes loop.gpx", uri.lastPathSegment)
                assertEquals(
                    "<gpx>route</gpx>",
                    context.contentResolver
                        .openInputStream(uri)!!
                        .bufferedReader()
                        .use { it.readText() },
                )

                val chooser = libraryRouteOpenIntent(context, uri)
                val view = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
                assertEquals(Intent.ACTION_VIEW, view.action)
                assertEquals(uri, view.data)
                assertEquals("application/gpx+xml", view.type)
                assertTrue(view.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
                val excluded = chooser.getParcelableArrayExtra(Intent.EXTRA_EXCLUDE_COMPONENTS)
                assertEquals(listOf(ComponentName(context, MainActivityMobile::class.java)), excluded?.toList())
            } finally {
                source.delete()
            }
        }

    @Test
    fun aMissingRouteIsNotOpened() =
        runBlocking {
            val missing = Uri.fromFile(File(context.cacheDir, "${UUID.randomUUID()}.gpx"))
            assertNull(stageLibraryRouteForOpening(context, missing, "Gone"))
        }
}
