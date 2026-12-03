package com.illustar0.teishucan.ui.services

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.illustar0.teishucan.domain.CampusService
import com.illustar0.teishucan.resources.Res
import com.illustar0.teishucan.resources.ic_lucide_armchair
import com.illustar0.teishucan.resources.ic_lucide_award
import com.illustar0.teishucan.resources.ic_lucide_calendar_clock
import com.illustar0.teishucan.resources.ic_lucide_calendar_off
import com.illustar0.teishucan.resources.ic_lucide_clipboard_check
import com.illustar0.teishucan.resources.ic_lucide_door_open
import com.illustar0.teishucan.resources.ic_lucide_file_pen_line
import com.illustar0.teishucan.resources.ic_lucide_graduation_cap
import com.illustar0.teishucan.resources.ic_lucide_id_card
import com.illustar0.teishucan.resources.ic_lucide_inbox
import com.illustar0.teishucan.resources.ic_lucide_library_big
import com.illustar0.teishucan.resources.ic_lucide_triangle_alert
import com.illustar0.teishucan.resources.service_academic_warnings
import com.illustar0.teishucan.resources.service_academic_warnings_summary
import com.illustar0.teishucan.resources.service_available_classrooms
import com.illustar0.teishucan.resources.service_available_classrooms_summary
import com.illustar0.teishucan.resources.service_campus_card
import com.illustar0.teishucan.resources.service_campus_card_summary
import com.illustar0.teishucan.resources.service_classroom_timetable
import com.illustar0.teishucan.resources.service_classroom_timetable_summary
import com.illustar0.teishucan.resources.service_course_offerings
import com.illustar0.teishucan.resources.service_course_offerings_summary
import com.illustar0.teishucan.resources.service_exams
import com.illustar0.teishucan.resources.service_exams_summary
import com.illustar0.teishucan.resources.service_grades
import com.illustar0.teishucan.resources.service_grades_summary
import com.illustar0.teishucan.resources.service_leave
import com.illustar0.teishucan.resources.service_leave_summary
import com.illustar0.teishucan.resources.service_library
import com.illustar0.teishucan.resources.service_library_reservation
import com.illustar0.teishucan.resources.service_library_reservation_summary
import com.illustar0.teishucan.resources.service_library_summary
import com.illustar0.teishucan.resources.service_mail
import com.illustar0.teishucan.resources.service_mail_summary
import com.illustar0.teishucan.resources.service_president_mailbox
import com.illustar0.teishucan.resources.service_president_mailbox_summary
import com.illustar0.teishucan.resources.service_program_completion
import com.illustar0.teishucan.resources.service_program_completion_summary
import com.illustar0.teishucan.resources.service_school_calendar
import com.illustar0.teishucan.resources.service_school_calendar_summary
import com.illustar0.teishucan.resources.service_student_status
import com.illustar0.teishucan.resources.service_student_status_summary
import com.illustar0.teishucan.resources.service_timetable
import com.illustar0.teishucan.resources.service_timetable_summary
import com.illustar0.teishucan.resources.service_undergrad_eas
import com.illustar0.teishucan.resources.service_undergrad_eas_summary
import com.illustar0.teishucan.resources.services_academic
import com.illustar0.teishucan.resources.services_eas_exams_and_grades
import com.illustar0.teishucan.resources.services_eas_records
import com.illustar0.teishucan.resources.services_eas_schedule
import com.illustar0.teishucan.resources.services_library
import com.illustar0.teishucan.resources.services_student_affairs
import com.illustar0.teishucan.ui.theme.CardSpacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ContactsBook
import top.yukonga.miuix.kmp.icon.extended.Email
import top.yukonga.miuix.kmp.icon.extended.ListView
import top.yukonga.miuix.kmp.icon.extended.Months
import top.yukonga.miuix.kmp.icon.extended.Years
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 服务目录中内置原生页面的跳转目标。 */
enum class NativeService {
    UndergradEas,
    AvailableClassrooms,
}

/** 服务条目的打开目标：外部单点登录网页或内置原生页面。 */
sealed interface ServiceTarget {
    data class Web(val service: CampusService) : ServiceTarget
    data class Native(val service: NativeService) : ServiceTarget
}

/** 服务页与本科教务子页上的分组，按声明顺序排列。[isUndergradEas] 的组收在本科教务子页里。 */
internal enum class ServiceGroup(val titleRes: StringResource, val isUndergradEas: Boolean) {
    Academic(Res.string.services_academic, isUndergradEas = false),
    Library(Res.string.services_library, isUndergradEas = false),
    StudentAffairs(Res.string.services_student_affairs, isUndergradEas = false),
    EasRecords(Res.string.services_eas_records, isUndergradEas = true),
    EasExamsAndGrades(Res.string.services_eas_exams_and_grades, isUndergradEas = true),
    EasSchedule(Res.string.services_eas_schedule, isUndergradEas = true),
    ;

    /** 组内的服务条目，按 [ServiceEntry] 的声明顺序排列。 */
    val entries: List<ServiceEntry> by lazy { ServiceEntry.entries.filter { it.group == this } }
}

/** 服务目录中的单个入口，按声明顺序排列。 */
internal enum class ServiceEntry(
    val titleRes: StringResource,
    val summaryRes: StringResource,
    val group: ServiceGroup,
    val target: ServiceTarget,
) {
    UndergradEas(
        titleRes = Res.string.service_undergrad_eas,
        summaryRes = Res.string.service_undergrad_eas_summary,
        group = ServiceGroup.Academic,
        target = ServiceTarget.Native(NativeService.UndergradEas),
    ),
    Library(
        titleRes = Res.string.service_library,
        summaryRes = Res.string.service_library_summary,
        group = ServiceGroup.Library,
        target = ServiceTarget.Web(CampusService.Library),
    ),
    LibraryReservation(
        titleRes = Res.string.service_library_reservation,
        summaryRes = Res.string.service_library_reservation_summary,
        group = ServiceGroup.Library,
        target = ServiceTarget.Web(CampusService.LibraryReservation),
    ),
    CampusCard(
        titleRes = Res.string.service_campus_card,
        summaryRes = Res.string.service_campus_card_summary,
        group = ServiceGroup.StudentAffairs,
        target = ServiceTarget.Web(CampusService.CampusCard),
    ),
    Mail(
        titleRes = Res.string.service_mail,
        summaryRes = Res.string.service_mail_summary,
        group = ServiceGroup.StudentAffairs,
        target = ServiceTarget.Web(CampusService.Mail),
    ),
    Leave(
        titleRes = Res.string.service_leave,
        summaryRes = Res.string.service_leave_summary,
        group = ServiceGroup.StudentAffairs,
        target = ServiceTarget.Web(CampusService.Leave),
    ),
    PresidentMailbox(
        titleRes = Res.string.service_president_mailbox,
        summaryRes = Res.string.service_president_mailbox_summary,
        group = ServiceGroup.StudentAffairs,
        target = ServiceTarget.Web(CampusService.PresidentMailbox),
    ),
    StudentStatus(
        titleRes = Res.string.service_student_status,
        summaryRes = Res.string.service_student_status_summary,
        group = ServiceGroup.EasRecords,
        target = ServiceTarget.Web(CampusService.StudentStatus),
    ),
    ProgramCompletion(
        titleRes = Res.string.service_program_completion,
        summaryRes = Res.string.service_program_completion_summary,
        group = ServiceGroup.EasRecords,
        target = ServiceTarget.Web(CampusService.ProgramCompletion),
    ),
    AcademicWarnings(
        titleRes = Res.string.service_academic_warnings,
        summaryRes = Res.string.service_academic_warnings_summary,
        group = ServiceGroup.EasRecords,
        target = ServiceTarget.Web(CampusService.AcademicWarnings),
    ),
    Exams(
        titleRes = Res.string.service_exams,
        summaryRes = Res.string.service_exams_summary,
        group = ServiceGroup.EasExamsAndGrades,
        target = ServiceTarget.Web(CampusService.Exams),
    ),
    Grades(
        titleRes = Res.string.service_grades,
        summaryRes = Res.string.service_grades_summary,
        group = ServiceGroup.EasExamsAndGrades,
        target = ServiceTarget.Web(CampusService.Grades),
    ),
    Timetable(
        titleRes = Res.string.service_timetable,
        summaryRes = Res.string.service_timetable_summary,
        group = ServiceGroup.EasSchedule,
        target = ServiceTarget.Web(CampusService.Timetable),
    ),
    CourseOfferings(
        titleRes = Res.string.service_course_offerings,
        summaryRes = Res.string.service_course_offerings_summary,
        group = ServiceGroup.EasSchedule,
        target = ServiceTarget.Web(CampusService.CourseOfferings),
    ),
    SchoolCalendar(
        titleRes = Res.string.service_school_calendar,
        summaryRes = Res.string.service_school_calendar_summary,
        group = ServiceGroup.EasSchedule,
        target = ServiceTarget.Web(CampusService.SchoolCalendar),
    ),
    AvailableClassrooms(
        titleRes = Res.string.service_available_classrooms,
        summaryRes = Res.string.service_available_classrooms_summary,
        group = ServiceGroup.EasSchedule,
        target = ServiceTarget.Native(NativeService.AvailableClassrooms),
    ),
    ClassroomTimetable(
        titleRes = Res.string.service_classroom_timetable,
        summaryRes = Res.string.service_classroom_timetable_summary,
        group = ServiceGroup.EasSchedule,
        target = ServiceTarget.Web(CampusService.ClassroomTimetable),
    ),
    ;

    fun isOpening(openingService: CampusService?): Boolean =
        openingService != null && (target as? ServiceTarget.Web)?.service == openingService
}

@Composable
internal fun ServiceGroupSection(
    group: ServiceGroup,
    openingService: CampusService?,
    onOpen: (ServiceTarget) -> Unit,
) {
    Column {
        SmallTitle(
            text = stringResource(group.titleRes),
            modifier = Modifier.padding(top = 12.dp),
        )
        Card(modifier = Modifier.padding(horizontal = CardSpacing)) {
            group.entries.forEach { entry ->
                ServiceEntryRow(
                    entry = entry,
                    isOpening = entry.isOpening(openingService),
                    onClick = { onOpen(entry.target) },
                )
            }
        }
    }
}

@Composable
internal fun ServiceEntryRow(
    entry: ServiceEntry,
    isOpening: Boolean,
    onClick: () -> Unit,
) {
    ArrowPreference(
        title = stringResource(entry.titleRes),
        summary = stringResource(entry.summaryRes),
        startAction = { ServiceIcon(entry.icon) },
        onClick = onClick,
        holdDownState = isOpening,
    )
}

@Composable
private fun ServiceIcon(imageVector: ImageVector) {
    Icon(
        imageVector = imageVector,
        contentDescription = null,
        modifier = Modifier.padding(end = 6.dp),
        tint = MiuixTheme.colorScheme.onBackground,
    )
}

private val ServiceEntry.icon: ImageVector
    @Composable get() = when (this) {
        ServiceEntry.UndergradEas -> vectorResource(Res.drawable.ic_lucide_graduation_cap)
        ServiceEntry.Library -> vectorResource(Res.drawable.ic_lucide_library_big)
        ServiceEntry.LibraryReservation -> vectorResource(Res.drawable.ic_lucide_armchair)
        ServiceEntry.CampusCard -> vectorResource(Res.drawable.ic_lucide_id_card)
        ServiceEntry.Mail -> MiuixIcons.Email
        ServiceEntry.Leave -> vectorResource(Res.drawable.ic_lucide_calendar_off)
        ServiceEntry.PresidentMailbox -> vectorResource(Res.drawable.ic_lucide_inbox)
        ServiceEntry.StudentStatus -> MiuixIcons.ContactsBook
        ServiceEntry.ProgramCompletion -> vectorResource(Res.drawable.ic_lucide_clipboard_check)
        ServiceEntry.AcademicWarnings -> vectorResource(Res.drawable.ic_lucide_triangle_alert)
        ServiceEntry.Exams -> vectorResource(Res.drawable.ic_lucide_file_pen_line)
        ServiceEntry.Grades -> vectorResource(Res.drawable.ic_lucide_award)
        ServiceEntry.Timetable -> MiuixIcons.Months
        ServiceEntry.CourseOfferings -> MiuixIcons.ListView
        ServiceEntry.SchoolCalendar -> MiuixIcons.Years
        ServiceEntry.AvailableClassrooms -> vectorResource(Res.drawable.ic_lucide_door_open)
        ServiceEntry.ClassroomTimetable -> vectorResource(Res.drawable.ic_lucide_calendar_clock)
    }

private val QueryWhitespace = Regex("\\s+")

/** 判断 [query] 按空白拆出的每个关键词是否都能在任意一个 [fields] 中忽略大小写命中。 */
internal fun matchesServiceQuery(query: String, vararg fields: String): Boolean {
    val tokens = query.trim().split(QueryWhitespace).filter(String::isNotEmpty)
    if (tokens.isEmpty()) return true
    return tokens.all { token -> fields.any { field -> field.contains(token, ignoreCase = true) } }
}
