package com.glancemap.shared.transfer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64
import kotlin.random.Random

/** Phones and watches on older releases use java.util.Base64, so both must write and read the same text. */
class ContractTextBase64Test {
    private val samples = (0..64).map { size -> Random(size).nextBytes(size) }

    @Test
    fun writesTheSameTextAsJava() {
        val java = Base64.getUrlEncoder().withoutPadding()
        samples.forEach { bytes -> assertEquals(java.encodeToString(bytes), contractTextBase64.encode(bytes)) }
    }

    @Test
    fun readsJavaTextWithAndWithoutPadding() {
        samples.forEach { bytes ->
            val unpadded = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            assertArrayEquals(bytes, contractTextBase64.decode(unpadded))
            assertArrayEquals(bytes, contractTextBase64.decode(Base64.getUrlEncoder().encodeToString(bytes)))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOtherTextLikeJava() {
        contractTextBase64.decode("not base64!")
    }
}
