package com.illustar0.teishucan.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.illustar0.teishucan.domain.ClassReminderLeadTime
import com.illustar0.teishucan.reminder.ClassReminderAccess
import com.illustar0.teishucan.reminder.ClassReminderEngine
import com.illustar0.teishucan.reminder.ClassReminders
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val StateStopTimeout = 5.seconds

/** 设置页里的上课提醒：开关 [isEnabled]、提前时长 [leadTime]，以及用户在系统设置里尚未允许的 [missingAccess]。 */
@Immutable
data class ClassReminderSettingsState(
    val isEnabled: Boolean,
    val leadTime: ClassReminderLeadTime = ClassReminderLeadTime.Minutes30,
    val missingAccess: List<ClassReminderAccess> = emptyList(),
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class ClassReminderViewModel(
    private val reminders: ClassReminders,
    private val engine: ClassReminderEngine,
) : ViewModel() {
    /** 系统设置只在页面可见时检查，读到之前为 null。 */
    private val missingAccess = MutableStateFlow<List<ClassReminderAccess>?>(null)
    private var lastLocaleTag: String? = null

    /** 开关和系统设置都读出之前为 null，免得开关先关后开地闪一下。 */
    val state: StateFlow<ClassReminderSettingsState?> = combine(
        reminders.preferences,
        missingAccess.filterNotNull(),
    ) { preferences, missing ->
        ClassReminderSettingsState(
            isEnabled = preferences.isEnabled,
            leadTime = preferences.leadTime,
            missingAccess = missing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(stopTimeout = StateStopTimeout), null)

    fun setEnabled(isEnabled: Boolean) {
        viewModelScope.launch {
            reminders.setEnabled(isEnabled)
            if (isEnabled) {
                engine.requestNotificationPermission()
                refreshEnvironment(lastLocaleTag.orEmpty())
            }
        }
    }

    fun setLeadTime(leadTime: ClassReminderLeadTime) {
        viewModelScope.launch { reminders.setLeadTime(leadTime) }
    }

    fun openAccessSettings(access: ClassReminderAccess) {
        engine.openAccessSettings(access)
    }

    /**
     * 检查最新系统权限状态与当前语言 [localeTag]：用户刚授予通知权限或切换语言时立即重排一次，
     * 使正在进行的提醒与通知渠道名称立刻生效，不必等下一次定时唤醒。
     */
    fun checkEnvironment(localeTag: String) {
        viewModelScope.launch { refreshEnvironment(localeTag) }
    }

    private suspend fun refreshEnvironment(localeTag: String) {
        val missing = engine.checkMissingAccess()
        val previousMissing = missingAccess.value
        val previousLocaleTag = lastLocaleTag
        missingAccess.value = missing
        lastLocaleTag = localeTag
        val hasAccessChanged = previousMissing != null && previousMissing != missing
        val hasLocaleChanged = previousLocaleTag != null && previousLocaleTag != localeTag
        if (hasAccessChanged || hasLocaleChanged) reminders.sync()
    }
}
