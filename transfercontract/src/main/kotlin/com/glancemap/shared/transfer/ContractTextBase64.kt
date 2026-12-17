package com.glancemap.shared.transfer

import kotlin.io.encoding.Base64

/**
 * URL-safe Base64 for text sent between the phone and the watch: written without padding, read with or without it.
 * This is Kotlin's own implementation because java.util.Base64 is missing on Android 7, where the phone app also runs.
 */
internal val contractTextBase64: Base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL)
