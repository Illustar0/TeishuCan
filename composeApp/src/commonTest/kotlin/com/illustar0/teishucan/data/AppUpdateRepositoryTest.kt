package com.illustar0.teishucan.data

import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.LatestRelease
import com.illustar0.teishucan.domain.UpdateAsset
import com.illustar0.teishucan.domain.UpdateDownload
import com.illustar0.teishucan.domain.UpdateOffer
import com.illustar0.teishucan.platform.PlatformFeature
import com.illustar0.teishucan.platform.UpdateEngine
import com.illustar0.teishucan.platform.UpdateInstallResult
import com.illustar0.teishucan.platform.UpdateVerificationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem

@OptIn(ExperimentalUuidApi::class)
class AppUpdateRepositoryTest {
    private class MutableClock(var now: Instant) : Clock {
        override fun now(): Instant = now
    }

    private class FakeReleasePageEngine(
        private val onCheck: suspend () -> LatestRelease?,
    ) : UpdateEngine.ReleasePage {
        override suspend fun latestRelease(): LatestRelease? = onCheck()
    }

    private class FakeSelfInstallEngine(
        private val onCheck: suspend () -> LatestRelease?,
        private val packagePredicate: (LatestRelease) -> Boolean = { true },
        private val onDownload: suspend (LatestRelease, AppPreferences, suspend (Float?) -> Unit) -> Unit =
            { _, _, onProgress -> onProgress(1f) },
        private val onInstall: () -> UpdateInstallResult = { UpdateInstallResult.InstallerOpened },
    ) : UpdateEngine.SelfInstall {
        val cleanupKeepVersions = mutableListOf<String?>()

        override suspend fun latestRelease(): LatestRelease? = onCheck()

        override fun hasInstallablePackage(release: LatestRelease): Boolean = packagePredicate(release)

        override suspend fun download(
            release: LatestRelease,
            preferences: AppPreferences,
            onProgress: suspend (Float?) -> Unit,
        ) {
            onDownload(release, preferences, onProgress)
        }

        override fun install(): UpdateInstallResult = onInstall()

        override suspend fun cleanupCache(keep: LatestRelease?) {
            cleanupKeepVersions += keep?.version
        }
    }

    private fun latestRelease(version: String, withAsset: Boolean = true): LatestRelease = LatestRelease(
        version = version,
        tag = "v$version",
        notes = "## Changes\n- Update check",
        releaseUrl = "https://github.com/Illustar0/TeishuCan/releases/tag/v$version",
        assets = if (withAsset) {
            listOf(
                UpdateAsset(
                    name = "TeishuCan-$version-arm64-v8a.apk",
                    url = "https://github.com/Illustar0/TeishuCan/releases/download/v$version/" +
                        "TeishuCan-$version-arm64-v8a.apk",
                    sha256 = "a".repeat(64),
                    size = 100L,
                ),
            )
        } else {
            emptyList()
        },
    )

    private suspend fun AppUpdateRepository.awaitOffer(predicate: (UpdateOffer?) -> Boolean): UpdateOffer? =
        state.first { predicate(it.offer) }.offer

    private fun createRepository(
        engineFeature: PlatformFeature<UpdateEngine>,
        fileSystem: FileSystem = FakeFileSystem(),
        preferences: AppPreferences = AppPreferences(),
        preferencesFlow: Flow<AppPreferences> = MutableStateFlow(preferences),
        installedVersion: () -> String = { "0.1.0" },
        clock: Clock = MutableClock(Instant.parse("2026-12-02T00:00:00Z")),
        initialCache: UpdateCheckCache = UpdateCheckCache(),
        scope: CoroutineScope,
    ): AppUpdateRepository {
        val cacheStore = JsonDataStore(
            path = "/datastore/cache_${Uuid.random()}.json".toPath(),
            serializer = JsonSerializer(initialCache, UpdateCheckCache.serializer()),
            scope = scope,
            fileSystem = fileSystem,
        )
        return AppUpdateRepository(
            engineFeature = engineFeature,
            preferencesFlow = preferencesFlow,
            cacheStore = cacheStore,
            installedVersion = installedVersion,
            clock = clock,
            scope = scope,
            ioDispatcher = Dispatchers.Default,
        )
    }

    @Test
    fun unavailableEngine_disablesChecksAndIgnoresCachedRelease() = runTest {
        val repo = createRepository(
            engineFeature = PlatformFeature.Unavailable,
            initialCache = UpdateCheckCache(
                checkedAt = Instant.parse("2026-12-01T00:00:00Z"),
                release = latestRelease("0.2.0"),
            ),
            scope = backgroundScope,
        )

        assertFalse(repo.isSupported)
        assertFalse(repo.isSelfInstallSupported)
        assertNull(repo.state.value.offer)
        assertNull(repo.checkForUpdate())
        repo.checkIfStale()
        assertNull(repo.state.value.offer)
    }

    @Test
    fun checkForUpdate_releasePageEngine_offersReleaseWithoutPackage() = runTest {
        val engine = FakeReleasePageEngine { latestRelease("0.2.0") }
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            scope = backgroundScope,
        )

        val release = repo.checkForUpdate()

        assertTrue(repo.isSupported)
        assertFalse(repo.isSelfInstallSupported)
        assertEquals("0.2.0", release?.version)
        assertEquals("v0.2.0", release?.displayTag)
        assertFalse(release?.isPackageAvailable == true)
    }

    @Test
    fun checkForUpdate_devBuildAheadOfRelease_returnsNull() = runTest {
        val engine = FakeSelfInstallEngine(onCheck = { latestRelease("0.2.0") })
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            installedVersion = { "0.3.0-dev.3+gabc1234" },
            scope = backgroundScope,
        )

        assertNull(repo.checkForUpdate())
        assertNull(repo.state.value.offer)
    }

    @Test
    fun checkForUpdate_engineError_preservesPreviouslyCachedRelease() = runTest {
        var shouldFail = false
        val engine = FakeSelfInstallEngine(
            onCheck = {
                if (shouldFail) throw IOException("HTTP 503")
                latestRelease("0.2.0")
            },
        )
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            scope = backgroundScope,
        )

        assertNotNull(repo.checkForUpdate())
        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)

        shouldFail = true
        val failure = assertFailsWith<IOException> { repo.checkForUpdate() }
        assertTrue(failure.message.orEmpty().contains("503"))
        assertEquals("0.2.0", repo.state.value.offer?.release?.version)
    }

    @Test
    fun checkForUpdate_rateLimited_sendsNoRequestUntilRetryTime() = runTest {
        val clock = MutableClock(Instant.parse("2026-12-02T08:00:00Z"))
        val retryAt = clock.now + 30.minutes
        var requestCount = 0
        val engine = FakeSelfInstallEngine(
            onCheck = {
                requestCount++
                if (requestCount == 1) throw UpdateRateLimitedException(retryAt)
                latestRelease("0.2.0")
            },
        )
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            clock = clock,
            scope = backgroundScope,
        )

        assertEquals(retryAt, assertFailsWith<UpdateRateLimitedException> { repo.checkForUpdate() }.retryAt)
        clock.now += 10.minutes
        assertFailsWith<UpdateRateLimitedException> { repo.checkForUpdate() }
        repo.checkIfStale()
        assertEquals(1, requestCount)

        clock.now = retryAt
        assertEquals("0.2.0", repo.checkForUpdate()?.version)
        assertEquals(2, requestCount)
    }

    @Test
    fun checkIfStale_throttlesWithinIntervalAndCleansCacheAfterUpgrade() = runTest {
        var requestCount = 0
        val engine = FakeSelfInstallEngine(
            onCheck = {
                requestCount++
                latestRelease("0.2.0")
            },
        )
        val clock = MutableClock(Instant.parse("2026-12-02T08:00:00Z"))
        var installed = "0.1.0"
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            installedVersion = { installed },
            clock = clock,
            scope = backgroundScope,
        )

        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)
        assertEquals("0.2.0", engine.cleanupKeepVersions.last())

        clock.now += 2.hours
        repo.checkIfStale()
        assertEquals(1, requestCount)

        installed = "0.2.0"
        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertNull(repo.awaitOffer { it == null })
        assertNull(engine.cleanupKeepVersions.last())

        clock.now += 25.hours
        repo.checkIfStale()
        assertEquals(2, requestCount)
    }

    @Test
    fun checkIfStale_autoCheckDisabled_skipsNetworkButCleansUpgradedCacheAndAllowsManualCheck() = runTest {
        var requestCount = 0
        val engine = FakeSelfInstallEngine(
            onCheck = {
                requestCount++
                latestRelease("0.2.0")
            },
        )
        val clock = MutableClock(Instant.parse("2026-12-02T08:00:00Z"))
        var installed = "0.1.0"
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            preferences = AppPreferences(isAutoUpdateCheckEnabled = false),
            installedVersion = { installed },
            clock = clock,
            scope = backgroundScope,
        )

        repo.checkIfStale()
        assertEquals(0, requestCount)
        assertNull(repo.state.value.offer)

        assertNotNull(repo.checkForUpdate())
        assertEquals(1, requestCount)
        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)

        installed = "0.2.0"
        clock.now += 25.hours
        repo.checkIfStale()
        assertEquals(1, requestCount)
        assertNull(repo.awaitOffer { it == null })
        assertNull(engine.cleanupKeepVersions.last())
    }

    @Test
    fun checkOnForeground_togglingAutoCheck_skipsWhenDisabledAndChecksWhenReEnabled() = runTest {
        var requestCount = 0
        var remoteVersion = "0.2.0"
        val engine = FakeSelfInstallEngine(
            onCheck = {
                requestCount++
                latestRelease(remoteVersion)
            },
        )
        val clock = MutableClock(Instant.parse("2026-12-02T08:00:00Z"))
        var installed = "0.1.0"
        val preferencesState = MutableStateFlow(AppPreferences(isAutoUpdateCheckEnabled = true))
        val isForeground = MutableStateFlow(true)
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            preferencesFlow = preferencesState,
            installedVersion = { installed },
            clock = clock,
            scope = backgroundScope,
        )

        repo.checkOnForeground(isForeground)
        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)
        assertEquals(1, requestCount)

        preferencesState.value = AppPreferences(isAutoUpdateCheckEnabled = false)
        isForeground.value = false
        installed = "0.2.0"
        remoteVersion = "0.3.0"
        clock.now += 25.hours
        isForeground.value = true

        assertNull(repo.awaitOffer { it == null })
        assertEquals(1, requestCount)

        preferencesState.value = AppPreferences(isAutoUpdateCheckEnabled = true)
        assertNotNull(repo.awaitOffer { it?.release?.version == "0.3.0" })
        assertEquals(2, requestCount)
    }

    @Test
    fun checkForUpdate_callerCancelledMidFlight_completesSharedRequestAndPersistsCache() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        var requestCount = 0
        val engine = FakeSelfInstallEngine(
            onCheck = {
                requestCount++
                started.complete(Unit)
                gate.await()
                latestRelease("0.2.0")
            },
        )
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            scope = backgroundScope,
        )

        val caller = launch { repo.checkForUpdate() }
        started.await()
        caller.cancelAndJoin()
        gate.complete(Unit)

        assertEquals("0.2.0", repo.awaitOffer { it != null }?.release?.version)
        assertEquals(1, requestCount)
    }

    @Test
    fun startDownload_andInstall_transitionsToReadyAndDropsStateOnNewerReleaseOrVerificationFailure() = runTest {
        var remoteVersion = "0.2.0"
        var installShouldFail = false
        var observedChannel: GithubUpdateChannel? = null
        val engine = FakeSelfInstallEngine(
            onCheck = { latestRelease(remoteVersion) },
            onDownload = { _, prefs, onProgress ->
                observedChannel = prefs.githubUpdateChannel
                onProgress(0.5f)
                onProgress(1f)
            },
            onInstall = {
                if (installShouldFail) throw UpdateVerificationException("missing file")
                UpdateInstallResult.InstallerOpened
            },
        )
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            preferences = AppPreferences(githubUpdateChannel = GithubUpdateChannel.Proxy7ed),
            scope = backgroundScope,
        )

        repo.checkForUpdate()
        repo.awaitOffer { it != null }
        repo.startDownload()
        val downloaded = repo.awaitOffer { it?.download is UpdateDownload.Ready }
        assertEquals("0.2.0", downloaded?.release?.version)
        assertEquals(GithubUpdateChannel.Proxy7ed, observedChannel)
        assertEquals(UpdateInstallResult.InstallerOpened, repo.install())

        installShouldFail = true
        assertFailsWith<UpdateVerificationException> { repo.install() }
        assertNull(repo.awaitOffer { it?.download == null }?.download)

        installShouldFail = false
        repo.startDownload()
        repo.awaitOffer { it?.download is UpdateDownload.Ready }

        remoteVersion = "0.3.0"
        repo.checkForUpdate()
        assertNull(repo.awaitOffer { it?.release?.version == "0.3.0" }?.download)
    }

    @Test
    fun startDownload_verificationFailure_capturesUpdateVerificationExceptionDirectly() = runTest {
        val engine = FakeSelfInstallEngine(
            onCheck = { latestRelease("0.2.0") },
            onDownload = { _, _, _ -> throw UpdateVerificationException("bad hash") },
        )
        val repo = createRepository(
            engineFeature = PlatformFeature.Available(engine),
            scope = backgroundScope,
        )

        repo.checkForUpdate()
        repo.awaitOffer { it != null }
        repo.startDownload()

        val failure = repo.failure.failure.first { it != null }
        assertIs<UpdateVerificationException>(failure)
        assertNull(repo.awaitOffer { it?.download == null }?.download)
    }
}
