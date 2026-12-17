package com.glancemap.shared.transfer

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class FileMoveCheckTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun acceptsASourceThatIsGone() {
        val source = folder.newFile("map.part")
        check(source.renameTo(folder.root.resolve("map.map")))

        requireMoved(source)
    }

    @Test(expected = IOException::class)
    fun reportsASourceThatStayed() {
        requireMoved(folder.newFile("map.part"))
    }
}
