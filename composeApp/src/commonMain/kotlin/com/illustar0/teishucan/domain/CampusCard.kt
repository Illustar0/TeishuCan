package com.illustar0.teishucan.domain

import com.illustar0.zzu.Decimal
import kotlin.time.Instant

val LowCampusCardBalanceThresholdYuan: Decimal = Decimal.parse("20")

data class CampusCardSnapshot(val balanceYuan: Decimal?, val fetchedAt: Instant?)

/** 校园卡余额 [balanceYuan] 是否已低于需要提醒充值的阈值（20 元，含透支负余额）。 */
fun isLowCampusCardBalance(balanceYuan: Decimal): Boolean =
    balanceYuan < LowCampusCardBalanceThresholdYuan
