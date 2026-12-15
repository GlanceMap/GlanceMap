package com.glancemap.glancemapcompanionapp.refuges

internal data class RefugesTypePreset(
    val label: String,
    val typeIds: Set<Int>,
)

internal fun buildRefugesTypePresets(
    allPointTypeIds: Set<Int>,
    hutsOnlyLabel: String,
    hutsAndWaterLabel: String,
    allTypesLabel: String,
): List<RefugesTypePreset> {
    val hutsOnly = allPointTypeIds.intersect(setOf(7, 10, 9))
    val hutsAndWater = allPointTypeIds.intersect(setOf(7, 10, 9, 23))
    return listOf(
        RefugesTypePreset(
            label = hutsOnlyLabel,
            typeIds = hutsOnly.ifEmpty { allPointTypeIds },
        ),
        RefugesTypePreset(
            label = hutsAndWaterLabel,
            typeIds = hutsAndWater.ifEmpty { allPointTypeIds },
        ),
        RefugesTypePreset(
            label = allTypesLabel,
            typeIds = allPointTypeIds,
        ),
    )
}
