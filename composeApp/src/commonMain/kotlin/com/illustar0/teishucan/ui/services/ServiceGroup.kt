package com.illustar0.teishucan.ui.services

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import com.illustar0.teishucan.resources.ic_lucide_landmark
import com.illustar0.teishucan.resources.ic_lucide_library_big
import com.illustar0.teishucan.resources.ic_lucide_triangle_alert
import com.illustar0.teishucan.resources.ic_lucide_volleyball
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
import com.illustar0.teishucan.resources.service_digital_logistics
import com.illustar0.teishucan.resources.service_digital_logistics_summary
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
import com.illustar0.teishucan.resources.service_online_service_hall
import com.illustar0.teishucan.resources.service_online_service_hall_summary
import com.illustar0.teishucan.resources.service_president_mailbox
import com.illustar0.teishucan.resources.service_president_mailbox_summary
import com.illustar0.teishucan.resources.service_program_completion
import com.illustar0.teishucan.resources.service_program_completion_summary
import com.illustar0.teishucan.resources.service_school_calendar
import com.illustar0.teishucan.resources.service_school_calendar_summary
import com.illustar0.teishucan.resources.service_sports_venue_reservation
import com.illustar0.teishucan.resources.service_sports_venue_reservation_summary
import com.illustar0.teishucan.resources.service_student_status
import com.illustar0.teishucan.resources.service_student_status_summary
import com.illustar0.teishucan.resources.service_timetable
import com.illustar0.teishucan.resources.service_timetable_summary
import com.illustar0.teishucan.resources.service_undergrad_eas
import com.illustar0.teishucan.resources.service_undergrad_eas_summary
import com.illustar0.teishucan.resources.services_academic
import com.illustar0.teishucan.resources.services_campus_life
import com.illustar0.teishucan.resources.services_eas_exams_and_grades
import com.illustar0.teishucan.resources.services_eas_records
import com.illustar0.teishucan.resources.services_eas_schedule
import com.illustar0.teishucan.resources.services_library
import com.illustar0.teishucan.resources.services_student_affairs
import com.illustar0.teishucan.ui.theme.CardSpacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ContactsBook
import top.yukonga.miuix.kmp.icon.symbol.Email
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Maintenance
import top.yukonga.miuix.kmp.icon.symbol.Months
import top.yukonga.miuix.kmp.icon.symbol.Years
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class NativeService {
    UndergradEas,
    AvailableClassrooms,
}

sealed interface ServiceTarget {
    data class Web(val service: CampusService) : ServiceTarget
    data class Native(val service: NativeService) : ServiceTarget
}

internal enum class ServiceGroup(val titleRes: StringResource, val isUndergradEas: Boolean) {
    Academic(Res.string.services_academic, isUndergradEas = false),
    Library(Res.string.services_library, isUndergradEas = false),
    StudentAffairs(Res.string.services_student_affairs, isUndergradEas = false),
    CampusLife(Res.string.services_campus_life, isUndergradEas = false),
    EasRecords(Res.string.services_eas_records, isUndergradEas = true),
    EasExamsAndGrades(Res.string.services_eas_exams_and_grades, isUndergradEas = true),
    EasSchedule(Res.string.services_eas_schedule, isUndergradEas = true),
    ;

    val entries: List<ServiceEntry> by lazy { ServiceEntry.entries.filter { it.group == this } }
}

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
    OnlineServiceHall(
        titleRes = Res.string.service_online_service_hall,
        summaryRes = Res.string.service_online_service_hall_summary,
        group = ServiceGroup.StudentAffairs,
        target = ServiceTarget.Web(CampusService.OnlineServiceHall),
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
    CampusCard(
        titleRes = Res.string.service_campus_card,
        summaryRes = Res.string.service_campus_card_summary,
        group = ServiceGroup.CampusLife,
        target = ServiceTarget.Web(CampusService.CampusCard),
    ),
    Mail(
        titleRes = Res.string.service_mail,
        summaryRes = Res.string.service_mail_summary,
        group = ServiceGroup.CampusLife,
        target = ServiceTarget.Web(CampusService.Mail),
    ),
    SportsVenueReservation(
        titleRes = Res.string.service_sports_venue_reservation,
        summaryRes = Res.string.service_sports_venue_reservation_summary,
        group = ServiceGroup.CampusLife,
        target = ServiceTarget.Web(CampusService.SportsVenueReservation),
    ),
    DigitalLogistics(
        titleRes = Res.string.service_digital_logistics,
        summaryRes = Res.string.service_digital_logistics_summary,
        group = ServiceGroup.CampusLife,
        target = ServiceTarget.Web(CampusService.DigitalLogistics),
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
            modifier = Modifier
                .padding(top = 12.dp)
                .semantics { heading() },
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
private fun ServiceIcon(painter: Painter) {
    Icon(
        painter = painter,
        contentDescription = null,
        modifier = Modifier.padding(end = 6.dp),
        tint = MiuixTheme.colorScheme.onBackground,
    )
}

private val ServiceEntry.icon: Painter
    @Composable get() = when (this) {
        ServiceEntry.UndergradEas -> painterResource(Res.drawable.ic_lucide_graduation_cap)
        ServiceEntry.Library -> painterResource(Res.drawable.ic_lucide_library_big)
        ServiceEntry.LibraryReservation -> painterResource(Res.drawable.ic_lucide_armchair)
        ServiceEntry.OnlineServiceHall -> painterResource(Res.drawable.ic_lucide_landmark)
        ServiceEntry.Leave -> painterResource(Res.drawable.ic_lucide_calendar_off)
        ServiceEntry.PresidentMailbox -> painterResource(Res.drawable.ic_lucide_inbox)
        ServiceEntry.CampusCard -> painterResource(Res.drawable.ic_lucide_id_card)
        ServiceEntry.Mail -> rememberSymbolPainter(MiuixIcons.Symbol.Email)
        ServiceEntry.SportsVenueReservation -> painterResource(Res.drawable.ic_lucide_volleyball)
        ServiceEntry.DigitalLogistics -> rememberSymbolPainter(MiuixIcons.Symbol.Maintenance)
        ServiceEntry.StudentStatus -> rememberSymbolPainter(MiuixIcons.Symbol.ContactsBook)
        ServiceEntry.ProgramCompletion -> painterResource(Res.drawable.ic_lucide_clipboard_check)
        ServiceEntry.AcademicWarnings -> painterResource(Res.drawable.ic_lucide_triangle_alert)
        ServiceEntry.Exams -> painterResource(Res.drawable.ic_lucide_file_pen_line)
        ServiceEntry.Grades -> painterResource(Res.drawable.ic_lucide_award)
        ServiceEntry.Timetable -> rememberSymbolPainter(MiuixIcons.Symbol.Months)
        ServiceEntry.CourseOfferings -> rememberSymbolPainter(MiuixIcons.Symbol.ListView)
        ServiceEntry.SchoolCalendar -> rememberSymbolPainter(MiuixIcons.Symbol.Years)
        ServiceEntry.AvailableClassrooms -> painterResource(Res.drawable.ic_lucide_door_open)
        ServiceEntry.ClassroomTimetable -> painterResource(Res.drawable.ic_lucide_calendar_clock)
    }

private val QueryWhitespace = Regex("\\s+")

internal fun matchesServiceQuery(query: String, vararg fields: String): Boolean {
    val tokens = query.trim().split(QueryWhitespace).filter(String::isNotEmpty)
    if (tokens.isEmpty()) return true
    return tokens.all { token -> fields.any { field -> field.contains(token, ignoreCase = true) } }
}
