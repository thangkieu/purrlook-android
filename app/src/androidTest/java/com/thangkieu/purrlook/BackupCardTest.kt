package com.thangkieu.purrlook

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.thangkieu.purrlook.data.Ask
import com.thangkieu.purrlook.data.DriveStatus
import com.thangkieu.purrlook.data.Lock
import com.thangkieu.purrlook.ui.BackupCard
import com.thangkieu.purrlook.ui.PasswordDialog
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The Google Drive part of Settings: which buttons show, and that they wait while a backup runs. */
class BackupCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun buttonsFollowTheBackup() {
        var status by mutableStateOf(DriveStatus())
        val taps = mutableListOf<String>()
        compose.setContent { BackupCard(status, { taps += "save" }, { taps += "restore" }, { taps += "off" }, { taps += "password" }) }

        compose.onNodeWithText("Restore").assertDoesNotExist()
        compose.onNodeWithText("Turn on").performClick()

        status = DriveStatus(on = true, lastAt = 1_790_000_000_000, note = "No connection")
        compose.onNodeWithText("No connection").assertExists()
        compose.onNodeWithText("Restore").performClick()
        compose.onNodeWithText("Turn off").performClick()
        compose.onNodeWithText("Change password").performClick()

        status = status.copy(busy = "Backing up…")
        compose.onNodeWithText("Back up now").assertIsNotEnabled()
        status = status.copy(busy = null)
        compose.onNodeWithText("Back up now").assertIsEnabled()
        assertEquals(listOf("save", "restore", "off", "password"), taps)
    }

    @Test fun aNewPasswordIsTypedTwice() {
        var done: String? = null
        compose.setContent { PasswordDialog(Ask.New, { done = it }, {}) }
        compose.onNodeWithText("Password").performTextInput("mèo mun 9")
        compose.onNodeWithText("Set password").assertIsNotEnabled()
        compose.onNodeWithText("Same password again").performTextInput("mèo mun 9")
        compose.onNodeWithText("Set password").performClick()
        assertEquals("mèo mun 9", done)
    }

    /** The phone's own encryption, which isn't the one the unit tests run on. */
    @Test fun thePasswordWorksOnAPhone() {
        val lock = Lock.new("mèo mun 9")
        val shut = lock.close(byteArrayOf(1, 2, 3), "a")
        assertArrayEquals(byteArrayOf(1, 2, 3), Lock.of("mèo mun 9", lock.salt, lock.rounds).open(shut, "a"))
        // Made on a computer with the same password and salt, so a change in how phones read passwords would show.
        assertEquals("ua9NTdTzzOljwgStNTV/RALFgG8l4NYPs+G8EIfd8YM=", Lock.of("mèo", ByteArray(16), 100_000).saved().substringBefore('.'))
    }
}
