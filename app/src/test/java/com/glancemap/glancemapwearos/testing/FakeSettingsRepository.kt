package com.glancemap.glancemapwearos.testing

import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation

/** One suspend setter call the code under test made, without its continuation. */
internal data class FakeSettingsCall(
    val name: String,
    val args: List<Any?>,
)

/**
 * [SettingsRepository] for JVM tests without a hand-written 260-member class.
 *
 * [values] is keyed by Kotlin property name (`"recordingAutoPauseMode"`, `"isFoo"`). A plain value
 * becomes a [MutableStateFlow] that [state] returns so a test can change it later; a [Flow] is used as
 * given. Suspend setters succeed and are recorded in [calls]. Anything else throws, so a test learns
 * which setting it forgot instead of reading an invented default.
 */
internal class FakeSettingsRepository(
    values: Map<String, Any?> = emptyMap(),
) {
    private val flows: Map<String, Flow<*>> =
        values.mapValues { (_, value) -> value as? Flow<*> ?: MutableStateFlow(value) }
    val calls: MutableList<FakeSettingsCall> = mutableListOf()

    val repository: SettingsRepository =
        Proxy.newProxyInstance(
            SettingsRepository::class.java.classLoader,
            arrayOf(SettingsRepository::class.java),
        ) { proxy, method, args -> answer(proxy, method, args.orEmpty().toList()) } as SettingsRepository

    @Suppress("UNCHECKED_CAST")
    fun <T> state(property: String): MutableStateFlow<T> {
        val flow = flows[property] as? MutableStateFlow<T>
        return checkNotNull(flow) { "$property was not given as a plain value" }
    }

    private fun answer(
        proxy: Any,
        method: Method,
        args: List<Any?>,
    ): Any? {
        val property = propertyName(method.name)
        return when {
            method.name == "toString" -> "FakeSettingsRepository(${flows.keys.sorted()})"
            method.name == "hashCode" -> System.identityHashCode(proxy)
            method.name == "equals" -> proxy === args.firstOrNull()
            args.isEmpty() && property in flows -> flows.getValue(property)
            args.lastOrNull() is Continuation<*> -> {
                synchronized(calls) { calls += FakeSettingsCall(method.name, args.dropLast(1)) }
                Unit
            }
            else -> throw UnsupportedOperationException("FakeSettingsRepository does not provide $property")
        }
    }

    private fun propertyName(methodName: String): String =
        if (methodName.length > GETTER_PREFIX.length && methodName.startsWith(GETTER_PREFIX)) {
            methodName.removePrefix(GETTER_PREFIX).replaceFirstChar(Char::lowercaseChar)
        } else {
            methodName
        }

    private companion object {
        const val GETTER_PREFIX = "get"
    }
}
