package com.azkar.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.azkar.ui.theme.AzkarTheme
import java.text.NumberFormat

@Composable
internal fun rememberPercentFormat(): NumberFormat {
    val locale = AzkarTheme.locale
    return remember(locale) { NumberFormat.getPercentInstance(locale) }
}
