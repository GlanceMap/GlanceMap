package com.glancemap.glancemapcompanionapp.filepicker

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.em

@Composable
internal fun quickGuideInlineTextContent(
    @StringRes textResId: Int,
    inlineIcons: List<QuickGuideInlineIcon>,
): Pair<androidx.compose.ui.text.AnnotatedString, Map<String, InlineTextContent>> {
    val placeholders = inlineIcons.indices.map { "${GUIDE_INLINE_PLACEHOLDER_PREFIX}${it}__" }
    val text =
        when (placeholders.size) {
            1 -> stringResource(textResId, placeholders[0])
            2 -> stringResource(textResId, placeholders[0], placeholders[1])
            else -> error("Quick guide inline content requires one or two icons.")
        }
    val annotatedText =
        buildAnnotatedString {
            var textStart = 0
            guideInlinePlaceholderOccurrences(text, placeholders).forEach { occurrence ->
                val inlineIcon = inlineIcons[occurrence.inlineIconIndex]
                val placeholder = placeholders[occurrence.inlineIconIndex]
                append(text.substring(textStart, occurrence.startIndex))
                appendInlineContent(inlineIcon.id, placeholder)
                textStart = occurrence.startIndex + placeholder.length
            }
            append(text.substring(textStart))
        }
    val inlineContent =
        inlineIcons.associate { inlineIcon ->
            inlineIcon.id to
                guideInlineIcon(
                    imageVector = inlineIcon.imageVector,
                    contentDescription = stringResource(inlineIcon.contentDescriptionResId),
                )
        }
    return annotatedText to inlineContent
}

private fun guideInlineIcon(
    imageVector: ImageVector,
    contentDescription: String,
): InlineTextContent =
    InlineTextContent(
        Placeholder(
            width = 1.1.em,
            height = 1.1.em,
            placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = imageVector,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

internal data class QuickGuideInlineIcon(
    val id: String,
    val imageVector: ImageVector,
    @StringRes val contentDescriptionResId: Int,
)

internal data class GuideInlinePlaceholderOccurrence(
    val inlineIconIndex: Int,
    val startIndex: Int,
)

internal fun guideInlinePlaceholderOccurrences(
    text: String,
    placeholders: List<String>,
): List<GuideInlinePlaceholderOccurrence> =
    placeholders
        .mapIndexedNotNull { index, placeholder ->
            text
                .indexOf(placeholder)
                .takeIf { it >= 0 }
                ?.let { startIndex ->
                    GuideInlinePlaceholderOccurrence(
                        inlineIconIndex = index,
                        startIndex = startIndex,
                    )
                }
        }.sortedBy(GuideInlinePlaceholderOccurrence::startIndex)

private const val GUIDE_INLINE_PLACEHOLDER_PREFIX = "__guide_inline_placeholder_"
