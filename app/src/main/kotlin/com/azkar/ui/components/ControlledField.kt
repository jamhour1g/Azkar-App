package com.azkar.ui.components

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow

/** Keep selection and IME composition while the owner accepts, filters or replaces edits. */
@Composable
internal fun rememberControlledField(
    value: String,
    onValueChange: (String) -> Unit,
): TextFieldState {
    val field = remember { TextFieldState(value) }
    val onEdit by rememberUpdatedState(onValueChange)
    var observed by remember { mutableStateOf(value) }
    val lastEdit = observed
    SideEffect {
        // Never overwrite a keystroke that the collector has not delivered yet.
        if (value != lastEdit && field.text.toString() == lastEdit) {
            observed = value
            field.setTextAndPlaceCursorAtEnd(value)
        }
    }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { text ->
            if (text != observed) {
                observed = text
                onEdit(text)
            }
        }
    }
    return field
}
