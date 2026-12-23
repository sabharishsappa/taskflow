package com.sappa.plume.agent.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val BrandGradient = Brush.linearGradient(listOf(Color(0xFF6A5AE0), Color(0xFF2F80ED), Color(0xFF00B4D8)))
val Good = Color(0xFF2EAD67)
val Bad = Color(0xFFD9534F)

@Composable
fun AgentTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF9AA4FF), onPrimary = Color(0xFF12142A), primaryContainer = Color(0xFF2B3170), onPrimaryContainer = Color(0xFFDDE0FF),
        background = Color(0xFF101218), surface = Color(0xFF171A22), surfaceVariant = Color(0xFF1F232D), onSurfaceVariant = Color(0xFFB9BECC), secondaryContainer = Color(0xFF262A36),
    ) else lightColorScheme(
        primary = Color(0xFF4F5BD5), onPrimary = Color.White, primaryContainer = Color(0xFFE0E3FF), onPrimaryContainer = Color(0xFF151A63),
        background = Color(0xFFF7F8FC), surface = Color.White, surfaceVariant = Color(0xFFF1F3FA), onSurfaceVariant = Color(0xFF5A6070), secondaryContainer = Color(0xFFEDEFF7),
    ), content = content)
