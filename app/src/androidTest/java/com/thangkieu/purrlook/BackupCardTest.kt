package com.thangkieu.purrlook

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.thangkieu.purrlook.data.DriveStatus
import com.thangkieu.purrlook.ui.BackupCard
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The Google Drive part of Settings: which buttons show, and that they wait while a backup runs. */
class BackupCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun buttonsFollowTheBackup() {
        var status by mutableStateOf(DriveStatus())
        val taps = mutableListOf<String>()
        compose.setContent { BackupCard(status, { taps += "save" }, { taps += "restore" }, { taps += "off" }) }

        compose.onNodeWithText("Restore").assertDoesNotExist()
        compose.onNodeWithText("Turn on").performClick()

        status = DriveStatus(on = true, lastAt = 1_790_000_000_000, note = "No connection")
        compose.onNodeWithText("No connection").assertExists()
        compose.onNodeWithText("Restore").performClick()
        compose.onNodeWithText("Turn off").performClick()

        status = status.copy(busy = "Backing up…")
        compose.onNodeWithText("Back up now").assertIsNotEnabled()
        status = status.copy(busy = null)
        compose.onNodeWithText("Back up now").assertIsEnabled()
        assertEquals(listOf("save", "restore", "off"), taps)
    }
}
