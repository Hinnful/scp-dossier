package app.scpdossier.data

import org.json.JSONException
import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    private val full = StateRow("scp-173", true, 5, """{"y":0.5}""", true, "Скульптура", 7, 50, null, 9)

    @Test fun fileKeepsEverything() = assertEquals(listOf(full), Backup.read(Backup.write(listOf(full, StateRow("empty")))))

    @Test fun downloadsStayOut() = assertNull(Backup.read(Backup.write(listOf(full.copy(downloadedAt = 3)))).single().downloadedAt)

    @Test fun mergeLosesNothing() {
        val here = StateRow("scp-173", false, null, """{"y":0.9}""", false, null, 20, 90, 4, 20)
        val m = Backup.merge(here, full)
        assertTrue(m.read); assertEquals(5L, m.bookmarkedAt); assertEquals(90, m.percent); assertEquals(4L, m.downloadedAt); assertEquals(20L, m.seenAt)
        assertEquals(50, Backup.merge(here.copy(seenAt = 1), full).percent)
        assertEquals(full, Backup.merge(null, full))
    }

    @Test fun otherFilesAreRefused() {
        for (s in listOf("", "[]", "{}", """{"kind":"x","articles":[]}""")) assertThrows(JSONException::class.java) { Backup.read(s) }
    }
}
