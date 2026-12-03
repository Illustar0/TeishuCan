package com.illustar0.teishucan.data

import com.illustar0.teishucan.di.IoDispatcher
import com.illustar0.teishucan.platform.PlatformEnvironment
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path

/** 空快照序列化后只占 `"null"` 四个字节，不算入有效离线缓存体积。 */
private const val EmptySnapshotBytes = 4L

private val SnapshotFileNames = listOf(
    TimetableSnapshotFileName,
    LegacyTimetableRawSnapshotFileName,
    ClassroomsSnapshotFileName,
    CampusCardSnapshotFileName,
    ElectricitySnapshotFileName,
    PortraitSnapshotFileName,
)

/** 统计并清除各功能仓库保存在本机的离线业务快照，不触碰会话、电表配置、冲突置顶与偏好设置。 */
@SingleIn(AppScope::class)
class OfflineCacheRepository internal constructor(
    private val stores: JsonDataStoreFactory,
    private val fileSystem: FileSystem,
    private val timetable: TimetableRepository,
    private val classrooms: ClassroomRepository,
    private val campusCard: CampusCardRepository,
    private val electricity: ElectricityRepository,
    private val portrait: PortraitRepository,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        stores: JsonDataStoreFactory,
        environment: PlatformEnvironment,
        timetable: TimetableRepository,
        classrooms: ClassroomRepository,
        campusCard: CampusCardRepository,
        electricity: ElectricityRepository,
        portrait: PortraitRepository,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        stores = stores,
        fileSystem = environment.fileSystem,
        timetable = timetable,
        classrooms = classrooms,
        campusCard = campusCard,
        electricity = electricity,
        portrait = portrait,
        ioDispatcher = ioDispatcher,
    )

    suspend fun sizeBytes(): Long = withContext(ioDispatcher) {
        snapshotPayloadBytes(SnapshotFileNames.map(stores::filePath), fileSystem)
    }

    suspend fun clear() {
        timetable.clearCache()
        classrooms.clearCache()
        campusCard.clearCache()
        electricity.clearCache()
        portrait.clearCache()
        withContext(ioDispatcher) {
            fileSystem.delete(stores.filePath(LegacyTimetableRawSnapshotFileName), mustExist = false)
        }
    }
}

internal fun snapshotPayloadBytes(files: Iterable<Path>, fileSystem: FileSystem): Long =
    files.sumOf { path ->
        fileSystem.metadataOrNull(path)?.size?.takeIf { it > EmptySnapshotBytes } ?: 0L
    }
