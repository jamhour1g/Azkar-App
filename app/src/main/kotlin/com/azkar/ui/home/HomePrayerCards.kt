package com.azkar.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.domain.notifications.PrayerKey
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.nextPrayerIn
import com.azkar.generated.resources.nextPrayerLabel
import com.azkar.generated.resources.prayerNotificationTurnOff
import com.azkar.generated.resources.prayerNotificationTurnOn
import com.azkar.generated.resources.prayerNotificationsShort
import com.azkar.generated.resources.prayerSoundTurnOff
import com.azkar.generated.resources.prayerSoundTurnOn
import com.azkar.generated.resources.previewPrayerLocation
import com.azkar.generated.resources.remembranceSoundTurnOff
import com.azkar.generated.resources.remembranceSoundTurnOn
import com.azkar.generated.resources.todayPrayerTimes
import com.azkar.ui.components.AzkarCard
import com.azkar.ui.components.AzkarClock
import com.azkar.ui.components.AzkarIcons
import com.azkar.ui.components.TooltipIconButton
import com.azkar.ui.components.pressFeedback
import com.azkar.ui.preview.previewCountdown
import com.azkar.ui.preview.previewPrayerRows
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import com.azkar.ui.theme.CardSize
import org.jetbrains.compose.resources.stringResource
import java.time.Duration
import java.time.LocalTime

/** The disc an individual prayer's glyph sits in. */
private val PRAYER_DISC_SIZE = 34.dp

/**
 * The gap between two prayer rows.
 *
 * Wide enough that the 1dp row borders read as two edges rather than one line — anything under 4dp
 * looks like a rendering artefact at this scale, and the rows collapse back into a slab.
 */
private val ROW_GAP = 6.dp

/**
 * The reserved leading width of every prayer row: the optional accent bar plus the disc and its gap.
 *
 * Fixed rather than intrinsic so a highlighted row's 3dp bar does not push its own name out of
 * alignment with the other four.
 */
private val LEADING_WIDTH = 3.dp + 8.dp + PRAYER_DISC_SIZE

/**
 * A prayer's glyph and its hue.
 *
 * The colours are the one place the dashboard deliberately leaves the theme palette: a sunrise is
 * amber and an Isha moon is indigo in either theme, and letting them invert would break the one
 * cue that lets a row be recognised before it is read. They are therefore fixed here rather than
 * added as tokens — they are illustration, not interface.
 */
private data class PrayerAccent(
    val icon: ImageVector,
    val color: Color,
)

@Composable
private fun prayerAccent(key: PrayerKey): PrayerAccent =
    when (key) {
        PrayerKey.FAJR -> PrayerAccent(AzkarIcons.Sunrise, Color(0xFFF59E0B))
        PrayerKey.DHUHR -> PrayerAccent(AzkarIcons.Sun, Color(0xFFFBBF24))
        PrayerKey.ASR -> PrayerAccent(AzkarIcons.Sun, Color(0xFFFB923C))
        PrayerKey.MAGHRIB -> PrayerAccent(AzkarIcons.Sunset, Color(0xFFF97316))
        PrayerKey.ISHA -> PrayerAccent(AzkarIcons.Moon, Color(0xFF6366F1))
    }

internal data class PrayerCardControls(
    val notificationsEnabled: Boolean,
    val globalSoundEnabled: Boolean,
    val onGlobalToggle: (Boolean) -> Unit,
    val onGlobalSoundToggled: (Boolean) -> Unit,
    val onNotificationToggled: (PrayerKey, Boolean) -> Unit,
    val onSoundToggled: (PrayerKey, Boolean) -> Unit,
)

/**
 * The dashboard's primary card: today's five prayers, the countdown to the next one, and the
 * per-prayer notification switches.
 *
 * Replaces the old three-card stack (`RemainingToPrayerCard` + `PrayerNotificationsCard` +
 * `PrayerTableCard`). Those existed as separate surfaces only because the JavaFX `.settings-card`
 * wrapper could not be merged with `.prayer-table-card`; in one column they read as three unrelated
 * cards rather than as one prayer card with a header. The global notification control moved into the
 * header, where it now scopes the whole table it governs.
 *
 * The header adapts to the card's available width.
 */
@Composable
internal fun PrayerTimesCard(
    rows: List<PrayerRowState>,
    countdown: CountdownState,
    locationLabel: String,
    controls: PrayerCardControls,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors

    AzkarCard(modifier = modifier.fillMaxWidth(), size = CardSize.MD, contentPadding = 18.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Inside the card, not outside it: `maxWidth` here is the *content* width, which is the
            // number the header has to fit its controls and its title into.
            PrayerCardHeader(
                locationLabel = locationLabel,
                countdown = countdown,
                controls = controls,
            )

            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.background)
                        .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(ROW_GAP),
            ) {
                rows.forEach { row ->
                    PrayerTableRow(
                        row = row,
                        onNotificationToggled = controls.onNotificationToggled,
                        onSoundToggled = controls.onSoundToggled,
                    )
                }
            }
        }
    }
}

@AzkarVariantsPreview
@Composable
internal fun PrayerTimesCardPreview(
    @PreviewParameter(PrayerTimesCardStateProvider::class) state: PrayerTimesCardPreviewState,
) {
    Column(modifier = Modifier.width(state.width)) {
        PrayerTimesCard(
            rows = state.rows.map { it.localizedPreview() },
            locationLabel = stringResource(Res.string.previewPrayerLocation),
            countdown = state.countdown.localizedPreview(),
            controls =
                PrayerCardControls(
                    notificationsEnabled = state.notificationsEnabled,
                    globalSoundEnabled = state.globalSoundEnabled,
                    onGlobalToggle = {},
                    onGlobalSoundToggled = {},
                    onNotificationToggled = { _, _ -> },
                    onSoundToggled = { _, _ -> },
                ),
        )
    }
}

@Composable
internal fun PrayerRowState.localizedPreview(): PrayerRowState =
    copy(
        name = stringResource(key.nameResource),
        timeLabel = if (isNext) stringResource(Res.string.nextPrayerLabel) else "",
        value = AzkarClock.timeFormatter(AzkarTheme.locale).format(LocalTime.parse(timeLabel)),
    )

@Composable
internal fun CountdownState.localizedPreview(): CountdownState =
    copy(
        text =
            if (remaining.isZero) {
                ""
            } else {
                "%02d:%02d:%02d".format(
                    AzkarTheme.locale,
                    remaining.toHours(),
                    remaining.toMinutesPart(),
                    remaining.toSecondsPart(),
                )
            },
    )

internal data class PrayerTimesCardPreviewState(
    val width: Dp,
    val rows: List<PrayerRowState>,
    val countdown: CountdownState,
    val notificationsEnabled: Boolean,
    val globalSoundEnabled: Boolean = true,
)

internal class PrayerTimesCardStateProvider : PreviewParameterProvider<PrayerTimesCardPreviewState> {
    private val rows =
        previewPrayerRows().map { row ->
            row.copy(soundEnabled = row.key == PrayerKey.FAJR || row.key == PrayerKey.ASR)
        }
    override val values =
        sequenceOf(
            PrayerTimesCardPreviewState(520.dp, rows, previewCountdown(), notificationsEnabled = true),
            PrayerTimesCardPreviewState(
                520.dp,
                rows.map { it.copy(notificationsEnabled = false) },
                previewCountdown(),
                notificationsEnabled = false,
            ),
            PrayerTimesCardPreviewState(
                640.dp,
                rows.map { it.copy(isNext = it.key == PrayerKey.FAJR) },
                CountdownState(text = "Fajr in 8h 00m", remaining = Duration.ofHours(8)),
                notificationsEnabled = true,
            ),
            PrayerTimesCardPreviewState(
                520.dp,
                emptyList(),
                CountdownState(text = "", remaining = Duration.ZERO),
                notificationsEnabled = true,
            ),
        )
}

@Composable
private fun PrayerCardTitle(
    locationLabel: String,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Column(modifier = modifier) {
        Text(
            text = stringResource(Res.string.todayPrayerTimes),
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = locationLabel,
            color = colors.textSecondary,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Keep the location and title together. Each control group can move to the next line. */
@Composable
private fun PrayerCardHeader(
    locationLabel: String,
    countdown: CountdownState,
    controls: PrayerCardControls,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionBadge(icon = AzkarIcons.Mosque)
            PrayerCardTitle(locationLabel)
        }
        if (countdown.text.isNotBlank()) CountdownPill(text = countdown.text)
        Row(
            modifier = Modifier.padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AllNotificationsButton(
                enabled = controls.notificationsEnabled,
                onToggle = { controls.onGlobalToggle(!controls.notificationsEnabled) },
            )
            RemembranceSoundButton(controls.globalSoundEnabled, controls.onGlobalSoundToggled)
        }
    }
}

@Composable
private fun RemembranceSoundButton(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    TooltipIconButton(
        icon = if (enabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
        tooltip =
            stringResource(
                if (enabled) Res.string.remembranceSoundTurnOff else Res.string.remembranceSoundTurnOn,
            ),
        onClick = { onToggle(!enabled) },
        iconSize = 18.dp,
        buttonSize = 36.dp,
    )
}

/**
 * The header's master control for prayer notifications: one button that says what it governs.
 *
 * This was an [com.azkar.ui.components.AzkarToggleSwitch]. A switch is right for a form field, but
 * this one sits in a card header beside five rows that each already carry their own bell, so the switch read as a
 * settings row that belonged to nothing in particular — there was no label to say it covered the
 * whole table, and "on" was the only thing the blue track ever asserted.
 *
 * A labelled button fixes both halves. [AzkarIcons.Bell] / [AzkarIcons.BellOff] carry the state the
 * same way the per-row glyphs already do, so the header and its rows speak one language, and the
 * label names the scope. The off state is an outlined pill rather than a filled one so "disabled"
 * reads as *this control* being off instead of bleeding into the countdown pill beside it.
 */
@Composable
private fun AllNotificationsButton(
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(12.dp)

    val background by
        animateColorAsState(
            targetValue =
                if (enabled) {
                    colors.highlight
                } else if (hovered) {
                    colors.hoverNeutral
                } else {
                    Color.Transparent
                },
            label = "notificationsButtonBackground",
        )
    // primaryStrong rather than primary: the enabled pill fills `highlight`, and `primary` is a fill
    // colour that does not clear the 4.5:1 this small text owes on top of it.
    val contentColor by
        animateColorAsState(
            targetValue = if (enabled) colors.primaryStrong else colors.textSecondary,
            label = "notificationsButtonContent",
        )

    Row(
        modifier =
            modifier
                // Ahead of `clip` so the border the enabled state paints travels with the label,
                // instead of staying put around a pill that dips.
                .pressFeedback(interaction)
                .clip(shape)
                .background(background)
                .border(1.dp, if (enabled) colors.primary.copy(alpha = 0.35f) else colors.border, shape)
                .toggleable(
                    value = enabled,
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Switch,
                    onValueChange = { onToggle() },
                ).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(
            imageVector = if (enabled) AzkarIcons.Bell else AzkarIcons.BellOff,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = stringResource(Res.string.prayerNotificationsShort),
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * The pale-blue "Next prayer in: 1h 32m 04s" pill that anchors the prayer card's header.
 *
 * Both labels are single-line with an ellipsis so that, however little room the header can spare,
 * the pill loses width rather than gaining the height a wrapped label costs.
 */
@Composable
private fun CountdownPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .background(colors.highlight)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = AzkarIcons.Clock,
            contentDescription = null,
            tint = colors.primaryStrong,
            modifier = Modifier.size(16.dp),
        )
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = stringResource(Res.string.nextPrayerIn),
                color = colors.primaryStrong,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = text,
                color = colors.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * One prayer inside the table.
 *
 * Every row is its own surface on the table's backdrop, separated by [ROW_GAP]. The rows used to be
 * 2dp apart inside a single pale block, which fused the five of them into one slab: the eye found a
 * rectangle, not five prayers. A surface per row restores the boundary the data already had, and the
 * highlighted row keeps the JavaFX `next-prayer` cue — a leading accent bar — but no longer inverts
 * its text to white. Inverting meant the row had to be a saturated *fill*, which cannot hold the
 * pale tint the reference design uses for it, so the row is tinted and the accent bar carries the
 * emphasis instead.
 */
@Composable
private fun PrayerTableRow(
    row: PrayerRowState,
    onNotificationToggled: (PrayerKey, Boolean) -> Unit,
    onSoundToggled: (PrayerKey, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    val accent = prayerAccent(row.key)
    val notificationTooltip =
        if (row.notificationsEnabled) Res.string.prayerNotificationTurnOff else Res.string.prayerNotificationTurnOn
    val soundTooltip = if (row.soundEnabled) Res.string.prayerSoundTurnOff else Res.string.prayerSoundTurnOn

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (row.isNext) colors.nextPrayerSurface else colors.cardBackground)
                .border(
                    width = 1.dp,
                    color = if (row.isNext) colors.primary.copy(alpha = 0.45f) else colors.border,
                    shape = RoundedCornerShape(12.dp),
                ).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PrayerRowLeading(
            isNext = row.isNext,
            accent = accent,
            modifier = Modifier.width(LEADING_WIDTH),
        )
        PrayerRowLabel(row = row, modifier = Modifier.weight(1f))
        Text(
            text = row.value,
            color = colors.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        TooltipIconButton(
            icon = if (row.notificationsEnabled) AzkarIcons.Bell else AzkarIcons.BellOff,
            tooltip = stringResource(notificationTooltip, row.name),
            onClick = { onNotificationToggled(row.key, !row.notificationsEnabled) },
            buttonSize = 32.dp,
            iconSize = 17.dp,
            tint = if (row.notificationsEnabled) colors.primaryStrong else colors.textSecondary,
        )
        TooltipIconButton(
            icon = if (row.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
            tooltip = stringResource(soundTooltip, row.name),
            onClick = { onSoundToggled(row.key, !row.soundEnabled) },
            buttonSize = 32.dp,
            iconSize = 17.dp,
            tint = if (row.soundEnabled) colors.primaryStrong else colors.textSecondary,
        )
    }
}

/**
 * A prayer's name, and the one line of context under it.
 *
 * Only the next prayer has a subtitle, because only the next prayer has anything to say that its
 * time does not. The other four used to print their time here as well as in the value beside it — once
 * as `5:12 AM` and once as `17:12` — and a row showing the same instant twice in two conventions is a
 * row whose reader has to guess which of the two to trust. Rendering conditionally rather than as an
 * empty string keeps the four ordinary rows one line tall, so the names stay on a single baseline down
 * the card; an empty `Text` would have kept the line and left them sitting a line below their own.
 */
@Composable
private fun PrayerRowLabel(
    row: PrayerRowState,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Column(modifier = modifier) {
        Text(
            text = row.name,
            color = colors.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (row.timeLabel.isNotBlank()) {
            Text(
                text = row.timeLabel,
                color = colors.primaryStrong,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The leading edge of a prayer row: the "next" accent bar and the prayer's own disc.
 *
 * Both halves occupy the same fixed [LEADING_WIDTH] whether or not the bar is drawn, so the names
 * of all five rows stay on one vertical line instead of the current prayer indenting by 3dp.
 */
@Composable
private fun PrayerRowLeading(
    isNext: Boolean,
    accent: PrayerAccent,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isNext) {
            Box(
                modifier =
                    Modifier
                        .width(3.dp)
                        .height(30.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.primary),
            )
        } else {
            Spacer(Modifier.width(3.dp))
        }
        Box(
            modifier =
                Modifier
                    .size(PRAYER_DISC_SIZE)
                    .clip(CircleShape)
                    .background(accent.color.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = accent.icon,
                contentDescription = null,
                tint = accent.color,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/**
 * The round tinted disc that leads every card header in the rail.
 *
 * A 44dp disc is too heavy to sit inside a card that already has a title, so this is 38dp — still
 * large enough to read as an icon button at a glance, small enough not to compete with the title.
 */
@Composable
private fun SectionBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    Box(
        modifier =
            modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.highlight),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.primaryStrong,
            modifier = Modifier.size(19.dp),
        )
    }
}
