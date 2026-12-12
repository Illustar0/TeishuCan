package com.illustar0.teishucan.domain

private const val AsteriskName = "***"
private const val AsteriskFaculty = "******"
private const val AsteriskAccount = "********"
private const val RedactedName = "▇▇▇"
private const val RedactedFaculty = "▇▇▇▇▇"
private const val RedactedAccount = "▇▇▇▇▇▇"

private const val IdeographTwoCharMin = 3
private const val IdeographTwoCharMax = 4
private const val AvatarMaxChars = 2

/** 界面展示个人身份信息时的隐私伪装预设。仅作用于界面展示，不改动底层会话与学籍数据。 */
enum class PrivacyMask {
    None,
    Asterisks,
    Redacted,
    Traveler,
    Rover,
    Appraiser,
    Trailblazer,
    Proxy,
    Captain,
    Doctor,
    Endministrator,
    ;

    val isEnabled: Boolean
        get() = this != None
}

/** 开启隐私保护后用于替换真实姓名与学院的展示文本。 */
data class PrivacyDisguise(
    val name: String,
    val faculty: String,
)

/** 经过隐私规则投影后的界面账号展示模型，供首页与设置页统一消费。 */
data class DisplayedAccount(
    val account: String,
    val profile: StudentProfile,
    val avatarLabel: String,
    val canShowPortrait: Boolean,
)

/**
 * 解析当前预设对应的替换姓名与学院；[PrivacyMask.None] 不替换，返回 `null`。
 *
 * 符号遮挡预设直接返回固定长度掩码以避免泄漏真实字数，角色预设通过 [roleDisguise] 读取本地化文本。
 */
fun PrivacyMask.disguiseOrNull(roleDisguise: (PrivacyMask) -> PrivacyDisguise): PrivacyDisguise? = when (this) {
    PrivacyMask.None -> null
    PrivacyMask.Asterisks -> PrivacyDisguise(name = AsteriskName, faculty = AsteriskFaculty)
    PrivacyMask.Redacted -> PrivacyDisguise(name = RedactedName, faculty = RedactedFaculty)
    PrivacyMask.Traveler,
    PrivacyMask.Rover,
    PrivacyMask.Appraiser,
    PrivacyMask.Trailblazer,
    PrivacyMask.Proxy,
    PrivacyMask.Captain,
    PrivacyMask.Doctor,
    PrivacyMask.Endministrator,
    -> roleDisguise(this)
}

/**
 * 将已登录账号投影为界面展示态。
 *
 * 开启 [mask] 时替换姓名与学院、以固定长度遮挡学号并擦除内部 `uid`，原 `identityType` 保持不变；
 * [isAvatarMasked] 为 `true` 时同时隐藏真实证件照并改用伪装词根生成文字头像。
 */
fun AccountState.SignedIn.maskedWith(
    mask: PrivacyMask,
    isAvatarMasked: Boolean = true,
    roleDisguise: (PrivacyMask) -> PrivacyDisguise,
): DisplayedAccount {
    val disguise = mask.disguiseOrNull(roleDisguise)
        ?: return DisplayedAccount(
            account = account,
            profile = profile,
            avatarLabel = avatarShortName(profile.name),
            canShowPortrait = true,
        )
    val maskedAccount = if (mask == PrivacyMask.Redacted) RedactedAccount else AsteriskAccount
    return DisplayedAccount(
        account = maskedAccount,
        profile = StudentProfile(
            name = disguise.name,
            faculty = disguise.faculty,
            identityType = profile.identityType,
            uid = null,
        ),
        avatarLabel = if (isAvatarMasked) {
            disguiseAvatarShortName(disguise.name)
        } else {
            avatarShortName(profile.name)
        },
        canShowPortrait = !isAvatarMasked,
    )
}

/** 从真实姓名提取文字头像短名：3 至 4 字汉字人名取末尾两字（名），其余短名原样保留或取首字符大写。 */
internal fun avatarShortName(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return ""
    val isCompactIdeographs = trimmed.length in IdeographTwoCharMin..IdeographTwoCharMax &&
        trimmed.all(Char::isHanIdeograph)
    return when {
        isCompactIdeographs -> trimmed.takeLast(AvatarMaxChars)
        trimmed.length <= AvatarMaxChars -> trimmed
        else -> trimmed.take(1).uppercase()
    }
}

/** 从伪装头衔或掩码提取文字头像短名：汉字称号取前两字词根（避免切出「泊者」等后缀），其余取首字符大写。 */
internal fun disguiseAvatarShortName(title: String): String {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.all(Char::isHanIdeograph)) {
        trimmed.take(AvatarMaxChars)
    } else {
        trimmed.take(1).uppercase()
    }
}

private fun Char.isHanIdeograph(): Boolean =
    this in '\u4E00'..'\u9FFF' || this in '\u3400'..'\u4DBF' || this in '\uF900'..'\uFAFF' || this == '\u3007'
