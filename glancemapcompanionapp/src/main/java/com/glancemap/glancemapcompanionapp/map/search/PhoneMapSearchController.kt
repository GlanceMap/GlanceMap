package com.glancemap.glancemapcompanionapp.map.search

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

internal data class PhoneMapSearchUiState(
    val query: String = "",
    val online: Boolean = true,
    val loading: Boolean = false,
    val searched: Boolean = false,
    val reply: PhoneMapSearchReply = PhoneMapSearchReply(),
)

/**
 * Editing, closing or changing source invalidates pending work before it can publish stale results.
 * An edit with a live bias searches on its own once typing pauses; the last results stay visible meanwhile.
 */
internal class PhoneMapSearchController(
    private val scope: CoroutineScope,
    private val search: suspend (PhoneMapSearchRequest, (PhoneMapSearchReply) -> Unit) -> PhoneMapSearchReply,
) {
    private val mutableState = MutableStateFlow(PhoneMapSearchUiState())
    val state = mutableState.asStateFlow()
    private var sourceFiles = emptySet<String>()
    private var generation = 0L
    private var job: Job? = null

    fun setContext(
        online: Boolean,
        poiFiles: Set<String>,
    ) {
        if (state.value.online == online && sourceFiles == poiFiles) return
        cancel()
        sourceFiles = poiFiles.toSet()
        mutableState.value = PhoneMapSearchUiState(query = state.value.query, online = online)
    }

    fun edit(
        query: String,
        liveBias: PhoneMapCoordinate? = null,
    ) {
        cancel()
        val current = state.value
        val text = query.take(PHONE_MAP_SEARCH_QUERY_LIMIT)
        val live =
            liveBias != null &&
                text.trim().length >= PHONE_MAP_LIVE_SEARCH_MIN_LENGTH &&
                liveBias.isValidSearchPoint()
        mutableState.value =
            if (live) {
                current.copy(query = text)
            } else {
                PhoneMapSearchUiState(query = text, online = current.online)
            }
        if (!live) return
        val pendingGeneration = generation
        job =
            scope.launch {
                delay(PHONE_MAP_LIVE_SEARCH_PAUSE_MS)
                if (generation == pendingGeneration) {
                    job = null
                    submit(liveBias)
                }
            }
    }

    fun submit(bias: PhoneMapCoordinate) {
        val current = state.value
        val query = current.query.trim()
        if (current.loading || query.length < 2 || !bias.isValidSearchPoint()) return
        cancel()
        val requestGeneration = generation
        val request = PhoneMapSearchRequest(query, current.online, bias, sourceFiles)
        val started = System.nanoTime()
        PhoneDebugCapture.log("PhoneMapSearch", "event=search_started online=${request.online}")
        // The previous results stay until this search has some, so typing does not blank the list.
        mutableState.value = current.copy(loading = true, searched = true)
        job =
            scope.launch {
                val reply =
                    try {
                        search(request) { partial ->
                            if (generation == requestGeneration && partial.results.isNotEmpty()) {
                                mutableState.value = state.value.copy(reply = partial)
                            }
                        }
                    } catch (failure: CancellationException) {
                        throw failure
                    } catch (_: IOException) {
                        PhoneMapSearchReply(onlineFailed = request.online, localFailed = true)
                    }
                if (generation == requestGeneration) {
                    mutableState.value = state.value.copy(loading = false, reply = reply)
                    // Search events omit query text, addresses and source filenames.
                    PhoneDebugCapture.log(
                        "PhoneMapSearch",
                        "event=search_complete online=${request.online} results=${reply.results.size} " +
                            "online_failed=${reply.onlineFailed} local_failed=${reply.localFailed} " +
                            "duration_ms=${(System.nanoTime() - started) / 1_000_000}",
                    )
                }
            }
    }

    fun cancel() {
        generation += 1L
        job?.cancel()
        job = null
        mutableState.value = state.value.copy(loading = false)
    }
}

/** Typing searches by itself after this pause, from this many characters; Search still submits at once. */
internal const val PHONE_MAP_LIVE_SEARCH_PAUSE_MS = 350L
internal const val PHONE_MAP_LIVE_SEARCH_MIN_LENGTH = 3
