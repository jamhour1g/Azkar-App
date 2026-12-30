package com.azkar.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.settingsClose
import com.azkar.generated.resources.settingsUpdateCopyCommands
import com.azkar.generated.resources.settingsUpdateLinuxInfoBody
import com.azkar.generated.resources.settingsUpdateLinuxInfoLink
import com.azkar.generated.resources.settingsUpdateLinuxInfoTitle
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarIcons
import com.azkar.ui.components.DialogFrame
import com.azkar.ui.components.PrimaryButton
import com.azkar.ui.components.SecondaryButton
import com.azkar.ui.theme.AzkarComponentShowcasePreview
import com.azkar.ui.theme.AzkarTheme
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun LinuxRepositoryInfoContent(
    onCopyCommands: () -> Unit,
    onOpenGuide: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogFrame(
        title = stringResource(Res.string.settingsUpdateLinuxInfoTitle),
        icon = AzkarIcons.Settings,
        onDismiss = onDismiss,
        actions = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SecondaryButton(
                    text = stringResource(Res.string.settingsUpdateCopyCommands),
                    leadingIcon = ActionIcons.copy,
                    onClick = onCopyCommands,
                )
                PrimaryButton(text = stringResource(Res.string.settingsClose), onClick = onDismiss)
            }
        },
    ) {
        Text(
            stringResource(Res.string.settingsUpdateLinuxInfoBody),
            color = AzkarTheme.colors.textSecondary,
            fontSize = 14.sp,
        )
        TextButton(onClick = onOpenGuide) {
            Text(stringResource(Res.string.settingsUpdateLinuxInfoLink), color = AzkarTheme.colors.primaryStrong)
        }
    }
}

@AzkarComponentShowcasePreview
@Composable
internal fun UpdateLinuxRepositoryInfoPreview() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        LinuxRepositoryInfoContent(onCopyCommands = {}, onOpenGuide = {}, onDismiss = {})
    }
}
