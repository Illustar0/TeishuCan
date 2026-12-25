package com.illustar0.teishucan.domain

import kotlin.time.Instant
import kotlinx.serialization.Serializable

const val LowElectricityThresholdKwh = 10.0

/** 电表层级中某一级的一个选项；最后一级的 [id] 就是电表本身。 */
data class MeterOption(val id: String, val name: String)

@Serializable
data class MeterLocation(val meterId: String, val path: String)

/** 用户添加的电表。同一位置可以添加多次，因此用 [id] 区分。 */
@Serializable
data class ElectricityMeter(val id: String, val name: String, val location: MeterLocation)

data class MeterReading(val meter: ElectricityMeter, val kilowattHours: Double?)

data class ElectricitySnapshot(val meters: List<MeterReading>, val fetchedAt: Instant?)

/** 剩余电量 [kilowattHours] 是否已低于需要提醒充值的阈值。 */
fun isLowElectricity(kilowattHours: Double): Boolean =
    kilowattHours.isFinite() && kilowattHours < LowElectricityThresholdKwh

/** 将四级宿舍电表路径（如 `柳园 / 12号楼 / 3层 / 301`）缩写为适合窄卡片单行展示的位置（`柳园 12号楼 · 301`）。 */
fun compactMeterLocationPath(path: String): String {
    val segments = path.split('/').map(String::trim).filter(String::isNotEmpty)
    return when (segments.size) {
        0 -> ""
        1 -> segments[0]
        2 -> "${segments[0]} · ${segments[1]}"
        else -> "${segments[0]} ${segments[1]} · ${segments.last()}"
    }
}

/** 所有电表的剩余电量之和；有任意一块尚未查询到时为 null。 */
fun List<MeterReading>.totalKilowattHours(): Double? =
    takeIf { readings -> readings.isNotEmpty() && readings.all { it.kilowattHours != null } }
        ?.sumOf { checkNotNull(it.kilowattHours) }

class InvalidMeterLocationException : Exception("Select the meter location again")

sealed interface MeterRechargeResult {
    data object Succeeded : MeterRechargeResult

    /** 确定没有扣款。[reason] 是校园服务返回的原话，可能没有。 */
    data class Rejected(val reason: String?) : MeterRechargeResult

    /** 可能已经扣款，重试前必须先核对余额。 */
    data object Unconfirmed : MeterRechargeResult
}
