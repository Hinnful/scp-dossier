package app.scpdossier

import org.junit.Assert.*
import org.junit.Test

class UpdaterTest {
    @Test fun versions() {
        assertTrue(isNewer("1.1", "1.0")); assertTrue(isNewer("1.10", "1.9")); assertTrue(isNewer("1.0.1", "1.0")); assertTrue(isNewer("2.0", "1.9"))
        assertFalse(isNewer("1.0", "1.0")); assertFalse(isNewer("1.0", "1.0.0")); assertFalse(isNewer("1.0", "1.1"))
    }
    @Test fun release() {
        fun json(assets: String) = """{"tag_name":"v1.1","assets":[$assets]}"""
        val apk = """{"name":"scp-dossier-1.1.apk","size":5,"digest":"sha256:ab","browser_download_url":"https://x/a.apk"}"""
        assertEquals(Release("1.1", "https://x/a.apk", 5, "ab"), parseRelease(json("""{"name":"notes.txt"},$apk""")))
        assertNull(parseRelease(json("")))
        assertNull(parseRelease(json(apk.replace("sha256:ab", ""))))
    }
}
