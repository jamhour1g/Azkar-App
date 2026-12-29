package com.azkar.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.clearSearch
import org.jetbrains.compose.resources.stringResource

/** A search has one clear action whenever the query is nonempty. */
@Composable
internal fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    AzkarOutlinedField(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        modifier = modifier,
        leadingIcon = Icons.Filled.Search,
        trailingContent =
            if (value.isEmpty()) {
                null
            } else {
                {
                    TooltipIconButton(
                        icon = ActionIcons.dismiss,
                        tooltip = stringResource(Res.string.clearSearch),
                        iconSize = 16.dp,
                        buttonSize = 32.dp,
                        onClick = { onValueChange("") },
                    )
                }
            },
    )
}
