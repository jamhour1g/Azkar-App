package com.azkar.ui.preview

import com.azkar.domain.model.CollectionKind
import com.azkar.domain.model.LocalizedPair
import com.azkar.domain.model.RecitationProgress
import com.azkar.domain.model.impl.TagImpl
import com.azkar.i18n.ARABIC
import com.azkar.i18n.ENGLISH

/** Preview library data shared by the shelf and collection session previews. */
internal fun previewGateway(
    includeEmptyCollection: Boolean = false,
    emptyLibrary: Boolean = false,
    progressByCollection: Map<Long, List<RecitationProgress>> = emptyMap(),
    failSnapshot: Boolean = false,
): PreviewCollectionsGateway =
    PreviewCollectionsGateway(
        collections = previewCollections(includeEmptyCollection, emptyLibrary),
        remembrances = previewLibraryRemembrances(),
        recitedCounts = mapOf(PREVIEW_COLLECTION_ID to 31, 12L to 3),
        progressByCollection = progressByCollection,
        failSnapshot = failSnapshot,
    )

private fun previewCollections(
    includeEmptyCollection: Boolean,
    emptyLibrary: Boolean,
) = if (emptyLibrary) {
    emptyList()
} else {
    listOf(
        previewCollection(
            id = PREVIEW_COLLECTION_ID,
            name = "Morning Azkar",
            arabic = LocalizedPair("أذكار الصباح", "أذكار وأدعية قصيرة بعد صلاة الفجر."),
            iconKey = "sunrise",
            memberCount = 54,
            members = previewLibraryRemembrances().take(4),
        ),
        previewCollection(
            id = 12L,
            name = "My night route",
            arabic = LocalizedPair("طريقي ليلًا", "أذكار أثناء القيادة."),
            description = "Remembrances for driving.",
            kind = CollectionKind.CUSTOM,
            iconKey = "compass",
            homePinnedAt = null,
            isFavorite = true,
        ),
    ) +
        if (includeEmptyCollection) {
            listOf(
                previewCollection(
                    id = 13L,
                    name = "An empty collection",
                    arabic = LocalizedPair("مجموعة فارغة", "مجموعة بانتظار أول ذكر."),
                    description = "A collection waiting for its first remembrance.",
                    kind = CollectionKind.CUSTOM,
                    iconKey = "folder",
                    memberCount = 0,
                    members = emptyList(),
                ),
            )
        } else {
            emptyList()
        }
}

internal fun previewLibraryRemembrances() =
    listOf(
        previewRemembrance(101L, tags = setOf(fixtureTag("morning", "Morning", "الصباح"))),
        previewRemembrance(
            102L,
            arabic = "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ",
            english = "Glory to Allah, and praise be to Him.",
            source = "Muslim 2691",
            tags = setOf(fixtureTag("praise", "Praise", "التسبيح")),
            englishExplanation = "Words of praise and gratitude.",
            arabicExplanation = "تسبيح الله وحمده.",
            favorite = true,
        ),
        previewRemembrance(
            103L,
            arabic = "اللَّهُمَّ إِنِّي أَسْأَلُكَ الْعَافِيَةَ",
            english = "O Allah, I ask You for wellbeing.",
            source = "Ibn Majah 3871",
            tags = setOf(fixtureTag("protection", "Protection", "التحصين")),
        ),
        previewRemembrance(
            104L,
            arabic = "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ",
            english = "I seek Allah's forgiveness and turn to Him in repentance.",
            source = "Abu Dawud 1516",
            tags = setOf(fixtureTag("forgiveness", "Forgiveness", "الاستغفار")),
            englishExplanation = "A prayer for forgiveness.",
            arabicExplanation = "دعاءٌ بالمغفرة.",
        ),
        previewRemembrance(
            105L,
            arabic = "رَبِّ زِدْنِي عِلْمًا",
            english = "My Lord, increase me in knowledge.",
            source = "Tirmidhi 3161",
            tags = setOf(fixtureTag("knowledge", "Knowledge", "العلم")),
            englishExplanation = "Asking for knowledge.",
            arabicExplanation = "دعاء لطلب العلم.",
        ),
    )

/** Progress for every member in [PREVIEW_COLLECTION_ID]'s default collection. */
internal fun previewCompletedCollectionProgress(): List<RecitationProgress> =
    (listOf(101L, 102L, 103L, 104L) + (900_000L..900_049L).toList()).map { id ->
        RecitationProgress(remembranceId = id, repeatCount = 1, lastRecitedAt = previewFixtureInstant())
    }

private fun fixtureTag(
    name: String,
    english: String,
    arabic: String,
) = TagImpl(name = name, translations = mapOf(ENGLISH to english, ARABIC to arabic))
