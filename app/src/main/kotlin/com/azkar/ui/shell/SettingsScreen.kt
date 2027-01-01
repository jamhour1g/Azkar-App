package com.azkar.ui.shell

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.domain.notifications.PrayerCalculationMethod
import com.azkar.domain.notifications.PrayerLocationSettings
import com.azkar.domain.notifications.QueueCadence
import com.azkar.domain.notifications.QueueMode
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.previewAmman
import com.azkar.generated.resources.settingsClose
import com.azkar.generated.resources.settingsDesktopPrayerSubtitle
import com.azkar.generated.resources.settingsSectionPath
import com.azkar.generated.resources.settingsSubtitle
import com.azkar.generated.resources.settingsTitle
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarMenuItem
import com.azkar.ui.components.AzkarSelect
import com.azkar.ui.components.TooltipIconActionButton
import com.azkar.ui.notifications.AudioPreferences
import com.azkar.ui.notifications.DesktopAudioPlayer
import com.azkar.ui.notifications.GeocodingClient
import com.azkar.ui.notifications.LocationDetector
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.notifications.NotificationSettingsState
import com.azkar.ui.notifications.StartupRegistration
import com.azkar.ui.notifications.presentation.NotificationPresentationSettings
import com.azkar.ui.preview.previewAzkarAppState
import com.azkar.ui.preview.rememberPreviewSettingsStore
import com.azkar.ui.theme.AzkarSpacing
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import com.azkar.ui.theme.AzkarWindowSize
import com.azkar.ui.theme.LocalUiLocale
import com.azkar.updates.UpdateManager
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import java.time.DayOfWeek

// `ui/shell/SettingsScreen.kt` — the screen the gear opens: a rail that names every block on this page
// under the family it belongs to, and one long scroll holding them all in the same order.

/** How much of the page the rail's edge takes, as a hairline rather than a shadow. */
private val RAIL_RULE_WIDTH = 1.dp

/**
 * The app-level preferences.
 *
 * It is one scroll rather than a tab strip because a strip hides the shape of the page. The reminders
 * blocks together run several times the height of the language block, so "Notifications" read as a peer of
 * "Language" and gave no hint that choosing it was a longer scroll than the others — and a reader who
 * wanted only the prayer city had to open the last tab to find out. Stacked, the length *is* the
 * information: the reader sees that the reminder settings are the big ones before choosing anything.
 *
 * The rail is what replaces the strip's job. It names every block under the family it is filed in — the
 * four families partition the page, so a row's parent is always the answer to "what kind of setting is
 * this" — jumps to it, and marks the one the reader is inside, so the page still has a table of contents
 * without spending the top of the window on a few buttons that hide everything.
 *
 * State arrives rather than being held here. The theme and locale are already on [AzkarAppState] — they
 * have to be, since they outlive the window — and the notification and prayer values come from the same
 * [NotificationPreferencesRepository] the runtime reads, so this composable holds no field of its own
 * beyond the scroll position.
 */
@Composable
fun SettingsScreen(
    state: AzkarAppState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialGroup: SettingsGroup = SettingsGroup.GENERAL,
    initialSection: SettingsSection? = null,
    sectionRequest: Int = 0,
) {
    val preferences = koinInject<NotificationPreferencesRepository>()
    val notificationState = rememberNotificationSettingsState(preferences)
    val notificationValues = rememberNotificationSettingsValues(preferences)
    val audioPlayer = koinInject<DesktopAudioPlayer>()
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(notificationState, windowInfo) {
        snapshotFlow { windowInfo.isWindowFocused }.collect { focused ->
            if (focused) notificationState.notifications.refreshStartOnLogin()
        }
    }

    SettingsScreenContent(
        inputs =
            SettingsScreenInputs(
                state = state,
                onClose = onClose,
                initialGroup = initialGroup,
                initialSection = initialSection,
                sectionRequest = sectionRequest,
                notificationState = notificationState,
                preferences = preferences,
                notificationValues = notificationValues,
                audioPlayer = audioPlayer,
                updateManager = koinInject(),
            ),
        modifier = modifier,
    )
}

@Composable
private fun SettingsScreenContent(
    inputs: SettingsScreenInputs,
    modifier: Modifier,
) {
    val onClose = inputs.onClose
    val initialGroup = inputs.initialGroup
    val requestedSection = inputs.initialSection
    val initialSection = requestedSection ?: initialGroup.sections.first()
    val sectionRequest = inputs.sectionRequest
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope { CoroutineName("SettingsScreenContent") }
    var selectedSection by remember(initialSection, sectionRequest) { mutableStateOf(initialSection) }
    val selectedGroup = selectedSection.group
    val colors = AzkarTheme.colors
    val compact = AzkarWindowSize.isCompactWidth || LocalDensity.current.fontScale > 1.4f
    val inset = if (compact) 18.dp else 32.dp

    // A new group has a different item list. Wait for composition to install it before scrolling.
    LaunchedEffect(selectedGroup, sectionRequest) {
        listState.scrollToItem(selectedGroup.sections.indexOf(selectedSection).coerceAtLeast(0))
    }
    val selectSection: (SettingsSection) -> Unit = { section ->
        selectedSection = section
        if (section.group == selectedGroup) {
            scope.launch { listState.animateScrollToItem(selectedGroup.sections.indexOf(section)) }
        }
    }
    Row(modifier = modifier.fillMaxSize().background(colors.background)) {
        if (!compact) {
            ScrollingSettingsRail(listState, selectedSection, selectSection)
            Box(modifier = Modifier.width(RAIL_RULE_WIDTH).fillMaxHeight().background(colors.border))
        }
        Column(modifier = Modifier.weight(1f)) {
            if (compact) {
                CompactSettingsNavigation(activeSettingsSection(listState, selectedSection), selectSection, onClose)
            } else {
                SettingsPageHeader(
                    onClose = onClose,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 16.dp),
                )
            }
            HorizontalDivider(color = colors.border)
            Box(modifier = Modifier.weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = inset, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(SECTION_GAP),
                ) {
                    settingsSections(inputs, selectedGroup)
                }
                VerticalScrollbar(
                    adapter = rememberScrollbarAdapter(listState),
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                )
            }
        }
    }
}

/** Scrolling past a heading only invalidates the rail, regardless of the number of sections. */
@Composable
private fun ScrollingSettingsRail(
    listState: LazyListState,
    selected: SettingsSection,
    onSelect: (SettingsSection) -> Unit,
) {
    SettingsNavRail(
        active = activeSettingsSection(listState, selected),
        selectedGroup = selected.group,
        onSelect = onSelect,
        onSelectGroup = { onSelect(it.sections.first()) },
    )
}

/** Keep every section one menu away without taking a permanent column from narrow windows. */
@Composable
private fun CompactSettingsNavigation(
    active: SettingsSection,
    onSelect: (SettingsSection) -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.settingsTitle),
            color = AzkarTheme.colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        AzkarSelect(
            modifier = Modifier.weight(1f),
            label = settingsSectionLabel(active),
            icon = settingsGroupIcon(active.group),
            items =
                SettingsGroup.entries.flatMap { it.sections }.map { section ->
                    AzkarMenuItem(
                        label =
                            stringResource(
                                Res.string.settingsSectionPath,
                                settingsGroupLabel(section.group),
                                settingsSectionLabel(section),
                            ),
                        icon = if (section == active) Icons.Filled.Check else settingsGroupIcon(section.group),
                        onClick = { onSelect(section) },
                    )
                },
        )
        TooltipIconActionButton(
            icon = ActionIcons.dismiss,
            tooltip = stringResource(Res.string.settingsClose),
            onClick = onClose,
        )
    }
}

private data class SettingsScreenInputs(
    val state: AzkarAppState,
    val onClose: () -> Unit,
    val initialGroup: SettingsGroup,
    val initialSection: SettingsSection?,
    val sectionRequest: Int,
    val notificationState: NotificationSettingsState,
    val preferences: NotificationPreferencesRepository,
    val notificationValues: NotificationSettingsValues,
    val audioPlayer: DesktopAudioPlayer,
    val updateManager: UpdateManager,
)

/** Keeps the scroll declaration's body about the shell, with each settings block in its own item. */
private fun LazyListScope.settingsSections(
    inputs: SettingsScreenInputs,
    selectedGroup: SettingsGroup,
) {
    selectedGroup.sections.forEach { section ->
        item(key = section.name) {
            SettingsColumn {
                SettingsSectionContent(inputs, section)
            }
        }
    }
}

@Composable
private fun SettingsSectionContent(
    inputs: SettingsScreenInputs,
    section: SettingsSection,
) {
    val state = inputs.state
    val notificationState = inputs.notificationState
    val notificationValues = inputs.notificationValues
    when (section) {
        SettingsSection.LANGUAGE -> {
            SettingsLanguageSection(state = state)
        }

        SettingsSection.BACKGROUND -> {
            SettingsBackgroundSection(inputs.preferences.background)
        }

        SettingsSection.STARTUP -> {
            SettingsStartupSection(
                startOnLogin = notificationState.notifications.startOnLogin,
                settings = notificationState,
            )
        }

        SettingsSection.UPDATES -> {
            UpdateSettingsSection(inputs.updateManager)
        }

        SettingsSection.THEME -> {
            SettingsThemeSection(state = state)
        }

        SettingsSection.TEXT -> {
            SettingsTypographySection(state = state)
        }

        SettingsSection.REMINDER_CARD -> {
            SettingsReminderCardSection(
                presentation = notificationValues.presentation,
                settings = notificationState,
                enabled = notificationValues.queue.enabled,
            )
        }

        SettingsSection.REMINDER_SCHEDULE -> {
            SettingsReminderScheduleSection(
                queue = notificationValues.queue,
                settings = notificationState,
            )
        }

        SettingsSection.PRAYER_LOCATION -> {
            SettingsPrayerLocationSection(
                location = notificationValues.prayerLocation,
                settings = notificationState,
            )
        }

        SettingsSection.PRAYER_CALCULATION -> {
            SettingsPrayerCalculationSection(
                location = notificationValues.prayerLocation,
                settings = notificationState,
            )
        }

        SettingsSection.PRAYER_PANEL -> {
            DesktopPrayerPreferences(inputs.preferences)
        }

        SettingsSection.AUDIO -> {
            SettingsAudioSection(notificationValues.audio, notificationState, inputs.audioPlayer)
        }
    }
}

@Composable
private fun DesktopPrayerPreferences(preferences: NotificationPreferencesRepository) {
    SettingsSectionBlock(
        title = settingsSectionLabel(SettingsSection.PRAYER_PANEL),
        subtitle = stringResource(Res.string.settingsDesktopPrayerSubtitle),
    ) {
        SettingsGroupCard(contentPadding = 16.dp) {
            DesktopPrayerPanelSetting(preferences)
        }
    }
}

/**
 * Every block's [SettingsSectionBlock], taking the whole pane beside the rail.
 *
 * These used to be capped at 900dp and held to the left of it, which was defensible for a settings row —
 * one short sentence beside one control does not want a 1200dp pane. But the cap was doing its work in
 * the wrong place: it kept the block itself narrow while leaving the pane's extra width as an empty
 * margin beside it, so the page read as a column of cards with the window's half missing rather than as
 * a page. Letting the block fill the pane it was given costs nothing at this size, because the text in
 * it is set beside its control and not run out to a measure, and the cards then line up with the page
 * header and the rail's rule instead of floating inside them.
 */
@Composable
private fun SettingsColumn(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) { content() }
}

/**
 * Which block the reader is inside, for the rail to mark.
 *
 * Derived from the scroll position rather than remembered: the scroll position is already state, and
 * keeping a second copy of "where am I" in sync with it is the sort of thing that survives a change to
 * the list order and then quietly highlights the wrong row.
 *
 * The last block is the awkward one. [LazyListState.firstVisibleItemIndex] names the block at the top of
 * the viewport, and the final block is short enough — with the page's bottom padding under it — that the
 * list runs out of scroll before it ever reaches the top. So reading the topmost item gave the same
 * answer for the whole of the last screenful, and "Prayer times" could not be highlighted however far
 * down the reader went: the rail said they were still in the block above. `canScrollForward` is what
 * distinguishes that case, because it is false exactly when there is nothing below left to reach.
 *
 */
@Composable
private fun activeSettingsSection(
    listState: LazyListState,
    selectedSection: SettingsSection,
): SettingsSection {
    // layoutInfo changes on every scroll frame, but the highlighted section changes only at boundaries.
    val active by remember(listState, selectedSection) {
        derivedStateOf {
            if (!listState.canScrollForward && !listState.canScrollBackward) {
                selectedSection
            } else {
                val visible = listState.layoutInfo.visibleItemsInfo
                val index =
                    when {
                        visible.isEmpty() -> {
                            0
                        }

                        !listState.canScrollBackward -> {
                            0
                        }

                        listState.canScrollForward -> {
                            visible.first().index
                        }

                        else -> {
                            visible.last().index
                        }
                    }
                selectedSection.group.sections.getOrElse(
                    index,
                ) { selectedSection.group.sections.first() }
            }
        }
    }
    return active
}

/**
 * The page's identity and its way out.
 *
 * The close is a round dismiss with a key caption rather than a labelled button, because the rail has
 * already taken the job a "Back" button used to do here: it is the first thing on the page and it names
 * where you are. What is left is a way out, and a way out that reads as one is not owed a sentence.
 */
@Composable
private fun SettingsPageHeader(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(AzkarSpacing.xl),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f).padding(top = 4.dp)) {
            Text(
                text = stringResource(Res.string.settingsTitle),
                color = colors.textPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.settingsSubtitle),
                color = colors.textSecondary,
                fontSize = 13.sp,
            )
        }
        SettingsCloseButton(onClick = onClose)
    }
}

/**
 * The holder behind the notification and prayer blocks.
 *
 * Both of the platform capabilities are injected here rather than taken from a parameter: the settings
 * page is the only screen that needs them, and a screen that is handed a detector it does not own would
 * let a caller pass one that is not the one the runtime uses. They are still nullable on the holder so a
 * preview host with no network and no login manager still draws every row.
 */
@Composable
private fun rememberNotificationSettingsState(
    preferences: NotificationPreferencesRepository,
): NotificationSettingsState {
    val locationDetector = koinInject<LocationDetector>()
    val startupRegistration = koinInject<StartupRegistration>()
    val geocodingClient = koinInject<GeocodingClient>()
    val scope = rememberCoroutineScope { CoroutineName("rememberNotificationSettingsState") }
    return remember(preferences, locationDetector, startupRegistration, geocodingClient) {
        NotificationSettingsState(
            scope = scope,
            preferences = preferences,
            locationDetector = locationDetector,
            startupRegistration = startupRegistration,
            geocodingClient = geocodingClient,
        )
    }
}

/**
 * Everything persisted on the moved blocks, snapshotted into one value.
 *
 * Three `collectAsState` calls would have left three locals to thread by hand into the blocks, and a single
 * immutable holder means a block only recomposes when the settings it actually reads change — the prayer
 * block does not recompose when the start-on-login flag is toggled far above it.
 *
 * [queue] joined them when the reminder schedule card moved here from the reminders screen. It is the one
 * value on this page the reminders screen also draws, which is the point of reading it from the repository
 * rather than from a local: the summary at the top of that screen and the card at the top of this one are
 * two readings of one record, and neither holds a copy.
 */
@Immutable
private data class NotificationSettingsValues(
    val queue: ReminderQueueConfig,
    val prayerLocation: PrayerLocationSettings,
    val presentation: NotificationPresentationSettings,
    val audio: AudioPreferences,
)

@Composable
private fun rememberNotificationSettingsValues(
    preferences: NotificationPreferencesRepository,
): NotificationSettingsValues {
    val queue by preferences.queue.collectAsState()
    val prayerLocation by preferences.prayerLocation.collectAsState()
    val presentation by preferences.presentation.collectAsState()
    val audio by preferences.audio.collectAsState()
    return NotificationSettingsValues(queue, prayerLocation, presentation, audio)
}

@AzkarVariantsPreview
@Composable
internal fun SettingsScreenPreview() {
    SettingsScreenPreviewContent(SettingsGroup.GENERAL)
}

@AzkarVariantsPreview
@Composable
internal fun SettingsScreenRemindersPreview() {
    SettingsScreenPreviewContent(SettingsGroup.REMINDERS)
}

@AzkarVariantsPreview
@Composable
internal fun SettingsScreenPrayerPreview() {
    SettingsScreenPreviewContent(SettingsGroup.PRAYER)
}

@Composable
private fun SettingsScreenPreviewContent(group: SettingsGroup) {
    val locale = LocalUiLocale.current
    val scope = rememberCoroutineScope()
    val store = rememberPreviewSettingsStore()
    val preferences = remember(store) { NotificationPreferencesRepository(store) }
    val httpClient = remember { HttpClient() }
    DisposableEffect(httpClient) {
        onDispose { httpClient.close() }
    }
    val updateManager = remember(store, scope, httpClient) { UpdateManager(store, httpClient, scope) }
    SeedSettingsPreview(preferences, scope)
    val notificationState = remember(scope, preferences) { NotificationSettingsState(scope, preferences) }
    val queue by preferences.queue.collectAsState()
    val prayerLocation by preferences.prayerLocation.collectAsState()
    val presentation by preferences.presentation.collectAsState()
    SettingsScreenContent(
        inputs =
            SettingsScreenInputs(
                state = previewAzkarAppState(locale = locale),
                onClose = {},
                initialGroup = group,
                initialSection = null,
                sectionRequest = 0,
                notificationState = notificationState,
                preferences = preferences,
                notificationValues =
                    NotificationSettingsValues(
                        queue,
                        prayerLocation,
                        presentation,
                        previewAudioPreferences(),
                    ),
                audioPlayer = remember { DesktopAudioPlayer() },
                updateManager = updateManager,
            ),
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun SeedSettingsPreview(
    preferences: NotificationPreferencesRepository,
    scope: CoroutineScope,
) {
    val city = stringResource(Res.string.previewAmman)
    LaunchedEffect(preferences, scope, city) {
        preferences.updateQueue {
            it.copy(
                enabled = true,
                mode = QueueMode.MANUAL,
                cadence = QueueCadence.INTERVAL,
                collectionIds = listOf(1L, 2L),
                activeDays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                intervalMinutes = 30,
                windowStartMinute = 9 * 60,
                windowEndMinute = 21 * 60,
            )
        }
        preferences.savePrayerLocation(
            PrayerLocationSettings(
                latitude = 31.95,
                longitude = 35.91,
                city = city,
                zoneId = "Asia/Amman",
                method = PrayerCalculationMethod.MUSLIM_WORLD_LEAGUE,
                autoDetect = false,
            ),
        )
        preferences.observe(scope)
    }
}
