package com.glancemap.glancemapwearos.testing

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.res.Resources
import java.io.File

/** Context backed by a temporary folder and in-memory preferences, for JVM tests of file-backed repositories. */
internal class TestAndroidContext(
    private val root: File,
) : ContextWrapper(null) {
    private val preferences = mutableMapOf<String, InMemorySharedPreferences>()

    override fun getApplicationContext(): Context = this

    override fun getDir(
        name: String,
        mode: Int,
    ): File = File(root, "app_$name").apply { mkdirs() }

    override fun getCacheDir(): File = File(root, "cache").apply { mkdirs() }

    override fun getFilesDir(): File = File(root, "files").apply { mkdirs() }

    override fun getExternalFilesDir(type: String?): File? = null

    override fun getSystemService(name: String): Any? = null

    override fun getSharedPreferences(
        name: String,
        mode: Int,
    ): SharedPreferences = preferences.getOrPut(name) { InMemorySharedPreferences() }
}

/** Resources whose strings are their id, so tests can compare messages without a real APK. */
@Suppress("DEPRECATION")
internal class TestIdResources : Resources(null, null, null) {
    override fun getString(id: Int): String = "string:$id"

    override fun getString(
        id: Int,
        vararg formatArgs: Any?,
    ): String = "string:$id"
}

/** Synchronous [SharedPreferences]: edits apply at once and notify listeners on the calling thread. */
internal class InMemorySharedPreferences : SharedPreferences {
    private val values = mutableMapOf<String, Any?>()
    private val listeners = mutableSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

    override fun getAll(): MutableMap<String, *> = synchronized(values) { values.toMutableMap() }

    override fun getString(
        key: String,
        defValue: String?,
    ): String? = read(key) ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(
        key: String,
        defValues: MutableSet<String>?,
    ): MutableSet<String>? = (read<Set<String>>(key))?.toMutableSet() ?: defValues

    override fun getInt(
        key: String,
        defValue: Int,
    ): Int = read(key) ?: defValue

    override fun getLong(
        key: String,
        defValue: Long,
    ): Long = read(key) ?: defValue

    override fun getFloat(
        key: String,
        defValue: Float,
    ): Float = read(key) ?: defValue

    override fun getBoolean(
        key: String,
        defValue: Boolean,
    ): Boolean = read(key) ?: defValue

    override fun contains(key: String): Boolean = synchronized(values) { key in values }

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) {
        synchronized(listeners) { listeners += listener }
    }

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) {
        synchronized(listeners) { listeners -= listener }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> read(key: String): T? = synchronized(values) { values[key] as T? }

    private inner class Editor : SharedPreferences.Editor {
        private val changes = mutableMapOf<String, Any?>()
        private var clear = false

        override fun putString(
            key: String,
            value: String?,
        ) = apply { changes[key] = value }

        override fun putStringSet(
            key: String,
            values: MutableSet<String>?,
        ) = apply { changes[key] = values?.toSet() }

        override fun putInt(
            key: String,
            value: Int,
        ) = apply { changes[key] = value }

        override fun putLong(
            key: String,
            value: Long,
        ) = apply { changes[key] = value }

        override fun putFloat(
            key: String,
            value: Float,
        ) = apply { changes[key] = value }

        override fun putBoolean(
            key: String,
            value: Boolean,
        ) = apply { changes[key] = value }

        override fun remove(key: String) = apply { changes[key] = null }

        override fun clear() = apply { clear = true }

        override fun commit(): Boolean {
            val changed =
                synchronized(values) {
                    if (clear) values.clear()
                    changes.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
                    changes.keys.toList()
                }
            val current = synchronized(listeners) { listeners.toList() }
            changed.forEach { key ->
                current.forEach { it.onSharedPreferenceChanged(this@InMemorySharedPreferences, key) }
            }
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
