package com.illustar0.teishucan.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec

/** 与 [PagerNavigationSpringSpec] 阻尼和刚度一致的位移弹簧，供弹层内翻页等水平滑动转场使用。 */
val PageSlideSpec: SpringSpec<IntOffset> = spring(
    dampingRatio = PagerNavigationSpringSpec.dampingRatio,
    stiffness = PagerNavigationSpringSpec.stiffness,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)
