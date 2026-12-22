package com.azkar.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azkar.domain.model.RemembranceCollection
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionsActionAddToReminders
import com.azkar.generated.resources.collectionsActionNew
import com.azkar.generated.resources.collectionsActionRemoveFromReminders
import com.azkar.generated.resources.collectionsMemberCount
import com.azkar.generated.resources.collectionsNoMatchesHint
import com.azkar.generated.resources.collectionsNoMatchesTitle
import com.azkar.generated.resources.collectionsSearchEmptyHint
import com.azkar.generated.resources.collectionsSearchEmptyTitle
import com.azkar.generated.resources.collectionsToastTitle
import com.azkar.generated.resources.libraryActionCopy
import com.azkar.generated.resources.libraryActionCopyCopied
import com.azkar.generated.resources.libraryActionFavorite
import com.azkar.generated.resources.libraryActionRead
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarCard
import com.azkar.ui.components.AzkarMenuItem
import com.azkar.ui.components.ContextMenuHost
import com.azkar.ui.components.TooltipIconButton
import com.azkar.ui.components.contextMenuTarget
import com.azkar.ui.components.pressableClick
import com.azkar.ui.components.rememberContextMenuState
import com.azkar.ui.library.model.RemembranceTile
import com.azkar.ui.library.model.TagOption
import com.azkar.ui.preview.rememberPreviewCatalogue
import com.azkar.ui.shell.NotificationPriority
import com.azkar.ui.shell.ShowToast
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import com.azkar.ui.theme.CardSize
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds

/**
 * The library's one and only view: the shelf.
 *
 * This replaced a browse pane and a detail pane sharing a row, which made the library's primary job
 * — finding azkar — a filtered table, and demoted collections to a dropdown of tags. The shelf puts
 * the collection first and the remembrance inside it, which is how a library is actually organised,
 * and the read dialog replaces the side pane that now has nothing to sit beside.
 *
 * @param onOpenCollection pushes the collection's own page. A callback rather than a navigator,
 * because this is a `ui/library` component and the shell owns the back stack.
 * @param showToast the shell's toast, used for the outcomes a mutation reports. The state cannot
 * raise one itself — the host owns it, and a library screen reaching for a service locator to do so
 * is exactly what the gateway interface removed.
 * @param catalogue the library's one shared read of the shelf, owned by the shell. The shelf's own
 * filters and sort are built on top of it rather than alongside it, because three library screens
 * opened on one session would otherwise each read every collection and every remembrance for
 * themselves, and the shelf pushed under a collection would be read again on the way back.
 * @param sortStore where the shelf's order is kept between runs. Optional, so a preview or a test
 * can build a shelf with no store behind it and simply get the default order.
 */
@Composable
fun CollectionsScreen(
    onOpenCollection: (Long) -> Unit,
    onOpenRemembrance: (Long) -> Unit,
    onManageTags: () -> Unit,
    showToast: ShowToast,
    modifier: Modifier = Modifier,
    catalogue: CollectionsCatalogue,
    reminders: CollectionReminderState = CollectionReminderState.empty(),
    sortStore: CollectionSortStore? = null,
) {
    val scope = rememberCoroutineScope { CoroutineName("CollectionsScreen") }
    val state =
        remember(catalogue, reminders, sortStore) {
            CollectionsState(
                scope = scope,
                catalogue = catalogue,
                reminders = reminders,
                sortStore = sortStore,
            )
        }
    CollectionsScreenContent(
        state = state,
        onOpenCollection = onOpenCollection,
        onOpenRemembrance = onOpenRemembrance,
        onManageTags = onManageTags,
        showToast = showToast,
        modifier = modifier,
    )
}

/**
 * The screen body, split from [CollectionsScreen] so a test can drive it against a fake gateway with
 * a scope it controls rather than the composition's.
 */
@Composable
internal fun CollectionsScreenContent(
    state: CollectionsState,
    onOpenCollection: (Long) -> Unit,
    onOpenRemembrance: (Long) -> Unit,
    onManageTags: () -> Unit,
    showToast: ShowToast,
    modifier: Modifier = Modifier,
) {
    val activeLocale = AzkarTheme.locale
    val scope = rememberCoroutineScope { CoroutineName("CollectionsScreenContent") }
    var editor by remember { mutableStateOf<CollectionEditorDraft?>(null) }
    var pendingDelete by remember { mutableStateOf<RemembranceCollection?>(null) }

    val toastTitle = stringResource(Res.string.collectionsToastTitle)
    val copiedLabel = stringResource(Res.string.libraryActionCopyCopied)
    val clipboard = LocalClipboard.current

    ShelfEffects(state = state, showToast = showToast, toastTitle = toastTitle)

    LibraryHub(
        state = state,
        callbacks =
            ShelfCallbacks(
                onCreate = { editor = CollectionEditorDraft.create(activeLocale) },
                onOpen = { id ->
                    state.findCollection(id)
                    onOpenCollection(id)
                },
                onEdit = { collection -> editor = CollectionEditorDraft.edit(collection) },
                // The copy's name arrives pre-resolved: this lambda is not a composable, so it
                // could not call `stringResource` for itself.
                onDuplicate = { collection, newName ->
                    editor = CollectionEditorDraft.duplicate(collection, newName, activeLocale)
                },
                onDelete = { collection -> pendingDelete = collection },
                onRead = onOpenRemembrance,
                onCopy = { text ->
                    scope.launch {
                        clipboard.setPlainText(text)
                        showToast(toastTitle, copiedLabel, NotificationPriority.LOW)
                    }
                },
                onManageTags = onManageTags,
            ),
        modifier = modifier,
    )

    editor?.let { draft -> CollectionEditorHost(draft, state, onDismiss = { editor = null }) }

    pendingDelete?.let { collection ->
        CollectionDeleteHost(
            collection = collection,
            state = state,
            onDismiss = { pendingDelete = null },
        )
    }
}

@AzkarVariantsPreview
@Composable
internal fun CollectionsScreenContentPreview() {
    val catalogue = rememberPreviewCatalogue()
    CollectionsScreenContent(
        state = CollectionsState(rememberCoroutineScope(), catalogue),
        onOpenCollection = {},
        onOpenRemembrance = {},
        onManageTags = {},
        showToast = { _, _, _ -> },
    )
}

@AzkarVariantsPreview
@Composable
internal fun CollectionsScreenCompactPreview() {
    val catalogue = rememberPreviewCatalogue()
    CollectionsScreenContent(
        state = CollectionsState(rememberCoroutineScope(), catalogue),
        onOpenCollection = {},
        onOpenRemembrance = {},
        onManageTags = {},
        showToast = { _, _, _ -> },
        modifier = Modifier.width(420.dp),
    )
}

@AzkarVariantsPreview
@Composable
internal fun CollectionsScreenLoadFailurePreview() {
    val catalogue = rememberPreviewCatalogue(failSnapshot = true)
    CollectionsScreenContent(
        state = CollectionsState(rememberCoroutineScope(), catalogue),
        onOpenCollection = {},
        onOpenRemembrance = {},
        onManageTags = {},
        showToast = { _, _, _ -> },
    )
}

@AzkarVariantsPreview
@Composable
internal fun CollectionsScreenEmptyLibraryPreview() {
    CollectionsScreenStatePreview(emptyLibrary = true)
}

@AzkarVariantsPreview
@Composable
internal fun CollectionsScreenNoCollectionMatchesPreview() {
    CollectionsScreenStatePreview(collectionQuery = stringResource(Res.string.collectionsNoMatchesTitle))
}

@AzkarVariantsPreview
@Composable
internal fun CollectionsScreenRemembranceSearchResultsPreview() {
    CollectionsScreenStatePreview(remembranceQuery = "forgiveness")
}

@Composable
private fun CollectionsScreenStatePreview(
    emptyLibrary: Boolean = false,
    collectionQuery: String = "",
    remembranceQuery: String = "",
) {
    val catalogue = rememberPreviewCatalogue(emptyLibrary = emptyLibrary)
    val scope = rememberCoroutineScope()
    val state =
        remember(catalogue, scope, remembranceQuery) {
            CollectionsState(scope, catalogue, initialRemembranceQuery = remembranceQuery)
        }
    LaunchedEffect(state) {
        state.loadLabels()
        state.loadData()
        while (state.loading) delay(10.milliseconds)
        state.collectionQuery = collectionQuery
    }
    CollectionsScreenContent(
        state = state,
        onOpenCollection = {},
        onOpenRemembrance = {},
        onManageTags = {},
        showToast = { _, _, _ -> },
    )
}

/**
 * Everything that has to happen while the hub is on screen: read the strings, read the shelf, and
 * shut the state holder down on the way out.
 *
 * The outcome is consumed and cleared rather than read during composition: a `LaunchedEffect` keyed
 * on it runs after the toast is raised, and leaving it set would re-raise the same sentence on
 * every recomposition. The cast is needed because `onNotice` is a snapshot property, and a `val`
 * local cannot smart-cast out of a property Kotlin may consider re-read.
 */
@Composable
private fun ShelfEffects(
    state: CollectionsState,
    showToast: ShowToast,
    toastTitle: String,
) {
    LaunchedEffect(Unit) { state.loadLabels() }
    LaunchedEffect(state) { state.loadData() }
    DisposableEffect(state) { onDispose { state.shutdown() } }

    LaunchedEffect(state.onNotice) {
        val key = (state.onNotice as? CollectionNotice.Message)?.key ?: return@LaunchedEffect
        state.onNotice = null
        showToast(toastTitle, getString(key.messageResource), key.priority)
    }
}

// ---- what the shelf can be asked to do ----------------------------------------------------------------

/**
 * Everything the shelf body can be asked to do, gathered into one value.
 *
 * Eight callbacks in a row would be a worse signature than a list of them: the reader of the call
 * site would have to count the arguments to work out which button does what.
 */
internal data class ShelfCallbacks(
    val onCreate: () -> Unit,
    val onOpen: (Long) -> Unit,
    val onEdit: (RemembranceCollection) -> Unit,
    val onDuplicate: (RemembranceCollection, String) -> Unit,
    val onDelete: (RemembranceCollection) -> Unit,
    val onRead: (Long) -> Unit,
    val onCopy: (String) -> Unit,
    /** Opens the Manage tags screen. Not a shelf action, but it is reached from the shelf. */
    val onManageTags: () -> Unit,
)

/**
 * Whatever the shelf is currently showing.
 *
 * Loading wins over everything else, because a shelf that has not arrived yet looks exactly like an
 * empty one — and telling a user their library is empty while it is still being read is the one
 * answer that cannot be taken back.
 *
 * The height is this composable's to give rather than the caller's to weigh, because the column
 * around it scrolls and a scrolling parent has no bounded height to hand out. The three states that
 * want to fill whatever they are given would otherwise be measured against infinity.
 */
@Composable
internal fun ShelfBody(
    state: CollectionsState,
    callbacks: ShelfCallbacks,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        when {
            state.loading && state.allCollections.isEmpty() -> {
                CollectionsLoadingState(modifier = Modifier.height(STATE_BOX_HEIGHT))
            }

            state.allCollections.isEmpty() && state.collectionQuery.isBlank() && !state.isSearchingRemembrances -> {
                CollectionsEmptyState(
                    title = EmptyShelfTitle,
                    hint = EmptyShelfHint,
                    modifier = Modifier.height(STATE_BOX_HEIGHT),
                    action = {
                        EmptyStateAction(
                            icon = Icons.Filled.Add,
                            description = stringResource(Res.string.collectionsActionNew),
                            onClick = callbacks.onCreate,
                        )
                    },
                )
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(SEARCH_RESULTS_GAP)) {
                    // The passage hits sit above the shelf rather than replacing it: the same word
                    // can name a collection and appear inside a passage, and a search that answered
                    // one of those and hid the other would be answering a question nobody asked.
                    if (state.searchGroups.isNotEmpty()) {
                        SearchResultsPane(state = state, onRead = callbacks.onRead, onCopy = callbacks.onCopy)
                    }

                    if (state.visibleCollections.isEmpty()) {
                        CollectionsEmptyState(
                            title = stringResource(Res.string.collectionsNoMatchesTitle),
                            hint = stringResource(Res.string.collectionsNoMatchesHint),
                            modifier = Modifier.height(STATE_BOX_HEIGHT),
                        )
                    } else {
                        CollectionShelf(state = state, callbacks = callbacks)
                    }
                }
            }
        }
    }
}

@AzkarVariantsPreview
@Composable
internal fun ShelfBodyPreview() {
    ShelfBodyPreviewContent()
}

@AzkarVariantsPreview
@Composable
internal fun ShelfBodyEmptyPreview() {
    ShelfBodyPreviewContent(emptyLibrary = true)
}

@AzkarVariantsPreview
@Composable
internal fun ShelfBodyNoMatchesPreview() {
    ShelfBodyPreviewContent(collectionQuery = stringResource(Res.string.collectionsNoMatchesTitle))
}

@Composable
private fun ShelfBodyPreviewContent(
    emptyLibrary: Boolean = false,
    collectionQuery: String = "",
) {
    val catalogue = rememberPreviewCatalogue(emptyLibrary = emptyLibrary)
    val scope = rememberCoroutineScope()
    val state = remember(catalogue, scope) { CollectionsState(scope, catalogue) }
    LaunchedEffect(state) {
        catalogue.loadLabels()
        catalogue.loadData()
        state.collectionQuery = collectionQuery
    }
    ShelfBody(
        state = state,
        callbacks =
            ShelfCallbacks(
                onCreate = {},
                onOpen = {},
                onEdit = {},
                onDuplicate = { _, _ -> },
                onDelete = {},
                onRead = {},
                onCopy = {},
                onManageTags = {},
            ),
    )
}

// ---- dialogs ------------------------------------------------------------------------------------------

/** The create / rename / duplicate form, dispatched on which of the three it was opened as. */
@Composable
private fun CollectionEditorHost(
    draft: CollectionEditorDraft,
    state: CollectionsState,
    onDismiss: () -> Unit,
) {
    val activeLocale = AzkarTheme.locale
    CollectionEditorDialog(
        draft = draft,
        // The shelf's own labels, not every tag the database knows about: a collection lives on the
        // shelf, so the only tags worth offering are the ones its neighbours already carry. Anything
        // else is still reachable through the panel's own "create a tag" row.
        environment =
            CollectionEditorEnvironment(
                covers = state.covers,
                availableTags = state.shelfLabels.map { TagOption.of(it, activeLocale) },
                // The chooser runs the platform's own file dialog, which blocks, and the copy afterwards
                // touches the filesystem. Both are what the dialog's `onPickCover` suspending shape is
                // for: it awaits the whole thing and reports a cancelled pick as `null` rather than
                // leaving the caller to guess which of "no file chosen" and "chosen but unreadable" it
                // was handed.
                onPickCover = { title -> state.pickCoverImage(title) },
            ),
        onDismiss = onDismiss,
        onConfirm = { name, description, tagNames, coverImagePath, translations ->
            onDismiss()
            when (draft.mode) {
                CollectionEditorMode.CREATE -> {
                    state.createCollection(
                        name = name,
                        description = description,
                        tagNames = tagNames,
                        coverImagePath = coverImagePath,
                        translations = translations,
                        nameLocale = draft.nameLocale,
                        onCreated = {},
                    )
                }

                CollectionEditorMode.EDIT -> {
                    state.editCollection(
                        id = draft.collectionId,
                        name = name,
                        description = description,
                        tagNames = tagNames,
                        coverImagePath = coverImagePath,
                        translations = translations,
                        nameLocale = draft.nameLocale,
                        tagLocale = activeLocale,
                    )
                }

                CollectionEditorMode.DUPLICATE -> {
                    state.duplicateCollection(
                        id = draft.collectionId,
                        newName = name,
                        nameLocale = draft.nameLocale,
                    )
                }
            }
        },
    )
}

@Composable
private fun CollectionDeleteHost(
    collection: RemembranceCollection,
    state: CollectionsState,
    onDismiss: () -> Unit,
) {
    ConfirmCollectionDeleteDialog(
        name = collection.name,
        onDismiss = onDismiss,
        onConfirm = {
            onDismiss()
            // A row on the shelf always has an id, so this cannot be null — and if it ever were,
            // failing loudly beats deleting whatever happens to be at that index.
            state.deleteCollection(requireNotNull(collection.id) { "A shelf collection has no identifier" })
        },
    )
}

// ---- cross-collection search ------------------------------------------------------------------------

/**
 * What the hub's search box found, grouped by the collection each hit came from.
 *
 * The grouping is not decoration: the same remembrance is legitimately in six collections, and six
 * identical flat rows are indistinguishable from six different results. The header is also the way
 * back into the collection the hit was found in.
 *
 * A plain column rather than a `LazyColumn`, because the shelf column around it is the scroll
 * container now and a second vertical scroll inside one has no bounded height to measure against.
 * The results are bounded by the catalogue anyway, so there was never a list long enough to need
 * recycling.
 */
@Composable
private fun SearchResultsPane(
    state: CollectionsState,
    onRead: (Long) -> Unit,
    onCopy: (String) -> Unit,
) {
    val groups = state.searchGroups
    if (groups.isEmpty()) {
        CollectionsEmptyState(
            title = stringResource(Res.string.collectionsSearchEmptyTitle),
            hint = stringResource(Res.string.collectionsSearchEmptyHint),
            modifier = Modifier.height(STATE_BOX_HEIGHT),
        )
        return
    }
    val colors = AzkarTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SEARCH_RESULTS_GAP),
    ) {
        groups.forEach { group ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = group.collectionName,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text =
                        pluralStringResource(
                            Res.plurals.collectionsMemberCount,
                            group.results.size,
                            group.results.size,
                        ),
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                group.results.forEach { hit ->
                    val tile = state.presenter.toTile(hit, state.membershipCounts.collectionsIn(hit.id ?: -1L))
                    SearchResultRow(
                        tile = tile,
                        actions =
                            SearchHitActions(
                                onRead = { onRead(tile.id) },
                                onToggleFavorite = { state.toggleFavorite(tile.id) },
                                onCopy = { onCopy(tile.primaryPreview) },
                                onToggleReminder = { state.setReminderPick(tile.id, !state.isPicked(tile.id)) },
                                inReminders = state.isPicked(tile.id),
                            ),
                    )
                }
            }
        }
    }
}

/**
 * What one search hit can be asked to do.
 *
 * Gathered into one value because five callbacks in a row is a signature nobody reads correctly, and
 * because the bell's label and the bell's action are one fact: a button that says "add to reminders"
 * next to a bell that says "in reminders" is a button that lies.
 */
private data class SearchHitActions(
    val onRead: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onCopy: () -> Unit,
    val onToggleReminder: () -> Unit,
    val inReminders: Boolean,
)

/**
 * One hit: enough of the remembrance to recognise it, and the things you can do to it.
 *
 * The bell is the one that matters most here. A hit in this pane is usually a single passage the
 * user found by its text, and "remind me about this one" is the whole reason a passage is worth
 * searching for — a collection can be reminded about from its own card without ever being found.
 */
@Composable
private fun SearchResultRow(
    tile: RemembranceTile,
    actions: SearchHitActions,
) {
    val colors = AzkarTheme.colors
    val menu = rememberContextMenuState()
    AzkarCard(
        modifier =
            Modifier
                .contextMenuTarget(menu)
                .fillMaxWidth()
                .pressableClick(scale = 1f, onClick = actions.onRead),
        size = CardSize.SM,
        shape = RoundedCornerShape(12.dp),
        contentPadding = 12.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tile.category,
                    color = colors.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tile.primaryPreview,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            TooltipIconButton(
                icon = ActionIcons.reminder(actions.inReminders),
                tooltip =
                    stringResource(
                        if (actions.inReminders) {
                            Res.string.collectionsActionRemoveFromReminders
                        } else {
                            Res.string.collectionsActionAddToReminders
                        },
                    ),
                onClick = actions.onToggleReminder,
            )
            TooltipIconButton(
                icon = ActionIcons.favorite(tile.isFavorite),
                tooltip = stringResource(Res.string.libraryActionFavorite),
                onClick = actions.onToggleFavorite,
                favorite = tile.isFavorite,
            )
            TooltipIconButton(
                icon = Icons.Filled.ContentCopy,
                tooltip = stringResource(Res.string.libraryActionCopy),
                onClick = actions.onCopy,
            )
            ContextMenuHost(items = searchHitMenuItems(tile = tile, actions = actions), state = menu)
        }
    }
}

/**
 * The commands a search hit carries, for a right-click.
 *
 * A hit has no "⋯" of its own — it is a row of glyphs, not a card — so this list is the only menu
 * it has, and it says everything the row's buttons say. The bell's label and the bell's action are
 * one fact here too, for the same reason they are one fact on a tile.
 */
@Composable
private fun searchHitMenuItems(
    tile: RemembranceTile,
    actions: SearchHitActions,
): List<AzkarMenuItem> =
    listOf(
        AzkarMenuItem(
            label = stringResource(Res.string.libraryActionRead),
            onClick = actions.onRead,
            icon = ActionIcons.read,
        ),
        AzkarMenuItem(
            label = stringResource(Res.string.libraryActionFavorite),
            onClick = actions.onToggleFavorite,
            icon = ActionIcons.favorite(tile.isFavorite),
        ),
        AzkarMenuItem(
            label = stringResource(Res.string.libraryActionCopy),
            onClick = actions.onCopy,
            icon = ActionIcons.copy,
        ),
        AzkarMenuItem(
            label =
                stringResource(
                    if (actions.inReminders) {
                        Res.string.collectionsActionRemoveFromReminders
                    } else {
                        Res.string.collectionsActionAddToReminders
                    },
                ),
            onClick = actions.onToggleReminder,
            icon =
                if (actions.inReminders) {
                    ActionIcons.removeReminder
                } else {
                    ActionIcons.addReminder
                },
        ),
    )

/**
 * How tall the shelf's own states are drawn inside the scrolling column.
 *
 * A fixed height rather than a fill, because the column this sits in scrolls: a child asked to fill
 * a vertically unbounded parent has nothing to fill. Two card rows' worth is enough to read a title,
 * a sentence of explanation and the button that acts on it.
 */
private val STATE_BOX_HEIGHT = 300.dp

/** The gap between one group of passage hits and the next, and between the hits and the shelf. */
private val SEARCH_RESULTS_GAP = 16.dp
