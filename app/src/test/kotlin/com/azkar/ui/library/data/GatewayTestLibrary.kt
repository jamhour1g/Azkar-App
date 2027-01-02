package com.azkar.ui.library.data

import com.azkar.data.config.ExposedDatabaseConfig
import com.azkar.data.config.LibraryBootstrapper
import com.azkar.data.config.migrateToLatestSchema
import com.azkar.data.repo.exposed.ExposedCollectionRepository
import com.azkar.data.repo.exposed.ExposedRecitationRepository
import com.azkar.data.repo.exposed.ExposedRemembranceRepository
import com.azkar.data.repo.exposed.ExposedReminderRepository
import com.azkar.data.repo.exposed.ExposedTagRepository
import com.azkar.data.storage.CoverStorage
import com.azkar.data.transaction.ExposedTransactionRunner
import com.azkar.domain.model.Tag
import com.azkar.domain.model.impl.RemembranceImpl
import com.azkar.domain.service.CollectionOrderService
import com.azkar.domain.service.CollectionService
import com.azkar.domain.service.RecitationService
import com.azkar.domain.service.RemembranceService
import com.azkar.domain.service.TagService
import com.azkar.isolatedProfile
import com.azkar.settings.FakePreferencesDataStore
import com.azkar.settings.LibrarySeedStore
import com.azkar.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import org.jetbrains.exposed.v1.jdbc.Database
import org.jetbrains.exposed.v1.jdbc.transactions.TransactionManager
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.util.Locale
import java.util.UUID

internal val gatewayArabic: Locale = Locale.forLanguageTag("ar")

internal class GatewayTestLibrary(
    database: Database,
    scope: CoroutineScope,
    val directory: Path,
) {
    private val transactions = ExposedTransactionRunner(database)
    val tagRepository = ExposedTagRepository(transactions)
    private val collectionRepository = ExposedCollectionRepository(transactions, tagRepository)
    private val remembranceService =
        RemembranceService(ExposedRemembranceRepository(tagRepository, transactions), transactions)
    private val collectionService = CollectionService(collectionRepository, transactions)
    val seedState = LibrarySeedStore(SettingsStore(FakePreferencesDataStore(), scope))
    val covers = CoverStorage(directory.resolve("covers"))
    val collections: CollectionsGateway =
        DomainCollectionsGateway(
            CollectionsGatewayDependencies(
                remembranceService = remembranceService,
                collectionService = collectionService,
                orderService = CollectionOrderService(collectionRepository, transactions),
                recitationService =
                    RecitationService(ExposedRecitationRepository(transactions), collectionRepository, transactions),
                bootstrapper =
                    LibraryBootstrapper(
                        transactions,
                        seedState,
                        collectionService,
                        collectionRepository,
                        covers,
                    ),
                covers = covers,
                seedState = seedState,
                reminders = ExposedReminderRepository(transactions),
            ),
        )
    val tags: TagGateway = DomainTagsGateway(TagService(tagRepository, transactions))

    suspend fun addPassage(
        arabic: String,
        english: String,
        tags: Set<Tag> = emptySet(),
    ) = remembranceService.save(
        RemembranceImpl(tags = tags).withTexts(arabic, english),
    )

    suspend fun startWithSmallCatalogue() {
        addPassage("الحمد لله", "Praise be to God")
        seedState.markSeeded()
    }
}

internal suspend fun withGatewayTestLibrary(test: suspend GatewayTestLibrary.() -> Unit) {
    check(isolatedProfile) { "Run gateway tests with the isolated Gradle test profile" }
    val home = Path.of(System.getProperty("user.home")).toRealPath()
    check(home.parent == Path.of("build", "tmp", "test").toRealPath())
    val directory = Files.createTempDirectory(home, "gateway-")
    try {
        val url = "jdbc:h2:mem:gateway_${UUID.randomUUID()};DATABASE_TO_LOWER=TRUE"
        // Hold the database open across repository transactions. Closing this connection drops it.
        DriverManager.getConnection(url, "sa", "").use {
            val database =
                Database.connect(
                    url = url,
                    driver = "org.h2.Driver",
                    user = "sa",
                    password = "",
                    databaseConfig = ExposedDatabaseConfig.INSTANCE,
                )
            try {
                database.migrateToLatestSchema()
                coroutineScope { GatewayTestLibrary(database, this, directory).test() }
            } finally {
                TransactionManager.closeAndUnregister(database)
            }
        }
    } finally {
        directory.toFile().deleteRecursively()
    }
}
