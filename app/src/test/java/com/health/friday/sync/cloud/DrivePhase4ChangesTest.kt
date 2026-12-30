package com.health.friday.sync.cloud

import com.health.friday.shared.sync.cloud.SyncCursor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DrivePhase4ChangesTest {

    @Test
    fun testSyncCursorPageToken() {
        val cursor = SyncCursor(drivePageToken = "token_123", lastSuccessfulSyncAtMs = 1000L)
        assertEquals("token_123", cursor.drivePageToken)
        assertEquals(1000L, cursor.lastSuccessfulSyncAtMs)

        val updated = cursor.copy(drivePageToken = "token_456")
        assertEquals("token_456", updated.drivePageToken)
    }

    @Test
    fun testDriveHttpException410Detection() {
        val ex = DriveHttpException(410, "Page token expired", "pageTokenExpired")
        assertEquals(410, ex.statusCode)
        assertEquals("pageTokenExpired", ex.reason)
    }

    @Test
    fun canonicalVaultSelection_prefersFridayAppAndOldestCreationTime() {
        val client = DriveVaultClient()
        val chosen = client.selectCanonicalVaultFolder(
            listOf(
                DriveVaultFile(id = "f-newer", name = "FRIDAY_Vault", createdTime = "2026-12-02T10:00:00Z", fridayApp = "FRIDAY"),
                DriveVaultFile(id = "f-unmarked", name = "FRIDAY_Vault", createdTime = "2026-12-01T08:00:00Z", fridayApp = null),
                DriveVaultFile(id = "f-oldest-friday", name = "FRIDAY_Vault", createdTime = "2026-12-01T12:00:00Z", fridayApp = "FRIDAY")
            )
        )
        assertEquals("f-oldest-friday", chosen?.id)
    }

    @Test
    fun driveFilePageParser_readsCreatedTimeAndFridayAppProperty() {
        val page = DriveFilePageParser.parse(
            """{
              "files": [
                {
                  "id": "folder-1",
                  "name": "FRIDAY_Vault",
                  "createdTime": "2026-12-01T09:00:00Z",
                  "appProperties": {"fridayApp": "FRIDAY"}
                }
              ]
            }"""
        )
        assertEquals(1, page.files.size)
        assertEquals("2026-12-01T09:00:00Z", page.files[0].createdTime)
        assertEquals("FRIDAY", page.files[0].fridayApp)
    }
}
