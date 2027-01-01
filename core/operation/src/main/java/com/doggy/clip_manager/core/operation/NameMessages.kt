package com.doggy.clip_manager.core.operation

import androidx.annotation.StringRes
import com.doggy.clip_manager.core.data.operation.InvalidNameReason
import com.doggy.clip_manager.core.data.operation.NameChange

@StringRes
fun nameChangeMessage(change: NameChange, @StringRes failed: Int): Int? = when (change) {
    is NameChange.Done -> null
    NameChange.AlreadyExists -> R.string.core_operation_name_taken
    NameChange.Busy -> R.string.core_operation_name_busy
    NameChange.Failed -> failed
    is NameChange.InvalidName -> when (change.reason) {
        InvalidNameReason.EMPTY -> R.string.core_operation_name_empty
        InvalidNameReason.RESERVED -> R.string.core_operation_name_reserved
        InvalidNameReason.ILLEGAL_CHARACTER -> R.string.core_operation_name_illegal_character
        InvalidNameReason.TOO_LONG -> R.string.core_operation_name_too_long
    }
}
