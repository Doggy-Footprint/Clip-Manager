package com.doggy.clip_manager.core.operation

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.doggy.clip_manager.core.data.operation.InvalidNameReason
import com.doggy.clip_manager.core.data.operation.NameChange
import com.doggy.clip_manager.core.data.operation.REFUSED_NAME_SYMBOLS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NameMessagesTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun illegalCharacterMessage_listsEverySymbolTheRepositoryRefusesAndNoOther() {
        val id = nameChangeMessage(NameChange.InvalidName(InvalidNameReason.ILLEGAL_CHARACTER), R.string.core_operation_name_taken)

        val message = context.getString(checkNotNull(id))

        assertEquals(REFUSED_NAME_SYMBOLS.toSet(), message.filter { it in ' '..'~' && !it.isLetterOrDigit() && it != ' ' }.toSet())
        assertTrue(message, "제어 문자" in message)
    }
}
