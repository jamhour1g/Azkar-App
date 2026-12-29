package com.azkar.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionsActionNew
import com.azkar.generated.resources.collectionsSearchCollections
import com.azkar.generated.resources.collectionsTitle
import com.azkar.generated.resources.componentsPreviewSampleName
import com.azkar.generated.resources.libraryFiltersLabel
import com.azkar.generated.resources.libraryHeroSubtitle
import com.azkar.generated.resources.tagsActionManage
import com.azkar.ui.components.PatternedHeroBackdrop
import com.azkar.ui.components.PrimaryButton
import com.azkar.ui.components.SearchField
import com.azkar.ui.components.SecondaryButton
import com.azkar.ui.components.TooltipIconButton
import com.azkar.ui.library.model.CollectionScope
import com.azkar.ui.library.model.CollectionSort
import com.azkar.ui.preview.previewLibraryHeroControls
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import org.jetbrains.compose.resources.stringResource

/** The shelf has one title, with the two creation and organization actions beside the search. */
@Composable
fun LibraryHero(
    controls: LibraryHeroControls,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = AzkarTheme.colors
    val shape = RoundedCornerShape(20.dp)
    BoxWithConstraints(modifier.fillMaxWidth().clip(shape).border(1.dp, colors.border, shape)) {
        PatternedHeroBackdrop(actionsAtBottom = true)
        val stacked = maxWidth < 735.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Column(
            modifier = Modifier.fillMaxWidth().padding(if (compact) 16.dp else HERO_INSET),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            HeroHeading()
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = if (stacked) 1 else 2,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(HERO_ROW_GAP),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                HeroControlRow(controls, modifier = Modifier.weight(1f))
                LibraryActions(controls)
            }
        }
    }
}

@AzkarVariantsPreview
@Composable
internal fun LibraryHeroPreview() {
    Column(
        modifier = Modifier.width(1200.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LibraryHero(controls = previewLibraryHeroControls(), compact = false)
        LibraryHero(
            controls = previewLibraryHeroControls(query = stringResource(Res.string.componentsPreviewSampleName)),
            compact = true,
        )
    }
}

@Composable
private fun HeroHeading() {
    val colors = AzkarTheme.colors
    Text(
        text = stringResource(Res.string.collectionsTitle),
        color = colors.textPrimary,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        text = stringResource(Res.string.libraryHeroSubtitle),
        color = colors.textSecondary,
        fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth(0.78f),
    )
}

@Composable
private fun HeroControlRow(
    controls: LibraryHeroControls,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(HERO_ROW_GAP),
    ) {
        SearchField(
            value = controls.query,
            onValueChange = controls.onQueryChanged,
            placeholder = stringResource(Res.string.collectionsSearchCollections),
            modifier = Modifier.weight(1f),
        )
        FilterUmbrellaButton(controls = controls)
    }
}

@Composable
private fun LibraryActions(controls: LibraryHeroControls) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(HERO_ROW_GAP),
        verticalArrangement = Arrangement.spacedBy(HERO_ROW_GAP),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        SecondaryButton(
            text = stringResource(Res.string.tagsActionManage),
            leadingIcon = Icons.AutoMirrored.Filled.Label,
            onClick = controls.onManageTags,
        )
        PrimaryButton(
            text = stringResource(Res.string.collectionsActionNew),
            leadingIcon = Icons.Filled.Add,
            onClick = controls.onNew,
        )
    }
}

@Composable
private fun FilterUmbrellaButton(controls: LibraryHeroControls) {
    val colors = AzkarTheme.colors
    val narrowing = controls.narrowing
    val narrowed =
        narrowing.filtersOpen ||
            narrowing.scope != CollectionScope.ALL ||
            narrowing.sort != DEFAULT_SORT
    Box {
        TooltipIconButton(
            icon = Icons.Filled.Tune,
            tooltip = stringResource(Res.string.libraryFiltersLabel),
            onClick = narrowing.onFiltersToggle,
            modifier = Modifier.size(HERO_ACTION_SIZE),
            buttonSize = HERO_ACTION_SIZE,
            iconSize = HERO_ACTION_GLYPH,
            background = colors.cardBackground.copy(alpha = HERO_ACTION_WASH),
        )
        if (narrowed) {
            // Drawn outside the button's own bounds on purpose: a dot inside would sit on the glyph,
            // and the glyph is the thing the user is aiming at.
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(FILTER_MARK_SIZE)
                        .clip(CircleShape)
                        .background(colors.primary),
            )
        }
        if (narrowing.filtersOpen) {
            Popup(
                popupPositionProvider = FilterPopoverPosition(gap = FILTER_POPOVER_GAP),
                properties = PopupProperties(focusable = true),
                onDismissRequest = narrowing.onFiltersToggle,
            ) {
                LibraryFilterPanel(
                    scope = narrowing.scope,
                    onScopeSelected = narrowing.onScopeChanged,
                    sort = narrowing.sort,
                    onSortSelected = narrowing.onSortSelected,
                )
            }
        }
    }
}

/** Align the popup to the trailing edge of its trigger, including in right-to-left windows. */
private class FilterPopoverPosition(
    private val gap: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val left =
            if (layoutDirection ==
                LayoutDirection.Rtl
            ) {
                anchorBounds.left
            } else {
                anchorBounds.right - popupContentSize.width
            }
        val maxY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val below = anchorBounds.bottom + gap
        val top = if (below <= maxY) below else anchorBounds.top - popupContentSize.height - gap
        return IntOffset(
            x = left.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y = top.coerceIn(0, maxY),
        )
    }
}

/**
 * The sort the shelf opens on, and therefore the one that is not worth a dot.
 *
 * Named here rather than read off `CollectionSort.entries.first()` so that reordering the enum —
 * which is a change nobody would think of as a change in meaning — cannot silently decide which
 * default the button stays quiet about.
 *
 * The full shelves first, because that is the order a library is browsed in: the biggest collections
 * are the ones worth opening, and a shelf ordered by when a collection was last opened puts the
 * emptiest ones in front of it.
 */
private val DEFAULT_SORT = CollectionSort.MOST_ITEMS

/**
 * Every button in the banner's control row, in one set of numbers.
 *
 * One set for all of them because they stand shoulder to shoulder in a single row: the create button
 * at 44dp beside the filter button at 40dp would read as an accident rather than as a decision, and
 * 44dp is also taller than the search field they all line up with. Sized to the field's own height,
 * because a row of controls at three different heights is the one thing a control row cannot do.
 */
private val HERO_ACTION_SIZE = 40.dp
private val HERO_ACTION_GLYPH = 18.dp

/** How opaque a button's own surface is over the illustration, and the gap along the row. */
private const val HERO_ACTION_WASH = 0.6f
private val HERO_ROW_GAP = 10.dp

/** The dot on the filter button's corner, drawn only while a filter is off its default. */
private val FILTER_MARK_SIZE = 8.dp

/** The gap between the button and the popover below it, in dp. */
private const val FILTER_POPOVER_GAP = 6

/** How far the banner's content sits from its edge, in dp. */
private val HERO_INSET = 20.dp

/**
 * Everything the banner's control row changes, bundled the way `ShelfCallbacks` bundles the
 * shelf's.
 *
 * Three groups rather than seven flat parameters: the field and its callback, the narrowing and the
 * two shelf-changing actions. Flat, this is a list where the compiler cannot check the pairing, and
 * the `on…Changed` halves have already been paired wrongly once — a button wired to the scope
 * callback would compile perfectly and filter on click.
 *
 * Declared after the composable rather than before it so that this file's name matches its first
 * declaration.
 */
@Immutable
data class LibraryHeroControls(
    val query: String,
    val onQueryChanged: (String) -> Unit,
    val narrowing: ShelfNarrowing,
    val onNew: () -> Unit,
    /**
     * Opens the Manage tags screen.
     *
     * The fourth of the shelf's own actions rather than a setting, and it sits with the other three
     * because that is what it is: a label applied to a collection is the same sort of fact as the
     * collection, and both are reached from the banner the shelf is already drawn under.
     */
    val onManageTags: () -> Unit,
)

/**
 * What the shelf is narrowed by, and the one thing that opens the panel saying so.
 *
 * The scope, the sort and the popover's open state are one decision the user makes in one place, so
 * they travel as one value. Held by the page rather than by the banner for the same reason the
 * banner's own layout does not know about them: a panel that opened by pushing the banner's contents
 * would have to undo the weighted spacer that holds the search field to the bottom, so the panel opens
 * in a popover and the banner never changes shape.
 */
@Immutable
data class ShelfNarrowing(
    val scope: CollectionScope,
    val onScopeChanged: (CollectionScope) -> Unit,
    val sort: CollectionSort,
    val onSortSelected: (CollectionSort) -> Unit,
    val filtersOpen: Boolean,
    val onFiltersToggle: () -> Unit,
)
