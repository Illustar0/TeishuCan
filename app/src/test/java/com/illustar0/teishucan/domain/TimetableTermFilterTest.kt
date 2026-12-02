package com.illustar0.teishucan.domain

import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class TimetableTermFilterTest {
    private val today = LocalDate(2026, 12, 3)

    private val allTerms = listOf(
        term(id = "50", schoolYear = "1996-1997", number = "1", startDate = LocalDate(1996, 9, 2)),
        term(id = "120", schoolYear = "2022-2023", number = "1", startDate = LocalDate(2022, 9, 5)),
        term(id = "121", schoolYear = "2022-2023", number = "2", startDate = LocalDate(2023, 2, 20)),
        term(id = "140", schoolYear = "2023-2024", number = "1", startDate = LocalDate(2023, 9, 4)),
        term(id = "141", schoolYear = "2023-2024", number = "2", startDate = LocalDate(2024, 2, 26)),
        term(id = "194", schoolYear = "2026-2027", number = "1", startDate = LocalDate(2026, 9, 7)),
        term(id = "214", schoolYear = "2026-2027", number = "2", startDate = LocalDate(2027, 2, 22)),
    )

    @Test
    fun fromEnrollmentOf_standardStudentId_dropsPreEnrollmentTermsIncludingPreviousSpring() {
        val visible = allTerms.fromEnrollmentOf(studentId = "202300140821", today = today)

        assertEquals(listOf("140", "141", "194", "214"), visible.map(TimetableTerm::id))
    }

    @Test
    fun fromEnrollmentOf_unparseableOrOutOfRangeStudentId_keepsAllTerms() {
        val invalidIds = listOf(null, "", "   ", "2023", "T20230001", "18990001", "20280001")

        for (studentId in invalidIds) {
            assertEquals(allTerms, allTerms.fromEnrollmentOf(studentId = studentId, today = today))
        }
    }

    @Test
    fun fromEnrollmentOf_whenNoTermsMatchEnrollmentYear_fallsBackToAllTerms() {
        val visible = allTerms.fromEnrollmentOf(studentId = "202700010001", today = today)

        assertEquals(allTerms, visible)
    }

    @Test
    fun fromEnrollmentOf_termWithUnparseableSchoolYear_isRetained() {
        val customTerm = term(id = "999", schoolYear = "special", number = "1", startDate = LocalDate(2025, 7, 1))
        val terms = allTerms + customTerm

        val visible = terms.fromEnrollmentOf(studentId = "202300140821", today = today)

        assertEquals(listOf("140", "141", "194", "214", "999"), visible.map(TimetableTerm::id))
    }

    private fun term(
        id: String,
        schoolYear: String,
        number: String,
        startDate: LocalDate,
    ) = TimetableTerm(
        id = id,
        schoolYear = schoolYear,
        number = number,
        startDate = startDate,
        endDate = startDate,
        weeks = emptyList(),
    )
}
