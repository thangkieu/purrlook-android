package com.thangkieu.purrlook

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.thangkieu.purrlook.data.Account
import com.thangkieu.purrlook.data.Ask
import com.thangkieu.purrlook.data.Choice
import com.thangkieu.purrlook.data.DriveStatus
import com.thangkieu.purrlook.data.Lock
import com.thangkieu.purrlook.ui.BackupActions
import com.thangkieu.purrlook.ui.BackupCard
import com.thangkieu.purrlook.ui.PasswordDialog
import com.thangkieu.purrlook.ui.ReplaceDialog
import com.thangkieu.purrlook.ui.RestoreDialog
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
        val act = BackupActions(
            save = { taps += "save" }, restore = { taps += "restore" }, password = { taps += "password" },
            auto = { taps += "auto $it" }, wifiOnly = { taps += "wifi $it" }, signOut = { taps += "out" }, delete = { taps += "delete" },
        )
        compose.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { BackupCard(status, act) } }
        fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

        compose.onNodeWithText("Restore from Google Drive").assertDoesNotExist()
        tap("Sign in with Google")

        status = DriveStatus(signedIn = true, account = Account("Mimi", "mimi@example.com"), lastAt = 1_790_000_000_000, count = 5, wifiOnly = false, waiting = true, note = "No connection")
        for (text in listOf("Mimi", "mimi@example.com", "No connection", "Waiting for Wi-Fi. The backup starts by itself.", "Keeps the latest 5 backups from each phone")) compose.onNodeWithText(text).assertExists()
        listOf("Restore from Google Drive", "Sign out", "Auto Backup", "Back up over Wi-Fi only", "Delete all backups").forEach(::tap)
        compose.onNodeWithContentDescription("Change backup password").performScrollTo().performClick()

        status = status.copy(busy = "Backing up…")
        compose.onNodeWithText("Back up to Google Drive").assertIsNotEnabled()
        compose.onNodeWithText("Delete all backups").assertIsNotEnabled()
        status = status.copy(busy = null)
        compose.onNodeWithText("Back up to Google Drive").assertIsEnabled()
        assertEquals(listOf("save", "restore", "out", "auto false", "wifi true", "delete", "password"), taps)
    }

    @Test fun anOlderBackupCanBePicked() {
        val backups = listOf(Choice("1", 1_790_000_000_000, "Pixel", here = true), Choice("2", 1_789_000_000_000, "Tablet", here = false))
        var got: Choice? = null
        compose.setContent { RestoreDialog(backups, false, { got = it }, {}, {}) }
        compose.onNodeWithText("This phone").assertExists()
        compose.onNodeWithText("Tablet").assertExists()
        compose.onAllNodes(isSelectable())[1].performClick()
        compose.onNodeWithText("Next").performClick()
        assertEquals(backups[1], got)
    }

    @Test fun anAccountWithoutBackupsCanLookForOldOnes() {
        var old = false
        compose.setContent { RestoreDialog(emptyList(), false, {}, { old = true }, {}) }
        compose.onNodeWithText("Next").assertDoesNotExist()
        compose.onNodeWithText("Look for backups from older versions").performClick()
        assertEquals(true, old)
    }

    @Test fun aRestoreShowsWhatIsInItFirst() {
        var yes = false
        compose.setContent { ReplaceDialog("Restore this backup?", 1_790_000_000_000, "2 places, 14 photos", "Tablet", "Restore", { yes = true }, {}) }
        compose.onNodeWithText("In it: 2 places, 14 photos.").assertExists()
        compose.onNodeWithText("(Tablet)", substring = true).assertExists()
        compose.onNodeWithText("Restore").performClick()
        assertEquals(true, yes)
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
