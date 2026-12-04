package com.illustar0.teishucan.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.illustar0.teishucan.concurrency.PendingFailure
import com.illustar0.teishucan.data.CalendarSyncException
import com.illustar0.teishucan.data.LogExportException
import com.illustar0.teishucan.data.UpdateCheckException
import com.illustar0.teishucan.data.UpdateChecksumMismatchException
import com.illustar0.teishucan.data.UpdateDownloadException
import com.illustar0.teishucan.data.UpdateRateLimitedException
import com.illustar0.teishucan.domain.CampusFeature
import com.illustar0.teishucan.domain.CampusRequestException
import com.illustar0.teishucan.domain.InvalidMeterLocationException
import com.illustar0.teishucan.domain.campusReason
import com.illustar0.teishucan.platform.InvalidUpdateApkException
import com.illustar0.teishucan.platform.UpdateInstallException
import com.illustar0.teishucan.platform.rememberPlatformToastPresenter
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.about_update_download_failed
import com.illustar0.teishucan.resources.about_update_install_failed
import com.illustar0.teishucan.resources.about_update_rate_limited
import com.illustar0.teishucan.resources.about_update_verification_failed
import com.illustar0.teishucan.resources.campus_card_refresh_failed
import com.illustar0.teishucan.resources.classrooms_refresh_failed
import com.illustar0.teishucan.resources.electricity_meter_reselect_location
import com.illustar0.teishucan.resources.electricity_refresh_failed
import com.illustar0.teishucan.resources.login_failed
import com.illustar0.teishucan.resources.profile_refresh_failed
import com.illustar0.teishucan.resources.refresh_failed
import com.illustar0.teishucan.resources.service_open_failed
import com.illustar0.teishucan.resources.settings_about_export_logs_failed
import com.illustar0.teishucan.resources.settings_about_update_check_failed
import com.illustar0.teishucan.resources.timetable_export_calendar_failed
import com.illustar0.teishucan.resources.timetable_export_ics_failed
import com.illustar0.teishucan.resources.timetable_refresh_failed
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * 用轻提示展示 [failures] 里待提示的失败，提示后确认消费。
 *
 * 优先显示校园服务给出的原因，其次是该失败场景的提示语，都没有时回退到 [fallbackMessage]。
 */
@Composable
fun FailureToasts(failures: PendingFailure, fallbackMessage: StringResource = Res.string.refresh_failed) {
    val failure by failures.failure.collectAsStateWithLifecycle()
    val toast = rememberPlatformToastPresenter()

    failure?.let { shownFailure ->
        val message = shownFailure.campusReason ?: stringResource(shownFailure.messageRes ?: fallbackMessage)
        LaunchedEffect(shownFailure, message) {
            toast.show(message)
            failures.acknowledge(shownFailure)
        }
    }
}

private val Exception.messageRes: StringResource?
    get() = when (this) {
        is InvalidMeterLocationException -> Res.string.electricity_meter_reselect_location
        is UpdateCheckException -> Res.string.settings_about_update_check_failed
        is UpdateRateLimitedException -> Res.string.about_update_rate_limited
        is UpdateChecksumMismatchException,
        is InvalidUpdateApkException,
        -> Res.string.about_update_verification_failed

        is UpdateDownloadException -> Res.string.about_update_download_failed
        is UpdateInstallException -> Res.string.about_update_install_failed
        is LogExportException -> Res.string.settings_about_export_logs_failed
        is CalendarSyncException -> Res.string.timetable_export_calendar_failed
        is IcsExportException -> Res.string.timetable_export_ics_failed
        is CampusRequestException -> when (feature) {
            CampusFeature.Account -> Res.string.login_failed
            CampusFeature.Profile -> Res.string.profile_refresh_failed
            CampusFeature.Timetable -> Res.string.timetable_refresh_failed
            CampusFeature.Classrooms -> Res.string.classrooms_refresh_failed
            CampusFeature.CampusCard -> Res.string.campus_card_refresh_failed
            CampusFeature.Electricity -> Res.string.electricity_refresh_failed
            CampusFeature.Services -> Res.string.service_open_failed
        }

        else -> null
    }

class IcsExportException(cause: Throwable) : Exception(cause)
