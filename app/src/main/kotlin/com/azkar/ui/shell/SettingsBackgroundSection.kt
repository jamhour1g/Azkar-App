package com.azkar.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.azkar.background.BackgroundHelper
import com.azkar.background.BackgroundPreference
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.settingsBackgroundError
import com.azkar.generated.resources.settingsBackgroundFast
import com.azkar.generated.resources.settingsBackgroundHint
import com.azkar.generated.resources.settingsBackgroundPortable
import com.azkar.generated.resources.settingsBackgroundSaver
import com.azkar.generated.resources.settingsBackgroundTitle
import com.azkar.generated.resources.settingsBackgroundTrayRequired
import com.azkar.generated.resources.settingsBackgroundUnavailable
import com.azkar.ui.library.AzkarDropdown
import com.azkar.ui.notifications.DesktopPlatform
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsBackgroundSection(preference: BackgroundPreference) {
    val linux = DesktopPlatform.current == DesktopPlatform.LINUX
    val enabled by preference.enabled.collectAsState(initial = false)
    var available by remember { mutableStateOf<Boolean?>(null) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope { CoroutineName("BackgroundMode") }
    LaunchedEffect(Unit) { available = BackgroundHelper.available() }
    SettingsSectionBlock(
        title = stringResource(Res.string.settingsBackgroundTitle),
        subtitle =
            stringResource(
                when {
                    failed -> Res.string.settingsBackgroundError
                    !linux && available == false -> Res.string.settingsBackgroundTrayRequired
                    !linux -> Res.string.settingsBackgroundPortable
                    available == false -> Res.string.settingsBackgroundUnavailable
                    else -> Res.string.settingsBackgroundHint
                },
            ),
        headingAction = {
            AzkarDropdown(
                selected = enabled,
                options = listOf(false, true),
                enabled = available == true || enabled,
                label = {
                    stringResource(
                        if (it) Res.string.settingsBackgroundSaver else Res.string.settingsBackgroundFast,
                    )
                },
                onSelect = { choice ->
                    scope.launch { failed = !preference.setEnabled(choice) }
                },
            )
        },
    )
}
