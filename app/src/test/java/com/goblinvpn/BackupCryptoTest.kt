package com.goblinvpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException

class BackupCryptoTest {
    @Test
    fun encryptsAndAuthenticatesBackupContents() {
        val contents = """{"profiles":[{"rawUri":"vless://private-profile"}]}"""

        val encrypted = BackupCrypto.encrypt(contents, "correct horse battery")

        assertTrue(BackupCrypto.isEncrypted(encrypted))
        assertFalse(encrypted.contains("private-profile"))
        assertEquals(contents, BackupCrypto.decrypt(encrypted, "correct horse battery"))
        try {
            BackupCrypto.decrypt(encrypted, "incorrect password")
            throw AssertionError("Wrong password must not decrypt the backup")
        } catch (_: AEADBadTagException) {
            // Expected: GCM authentication rejects the wrong password.
        }
    }

    @Test
    fun rejectsWeakExportPasswords() {
        try {
            BackupCrypto.encrypt("{}", "short")
            throw AssertionError("Short password must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected input validation.
        }
    }
}
