package com.illustar0.teishucan.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.core.okio.OkioSerializer
import androidx.datastore.core.okio.OkioStorage
import co.touchlab.kermit.Logger
import com.illustar0.teishucan.data.migration.StoredFileMigration
import com.illustar0.teishucan.data.migration.StoredFileMigrations
import com.illustar0.teishucan.di.ApplicationScope
import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.platform.PlatformEnvironment
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.Json
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.IOException
import okio.Path

private val log = Logger.withTag("TeishuCan.Storage")

internal const val DataStoreSubdirName = "datastore"

/**
 * 本机存储共用的 JSON 格式：容忍旧版本写下的多余字段和未知枚举值。
 *
 * 等于默认值的字段也照样写下，保存的就是写入时的值，日后修改默认值不会改变已保存的内容。
 *
 * 当前格式由 `StoredFormatTest` 固定，模型只描述当前格式。改名或换类型时，在 [StoredFileMigrations]
 * 里加一条迁移，把旧版本留下的文件升级过来。
 */
internal val StoreJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

/**
 * 本机存储的唯一入口：每个文件一个基于 [OkioStorage] 的 DataStore，在应用作用域内的 IO 线程上读写，与进程同寿命。
 *
 * DataStore 要求同一个文件在进程里只有一个实例，所以只能由单例调用这里的 create 方法，每个文件一次。
 */
@SingleIn(AppScope::class)
class JsonDataStoreFactory internal constructor(
    private val datastoreDir: Path,
    private val fileSystem: FileSystem,
    applicationScope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        environment: PlatformEnvironment,
        @ApplicationScope applicationScope: CoroutineScope,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        datastoreDir = environment.storagePaths.datastoreDir,
        fileSystem = environment.fileSystem,
        applicationScope = applicationScope,
        ioDispatcher = ioDispatcher,
    )

    internal val scope = CoroutineScope(applicationScope.coroutineContext + ioDispatcher)

    internal fun filePath(name: String): Path = datastoreDir / name

    /** 以明文 JSON 存在 [name] 里的值。旧版本留下的格式先经 [StoredFileMigrations] 升级。 */
    internal fun <T> create(name: String, defaultValue: T, serializer: KSerializer<T>): JsonDataStore<T> =
        JsonDataStore(
            path = filePath(name),
            serializer = JsonSerializer(defaultValue, serializer),
            scope = scope,
            fileSystem = fileSystem,
            migration = StoredFileMigrations[name],
        )

    /** 以自定义 [OkioSerializer] 存在 [name] 里的值，如平台加密存档。 */
    internal fun <T> createWithSerializer(name: String, serializer: OkioSerializer<T>): JsonDataStore<T> =
        JsonDataStore(filePath(name), serializer, scope, fileSystem)

    /** 以明文 JSON 存在 [name] 里、跟随 [session] 的登录快照，见 [SnapshotStore]。 */
    internal fun <T> createSnapshotStore(
        name: String,
        initial: T,
        serializer: KSerializer<T>,
        session: StateFlow<SnapshotSession>,
    ): SnapshotStore<T> {
        val store = create(name, defaultValue = null, Snapshot.serializer(serializer).nullable)
        return SnapshotStore(store, initial, session, scope)
    }
}

/**
 * 存在 [path] 里的一个值，读写都经过 DataStore。
 *
 * 内容无法解析时整个文件换回默认值，单个未知枚举值只退回该字段的默认值。文件读不出来时也读作默认值，
 * 本机存储出问题不应阻止应用启动。这两种情况都会丢失保存的内容，所以记为 Error 上报。
 *
 * [migration] 在 DataStore 第一次取用文件路径时运行，那时它还没有读写这个文件。
 */
internal class JsonDataStore<T>(
    path: Path,
    serializer: OkioSerializer<T>,
    scope: CoroutineScope,
    fileSystem: FileSystem,
    migration: StoredFileMigration? = null,
) {
    private val defaultValue = serializer.defaultValue

    private val store = DataStoreFactory.create(
        storage = OkioStorage(
            fileSystem = fileSystem,
            serializer = serializer,
            producePath = {
                migration?.let { migrateQuietly(it, fileSystem, path) }
                path
            },
        ),
        corruptionHandler = ReplaceFileCorruptionHandler { cause ->
            log.e(cause) { "Replaced corrupted \"${path.name}\" with its default value: $cause" }
            defaultValue
        },
        scope = scope,
    )

    val data: Flow<T> = store.data.catch { cause ->
        if (cause !is IOException) throw cause
        log.e(cause) { "Could not read \"${path.name}\", using its default value: $cause" }
        emit(defaultValue)
    }

    /** 以 [transform] 原子地更新保存的值。写入失败时抛出 [IOException]，保存的值保持原样。 */
    suspend fun update(transform: (T) -> T): T = store.updateData { transform(it) }
}

/** 迁移失败时照常打开原文件：读不懂的内容会由 DataStore 的损坏处理换回默认值。 */
private fun migrateQuietly(migration: StoredFileMigration, fileSystem: FileSystem, path: Path) {
    try {
        migration.migrate(fileSystem, path)
    } catch (cause: IOException) {
        log.e(cause) { "Could not migrate \"${path.name}\": $cause" }
    }
}

/** 把 DataStore 的内容存成 [StoreJson]。无法解析时抛出 [CorruptionException]，交给 DataStore 的损坏处理。 */
internal class JsonSerializer<T>(
    override val defaultValue: T,
    private val serializer: KSerializer<T>,
) : OkioSerializer<T> {
    override suspend fun readFrom(source: BufferedSource): T = try {
        StoreJson.decodeFromString(serializer, source.readUtf8())
    } catch (cause: IllegalArgumentException) {
        // 包括 JSON 本身损坏时的 SerializationException，以及日期等字段解析失败。
        throw CorruptionException("Cannot decode the stored JSON", cause)
    }

    override suspend fun writeTo(t: T, sink: BufferedSink) {
        sink.writeUtf8(StoreJson.encodeToString(serializer, t))
    }
}
