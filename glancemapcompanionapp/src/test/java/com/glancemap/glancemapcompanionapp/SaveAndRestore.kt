package com.glancemap.glancemapcompanionapp

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import java.io.Serializable

/** What a rotation or a fold does to a saved value: only what Android can store gets through. */
internal fun <T : Any> Saver<T, out Any>.saveAndRestore(value: T): T? {
    @Suppress("UNCHECKED_CAST")
    val saver = this as Saver<T, Any>
    val scope =
        object : SaverScope {
            override fun canBeSaved(value: Any): Boolean = value is Serializable
        }
    return with(saver) { scope.save(value) }?.let(saver::restore)
}
