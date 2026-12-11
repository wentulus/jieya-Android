package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun BottomLeftSettingsButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    forceDarkStyle: Boolean = false
) {
    val accent = MaterialTheme.colorScheme.primary
    val bgColor = if (forceDarkStyle) {
        Color(0xFF141724).copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
    }
    val iconTint = if (forceDarkStyle) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurface

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 18.dp, bottom = 18.dp)
            .size(48.dp)
            .testTag("scene_bottom_settings_button")
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(bgColor, accent.copy(alpha = 0.14f))
                )
            )
            .border(
                width = 1.dp,
                color = if (forceDarkStyle) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = stringResource(R.string.settings_title),
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
    }
}
