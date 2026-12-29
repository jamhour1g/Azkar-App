package com.azkar.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Subtle elevation keeps the outline legible on both light and dark backgrounds. */
enum class CardSize(
    val padding: Dp,
    val elevation: Dp,
) {
    SM(16.dp, 0.dp),
    MD(20.dp, 1.dp),
    LG(24.dp, 2.dp),
}
