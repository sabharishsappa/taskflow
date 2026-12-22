package com.taskflow.app.domain

object CategoryPalette {
    val colors = listOf(
        0xFF7C6FE0, 0xFF4F6BD8, 0xFF3A9BC4, 0xFF2F9E7A, 0xFF6FA34B, 0xFFC99A2E,
        0xFFE07A4F, 0xFFD9576B, 0xFFC9609E, 0xFF9B6BC9, 0xFF5E8C8A, 0xFF7A8496,
    )
    val names = listOf("Lavender", "Indigo", "Sky", "Emerald", "Leaf", "Mustard", "Coral", "Rose", "Orchid", "Violet", "Teal", "Slate")
    fun name(c: Long) = colors.indexOf(c).takeIf { it >= 0 }?.let { names[it] } ?: "Custom"
}
