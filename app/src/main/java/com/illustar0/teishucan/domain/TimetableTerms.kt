package com.illustar0.teishucan.domain

import kotlinx.datetime.LocalDate

private const val MinStudentIdLength = 8
private const val YearPrefixLength = 4
private const val MinEnrollmentYear = 1990

/**
 * 从 [studentId] 前四位推断入学年份，只保留入学学年及之后的学期。
 *
 * 无法推断出合理年份，或过滤后没有剩余学期时原样返回，避免隐藏全部课表。
 */
fun List<TimetableTerm>.fromEnrollmentOf(studentId: String?, today: LocalDate): List<TimetableTerm> {
    val enrollmentYear = enrollmentYearOf(studentId, maxYear = today.year + 1) ?: return this
    val filtered = filter { term ->
        val termStartYear = term.schoolYearStartYear()
        termStartYear == null || termStartYear >= enrollmentYear
    }
    return filtered.ifEmpty { this }
}

private fun enrollmentYearOf(studentId: String?, maxYear: Int): Int? {
    val normalized = studentId?.trim() ?: return null
    if (normalized.length < MinStudentIdLength || !normalized.all(Char::isAsciiDigit)) return null
    val year = normalized.take(YearPrefixLength).toInt()
    return year.takeIf { it in MinEnrollmentYear..maxYear }
}

private fun TimetableTerm.schoolYearStartYear(): Int? {
    val startYearText = schoolYear.substringBefore('-').trim()
    if (startYearText.length != YearPrefixLength || !startYearText.all(Char::isAsciiDigit)) return null
    return startYearText.toInt()
}
