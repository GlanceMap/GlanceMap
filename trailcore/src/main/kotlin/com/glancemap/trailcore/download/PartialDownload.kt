package com.glancemap.trailcore.download

import java.io.File
import java.net.HttpURLConnection

/**
 * True when this answer to a range request comes from a file the server replaced after [partial] was downloaded.
 * Appending it would mix two versions, so the download has to start again. Without a date the download resumes.
 */
fun HttpURLConnection.isNewerThan(partial: File): Boolean =
    responseCode == HttpURLConnection.HTTP_PARTIAL &&
        getHeaderFieldDate("Last-Modified", 0L) > partial.lastModified()
