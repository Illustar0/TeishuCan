package com.illustar0.teishucan.data

import android.os.Build
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.BuildConfig
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.domain.AppPreferences
import com.illustar0.teishucan.domain.AppRelease
import com.illustar0.teishucan.domain.GithubUpdateChannel
import com.illustar0.teishucan.domain.UpdateManifest
import com.illustar0.teishucan.domain.UpdateManifestUrl
import com.illustar0.teishucan.domain.isNewerSemVer
import com.illustar0.teishucan.domain.resolveGithubUrl
import com.illustar0.teishucan.domain.selectAssetForAbis
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.URLProtocol
import io.ktor.http.isSuccess
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val log = Logger.withTag("TeishuCan.Update")

private val ManifestJson = Json { ignoreUnknownKeys = true }

/** 负责通过 Ktor 拉取 `latest.json` 更新清单、校验 SemVer 并按设备 ABI 选出匹配的更新资产。 */
@Singleton
class AppUpdateRepository internal constructor(
    private val httpClient: HttpClient,
    private val preferencesFlow: Flow<AppPreferences>,
    private val supportedAbis: () -> List<String>,
    private val installedVersion: () -> String,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        httpClient: HttpClient,
        preferences: AppPreferencesRepository,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        httpClient = httpClient,
        preferencesFlow = preferences.preferences,
        supportedAbis = { Build.SUPPORTED_ABIS.toList() },
        installedVersion = { BuildConfig.VERSION_NAME },
        ioDispatcher = ioDispatcher,
    )

    /** 拉取并解析最新正式版清单；当远端 SemVer 严格高于本机版本时返回 [AppRelease]，否则返回 `null`。 */
    suspend fun checkForUpdate(): AppRelease? {
        val prefs = preferencesFlow.first()
        return checkForUpdate(prefs.githubUpdateChannel, prefs.customGithubProxyUrl)
    }

    suspend fun checkForUpdate(
        channel: GithubUpdateChannel,
        customProxyUrl: String,
    ): AppRelease? = withContext(ioDispatcher) {
        val requestUrl = resolveGithubUrl(UpdateManifestUrl, channel, customProxyUrl)
        log.i { "Checking app updates via $channel" }
        val response = httpClient.get(requestUrl) {
            header(HttpHeaders.Accept, "application/json")
        }
        ensureSecureSuccess(response)
        val manifest = ManifestJson.decodeFromString<UpdateManifest>(response.bodyAsText())
        val currentVersion = installedVersion()
        if (!isNewerSemVer(manifest.version, currentVersion)) {
            log.i { "App is up to date: local=$currentVersion, remote=${manifest.version}" }
            return@withContext null
        }
        val asset = selectAssetForAbis(manifest.assets, supportedAbis())
        log.i { "Update available: local=$currentVersion, remote=${manifest.version}, abi=${asset?.abi}" }
        AppRelease(
            version = manifest.version,
            tag = manifest.tag,
            notes = manifest.notes,
            releaseUrl = manifest.releaseUrl,
            asset = asset,
        )
    }
}

private fun ensureSecureSuccess(response: HttpResponse) {
    if (!response.status.isSuccess()) {
        throw IOException("HTTP ${response.status.value}")
    }
    if (response.call.request.url.protocol != URLProtocol.HTTPS) {
        throw IOException("HTTPS required")
    }
}
