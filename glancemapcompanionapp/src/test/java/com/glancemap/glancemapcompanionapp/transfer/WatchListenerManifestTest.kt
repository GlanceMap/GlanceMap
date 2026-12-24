package com.glancemap.glancemapcompanionapp.transfer

import com.glancemap.shared.transfer.TransferDataLayerContract
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The manifest repeats the watch paths as text; a renamed path would silently stop these services. */
class WatchListenerManifestTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    @Test
    fun theListenersOnlyStartForTheirOwnWatchPaths() {
        assertTrue(manifest.contains("android:path=\"${TransferDataLayerContract.PATH_DIAGNOSTICS_EMAIL_REQUEST}\""))
        assertTrue(
            manifest.contains(
                "android:pathPrefix=\"${TransferDataLayerContract.CHANNEL_WATCH_GPX_EXPORT_PREFIX}\"",
            ),
        )
        assertFalse(manifest.contains("wearable.BIND_LISTENER"))
    }
}
