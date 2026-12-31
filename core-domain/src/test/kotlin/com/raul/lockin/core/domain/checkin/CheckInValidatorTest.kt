package com.raul.lockin.core.domain.checkin

import com.google.common.truth.Truth.assertThat
import com.raul.lockin.core.model.checkin.CheckIn
import java.time.LocalDate
import org.junit.Test

class CheckInValidatorTest {

    private val validator = CheckInValidator(maxNoteLength = 10)
    private val today = LocalDate.of(2026, 11, 14)

    @Test
    fun `valid check-in passes`() {
        assertThat(validator.validate(valid(), today)).isEqualTo(CheckInValidation.Valid)
    }

    @Test
    fun `all negative fields are reported together`() {
        val result = validator.validate(
            valid(screenTimeMin = -1, unlocks = -2, leisureMin = -3),
            today,
        ) as CheckInValidation.Invalid

        assertThat(result.errors).containsExactly(
            CheckInError.NEGATIVE_SCREEN_TIME,
            CheckInError.NEGATIVE_UNLOCKS,
            CheckInError.NEGATIVE_LEISURE,
        ).inOrder()
    }

    @Test
    fun `a note exactly at the maximum length is accepted`() {
        assertThat(validator.validate(valid(note = "1234567890"), today)).isEqualTo(CheckInValidation.Valid)
    }

    @Test
    fun `long notes are rejected`() {
        val result = validator.validate(valid(note = "12345678901"), today) as CheckInValidation.Invalid
        assertThat(result.errors).containsExactly(CheckInError.NOTE_TOO_LONG)
    }

    @Test
    fun `future dates are rejected`() {
        val result = validator.validate(valid(date = today.plusDays(1)), today) as CheckInValidation.Invalid
        assertThat(result.errors).containsExactly(CheckInError.FUTURE_DATE)
    }

    @Test
    fun `past dates are allowed`() {
        assertThat(validator.validate(valid(date = today.minusDays(2)), today)).isEqualTo(CheckInValidation.Valid)
    }

    @Test
    fun `zero values are valid`() {
        assertThat(
            validator.validate(valid(screenTimeMin = 0, unlocks = 0, leisureMin = 0), today),
        ).isEqualTo(CheckInValidation.Valid)
    }

    private fun valid(
        date: LocalDate = today,
        screenTimeMin: Int = 10,
        unlocks: Int = 2,
        leisureMin: Int = 3,
        note: String = "ok",
    ): CheckIn = CheckIn(
        date = date,
        screenTimeMin = screenTimeMin,
        unlocks = unlocks,
        leisureMin = leisureMin,
        firstHourClean = true,
        nightClean = false,
        screenFreeBlock = true,
        note = note,
    )
}
