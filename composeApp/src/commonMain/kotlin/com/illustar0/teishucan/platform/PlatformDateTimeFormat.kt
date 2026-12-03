package com.illustar0.teishucan.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.illustar0.teishucan.ui.component.DayNameStyle
import com.illustar0.teishucan.ui.component.LocalizedFormatter
import kotlinx.datetime.DayOfWeek

@Composable
internal expect fun rememberPlatformLocalizedFormatter(skeleton: String): LocalizedFormatter

@Composable
internal expect fun rememberPlatformClassTimeFormatter(): LocalizedFormatter

@Composable
@ReadOnlyComposable
internal expect fun platformLocalizedDayName(day: DayOfWeek, style: DayNameStyle): String
