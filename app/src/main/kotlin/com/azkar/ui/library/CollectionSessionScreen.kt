package com.azkar.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.azkar.domain.model.RecitationProgress
import com.azkar.domain.model.Remembrance
import com.azkar.generated.resources.Res
import com.azkar.generated.resources.collectionDetailEmptyHint
import com.azkar.generated.resources.collectionDetailEmptyTitle
import com.azkar.generated.resources.collectionSessionActionComplete
import com.azkar.generated.resources.collectionSessionActionPrevious
import com.azkar.generated.resources.collectionSessionActionRestart
import com.azkar.generated.resources.collectionSessionActionResume
import com.azkar.generated.resources.collectionSessionFinishedBody
import com.azkar.generated.resources.collectionSessionFinishedTitle
import com.azkar.generated.resources.collectionSessionMissingHint
import com.azkar.generated.resources.collectionSessionMissingTitle
import com.azkar.generated.resources.collectionsActionBack
import com.azkar.generated.resources.collectionsToastTitle
import com.azkar.generated.resources.libraryActionRead
import com.azkar.ui.components.ActionIcons
import com.azkar.ui.components.AzkarMenuItem
import com.azkar.ui.components.PrimaryButton
import com.azkar.ui.components.SecondaryButton
import com.azkar.ui.preview.PREVIEW_COLLECTION_ID
import com.azkar.ui.preview.previewCompletedCollectionProgress
import com.azkar.ui.preview.previewReminders
import com.azkar.ui.preview.rememberPreviewCatalogue
import com.azkar.ui.shell.ShowToast
import com.azkar.ui.shell.stepTransition
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.AzkarVariantsPreview
import com.azkar.ui.theme.isRtlLayout
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The catalogue and progress are shared with the collection page underneath the session. */
@Composable
fun CollectionSessionScreen(
    session: CollectionSessionState,
    onBack: () -> Unit,
    onOpenRemembrance: (Long) -> Unit,
    showToast: ShowToast,
    modifier: Modifier = Modifier,
) {
    val catalogue = session.catalogue

    LaunchedEffect(Unit) { catalogue.loadLabels() }
    LaunchedEffect(catalogue) { catalogue.loadData() }
    LaunchedEffect(session.collectionId) { session.loadProgress() }
    // Resolved here rather than inside the effect: a `LaunchedEffect` body is not a composable
    // context, and the message itself is only known once the notice has fired.
    val toastTitle = stringResource(Res.string.collectionsToastTitle)
    LaunchedEffect(catalogue.onNotice) {
        val key = (catalogue.onNotice as? CollectionNotice.Message)?.key ?: return@LaunchedEffect
        catalogue.onNotice = null
        showToast(toastTitle, getString(key.messageResource), key.priority)
    }

    CollectionSessionContent(
        session = session,
        onBack = onBack,
        onOpenRemembrance = onOpenRemembrance,
        showToast = showToast,
        modifier = modifier,
    )
}

/**
 * The session's holder, alive for exactly as long as the composition that asked for it.
 *
 * Handed to [CollectionSessionScreen] rather than built inside it for the same reason the detail
 * page's is: the entry that pushed the session owns the holder's lifetime, and that entry is what
 * knows which collection is being read.
 */
@Composable
fun rememberCollectionSessionState(
    catalogue: CollectionsCatalogue,
    collectionId: Long,
    reminders: CollectionReminderState,
): CollectionSessionState =
    remember(catalogue, collectionId, reminders) {
        CollectionSessionState(catalogue, collectionId, reminders)
    }

/**
 * `internal` rather than `private` so a `@Preview` can render the session pane directly, the way
 * the screenshot harness does, without the shell's navigation around it.
 */
@Composable
internal fun CollectionSessionContent(
    session: CollectionSessionState,
    onBack: () -> Unit,
    onOpenRemembrance: (Long) -> Unit,
    showToast: ShowToast,
    modifier: Modifier = Modifier,
) {
    var confirmRestart by remember(session) { mutableStateOf(false) }
    Box(
        modifier = modifier.fillMaxSize().background(AzkarTheme.colors.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 960.dp).fillMaxSize().padding(SESSION_PAGE_PADDING),
        ) {
            if (session.hasMembers && !session.isFinished && session.collection != null) {
                SessionReading(
                    session = session,
                    onBack = onBack,
                    onOpenRemembrance = onOpenRemembrance,
                    onRestart = { confirmRestart = true },
                    showToast = showToast,
                )
            } else {
                SessionMessage(session, onBack, onRestart = { confirmRestart = true })
            }
        }
    }
    if (confirmRestart) {
        ConfirmProgressResetDialog(
            onDismiss = { confirmRestart = false },
            onConfirm = {
                confirmRestart = false
                session.restart()
            },
        )
    }
}

@Composable
private fun SessionMessage(
    session: CollectionSessionState,
    onBack: () -> Unit,
    onRestart: () -> Unit,
) {
    val missing = session.collection == null
    val finished = !missing && session.isFinished
    val (title, hint) =
        when {
            missing -> Res.string.collectionSessionMissingTitle to Res.string.collectionSessionMissingHint
            finished -> Res.string.collectionSessionFinishedTitle to Res.string.collectionSessionFinishedBody
            else -> Res.string.collectionDetailEmptyTitle to Res.string.collectionDetailEmptyHint
        }
    CollectionsEmptyState(
        title = stringResource(title),
        hint = stringResource(hint),
        icon = if (finished) Icons.Filled.Check else ActionIcons.read,
        action = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SecondaryButton(
                    text = stringResource(Res.string.collectionsActionBack),
                    leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = onBack,
                )
                if (finished) {
                    PrimaryButton(
                        text = stringResource(Res.string.collectionSessionActionRestart),
                        leadingIcon = ActionIcons.restart,
                        onClick = onRestart,
                    )
                }
            }
        },
    )
}

@AzkarVariantsPreview
@Composable
internal fun CollectionSessionContentPreview() {
    CollectionSessionPreview(collectionId = PREVIEW_COLLECTION_ID)
}

@AzkarVariantsPreview
@Composable
internal fun CollectionSessionInProgressPreview() {
    CollectionSessionPreview(
        collectionId = PREVIEW_COLLECTION_ID,
        progressByCollection =
            mapOf(PREVIEW_COLLECTION_ID to previewCompletedCollectionProgress().take(2)),
    )
}

@AzkarVariantsPreview
@Composable
internal fun CollectionSessionMissingCollectionPreview() {
    CollectionSessionPreview(collectionId = -1L)
}

@AzkarVariantsPreview
@Composable
internal fun CollectionSessionEmptyCollectionPreview() {
    CollectionSessionPreview(collectionId = 13L, includeEmptyCollection = true)
}

@AzkarVariantsPreview
@Composable
internal fun CollectionSessionFinishedPreview() {
    CollectionSessionPreview(
        collectionId = PREVIEW_COLLECTION_ID,
        progressByCollection = mapOf(PREVIEW_COLLECTION_ID to previewCompletedCollectionProgress()),
    )
}

@Composable
private fun CollectionSessionPreview(
    collectionId: Long,
    includeEmptyCollection: Boolean = false,
    progressByCollection: Map<Long, List<RecitationProgress>> = emptyMap(),
) {
    val catalogue =
        rememberPreviewCatalogue(
            includeEmptyCollection = includeEmptyCollection,
            progressByCollection = progressByCollection,
        )
    val reminders = remember { previewReminders() }
    val session = rememberCollectionSessionState(catalogue, collectionId, reminders)
    LaunchedEffect(session) {
        catalogue.loadLabels()
        catalogue.loadData()
        session.loadProgress()
    }
    CollectionSessionContent(
        session = session,
        onBack = {},
        onOpenRemembrance = {},
        showToast = { _, _, _ -> },
    )
}

/**
 * The whole reading experience: what collection this is, how far through it the user is, the passage,
 * and the two ways to move.
 *
 * The passage scrolls and the rest does not, rather than the page scrolling as one. That is the one
 * place this screen differs from the detail page, and for a reason that only applies here: the band
 * and the strip are the same on every passage, so letting them scroll away would throw away the only
 * context that stays true while the passage underneath changes three times a minute. The controls are
 * pinned for the same reason the passage is not centred — the same button has to be in the same place
 * for the whole session.
 */
@Composable
private fun ColumnScope.SessionReading(
    onRestart: () -> Unit,
    session: CollectionSessionState,
    onBack: () -> Unit,
    onOpenRemembrance: (Long) -> Unit,
    showToast: ShowToast,
) {
    val collection = session.collection ?: return
    val current = session.current ?: return
    val forwards = session.advancesForwards()
    val isRtl = isRtlLayout()
    val scroll = rememberScrollState()
    LaunchedEffect(current.id) { scroll.scrollTo(0) }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = maxHeight)) {
            CollectionSessionHero(
                collection = collection,
                inReminders = session.inReminders,
                actions =
                    SessionHeroActions(
                        onBack = onBack,
                        onToggleFavorite = { session.setFavorite(!collection.isFavorite) },
                        onToggleReminder = { session.reminders.setEnabled(session.collectionId, !session.inReminders) },
                        menuItems = sessionOverflowItems(session, onOpenRemembrance, onRestart),
                    ),
            )
            Spacer(Modifier.height(SESSION_REGION_GAP))
            CollectionSessionProgressStrip(
                stats = session.stats,
                memberCount = session.totalMembers,
            )
            Spacer(Modifier.height(SESSION_REGION_GAP))
            // Share spare height around short passages. Long readings keep their natural scroll range.
            Spacer(Modifier.weight(1f))
            SessionPassagePane(
                session = session,
                passage = current,
                forwards = forwards,
                isRtl = isRtl,
                onCopy = passageCopyAction(showToast),
            )
            Spacer(Modifier.weight(1f))
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(scroll),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        )
    }
    Spacer(Modifier.height(SESSION_REGION_GAP))
    SessionFooter(session = session)
}

/**
 * The scrolling middle of the session: the one passage, and the card it is drawn on.
 *
 * Only the pane scrolls. The band and the strip above it do not, because they are the same on every
 * passage, and letting them scroll away would throw away the only context that stays true while the
 * passage underneath changes three times a minute.
 *
 * The swap is an animation over the passage rather than a `when`, so the direction of the movement is
 * something the transition can be told about: which way it went is read off the position, not off
 * which control was pressed, because the controls do not agree with the movement — "Again" counts the
 * passage and stays on it, and "Skip" can land on the same passage again at the end of a collection.
 */
@Composable
private fun SessionPassagePane(
    session: CollectionSessionState,
    passage: Remembrance,
    forwards: Boolean,
    isRtl: Boolean,
    onCopy: (String) -> Unit,
) {
    AnimatedContent(
        targetState = passage,
        contentKey = { it.id ?: UNPINNED_ID },
        transitionSpec = { stepTransition(isRtl, forwards) },
        modifier = Modifier.fillMaxWidth(),
        label = "sessionPassage",
    ) { shown ->
        SessionPassageCard(
            remembrance = shown,
            presenter = session.presenter,
            position = session.position,
            memberCount = session.totalMembers,
            actions =
                PassageActions(
                    onCopy = onCopy,
                    onReciteAgain = session::reciteAgain,
                    onSkip = if (session.canSkip) session::skip else null,
                ),
        )
    }
}

/** Keep the counting action in a stable location as the length of the passage changes. */
@Composable
private fun SessionFooter(session: CollectionSessionState) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SecondaryButton(
            text = stringResource(Res.string.collectionSessionActionPrevious),
            onClick = session::previous,
            leadingIcon = Icons.AutoMirrored.Filled.ArrowBack,
            enabled = session.canStepBack,
        )
        PrimaryButton(
            text = stringResource(Res.string.collectionSessionActionComplete),
            leadingIcon = Icons.Filled.Check,
            onClick = session::complete,
        )
    }
}

/**
 * Whether the passage on screen is further along the shelf than the one before it.
 *
 * Read off [CollectionSessionState.position] rather than off which control was pressed, because the
 * controls do not agree with the movement: "Again" counts the passage and stays on it, and "Skip" can
 * land on the same passage again at the end of a collection. Watching the position instead means the
 * animation only plays when the passage genuinely changed, and always plays the way it moved.
 *
 * The previous position is remembered rather than recomputed, because "did it change" is a question
 * about the transition and the state only ever knows where it is now.
 */
@Composable
private fun CollectionSessionState.advancesForwards(): Boolean {
    var previous by remember { mutableIntStateOf(position) }
    val forwards = position >= previous
    SideEffect { previous = position }
    return forwards
}

/**
 * The key a passage with no id is animated under. A member without an id cannot be counted, so the
 * session will not offer one; the fallback exists only so [AnimatedContent] always has something to
 * compare, and never matches a real id.
 */
private const val UNPINNED_ID = Long.MIN_VALUE

@Composable
private fun sessionOverflowItems(
    session: CollectionSessionState,
    onOpenRemembrance: (Long) -> Unit,
    onRestart: () -> Unit,
): List<AzkarMenuItem> =
    buildList {
        // Asked for once here rather than read inside the item's `onClick`, so the item is not offered
        // at all on a finished session — an entry that leads to a page which will say "this
        // remembrance is gone" is worse than a missing entry.
        session.readId()?.let { id ->
            add(
                AzkarMenuItem(
                    label = stringResource(Res.string.libraryActionRead),
                    icon = ActionIcons.read,
                    onClick = { onOpenRemembrance(id) },
                ),
            )
        }
        // Only offered once the user has actually left the path progress would have chosen. On a
        // session that is walking straight through the collection there is nowhere to go back to, and
        // an item that offers to return you to where you already are is noise.
        if (session.isPinned) {
            add(
                AzkarMenuItem(
                    label = stringResource(Res.string.collectionSessionActionResume),
                    icon = ActionIcons.resume,
                    onClick = session::resume,
                ),
            )
        }
        add(
            AzkarMenuItem(
                label = stringResource(Res.string.collectionSessionActionRestart),
                icon = ActionIcons.restart,
                onClick = onRestart,
            ),
        )
    }

/** The page's own padding, the same inset the detail page and the shelf use. */
private val SESSION_PAGE_PADDING = 16.dp

/**
 * The air between the band's regions.
 *
 * One value for every gap because the band, the strip, the passage and the controls are four answers to
 * one question and should read as one block; a wider gap under the band than under the passage would
 * make the passage look like the passage's neighbour rather than like the middle of the page.
 */
private val SESSION_REGION_GAP = 12.dp
