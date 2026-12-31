package com.raul.lockin.core.domain.checkin

import com.raul.lockin.core.model.checkin.CheckIn
import java.time.LocalDate

enum class CheckInError {
    NEGATIVE_SCREEN_TIME,
    NEGATIVE_UNLOCKS,
    NEGATIVE_LEISURE,
    NOTE_TOO_LONG,
    FUTURE_DATE,
}

sealed interface CheckInValidation {
    data object Valid : CheckInValidation

    data class Invalid(val errors: List<CheckInError>) : CheckInValidation {
        init {
            require(errors.isNotEmpty()) { "Invalid must contain at least one error" }
        }
    }
}

class CheckInValidator(private val maxNoteLength: Int = 500) {

    fun validate(checkIn: CheckIn, today: LocalDate): CheckInValidation {
        val errors = buildList {
            if (checkIn.screenTimeMin < 0) add(CheckInError.NEGATIVE_SCREEN_TIME)
            if (checkIn.unlocks < 0) add(CheckInError.NEGATIVE_UNLOCKS)
            if (checkIn.leisureMin < 0) add(CheckInError.NEGATIVE_LEISURE)
            if (checkIn.note.length > maxNoteLength) add(CheckInError.NOTE_TOO_LONG)
            if (checkIn.date.isAfter(today)) add(CheckInError.FUTURE_DATE)
        }
        return if (errors.isEmpty()) CheckInValidation.Valid else CheckInValidation.Invalid(errors)
    }
}
