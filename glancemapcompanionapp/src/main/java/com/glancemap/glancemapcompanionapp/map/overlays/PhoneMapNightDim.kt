package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** Night mode darkens the 2D map, but not the controls drawn over it. */
@Composable
internal fun PhoneMapNightDim() {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
}
