package com.still.theme

import com.still.theme.platform.SemVer
import com.still.theme.platform.UpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {

    @Test
    fun parsesAndOrdersSemVerCorrectly() {
        val v010 = SemVer.parse("v0.1.0")!!
        val v020 = SemVer.parse("0.2.0")!!
        val v100Beta = SemVer.parse("v1.0.0-beta.1")!!
        val v100 = SemVer.parse("v1.0.0")!!

        assertTrue(v010 < v020)
        assertTrue(v020 < v100Beta)
        assertTrue(v100Beta < v100)
        assertNull(SemVer.parse("invalid-tag"))
    }

    @Test
    fun parsesSha256FromChecksumsFile() {
        val hash = "a".repeat(64)
        val txt = "$hash  still-v0.2.0.apk\n"
        assertEquals(hash, UpdateManager.parseSha256FromChecksums(txt, "still-v0.2.0.apk"))
        assertNull(UpdateManager.parseSha256FromChecksums(txt, "other.apk"))
    }
}
