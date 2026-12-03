package com.illustar0.teishucan.data

import android.content.Context
import androidx.datastore.dataStoreFile
import com.illustar0.teishucan.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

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
@Singleton
class OfflineCacheRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val timetable: TimetableRepository,
    private val classrooms: ClassroomRepository,
    private val campusCard: CampusCardRepository,
    private val electricity: ElectricityRepository,
    private val portrait: PortraitRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun sizeBytes(): Long = withContext(ioDispatcher) {
        snapshotPayloadBytes(SnapshotFileNames.map(context::dataStoreFile))
    }

    suspend fun clear() {
        timetable.clearCache()
        classrooms.clearCache()
        campusCard.clearCache()
        electricity.clearCache()
        portrait.clearCache()
        withContext(ioDispatcher) {
            context.dataStoreFile(LegacyTimetableRawSnapshotFileName).delete()
        }
    }
}

internal fun snapshotPayloadBytes(files: Iterable<File>): Long =
    files.sumOf { file -> file.length().takeIf { it > EmptySnapshotBytes } ?: 0L }
