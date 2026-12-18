package com.goblinvpn

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    private const val FORMAT = "goblin-encrypted-backup-v1"
    private const val ITERATIONS = 210_000
    private const val MIN_ITERATIONS = 100_000
    private const val MAX_ITERATIONS = 500_000
    private const val KEY_LENGTH_BYTES = 32
    private const val SALT_LENGTH_BYTES = 16
    private const val IV_LENGTH_BYTES = 12
    private const val MAX_CIPHERTEXT_BYTES = 50 * 1024 * 1024

    fun isEncrypted(value: String): Boolean =
        runCatching {
            JsonParser.parseString(value).asJsonObject.get("format")?.asString == FORMAT
        }.getOrDefault(false)

    fun encrypt(plainText: String, password: String): String {
        require(password.length >= 8) { "Backup password must contain at least 8 characters" }
        val random = SecureRandom()
        val salt = ByteArray(SALT_LENGTH_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_LENGTH_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            deriveKey(password, salt, ITERATIONS),
            GCMParameterSpec(128, iv)
        )
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return JsonObject().apply {
            addProperty("format", FORMAT)
            addProperty("kdf", "PBKDF2WithHmacSHA256")
            addProperty("iterations", ITERATIONS)
            addProperty("salt", Base64Codec.encode(salt))
            addProperty("iv", Base64Codec.encode(iv))
            addProperty("ciphertext", Base64Codec.encode(encrypted))
        }.toString()
    }

    fun decrypt(envelope: String, password: String): String {
        val root = JsonParser.parseString(envelope).asJsonObject
        require(root.get("format")?.asString == FORMAT) { "Unsupported encrypted backup format" }
        require(root.get("kdf")?.asString == "PBKDF2WithHmacSHA256") { "Unsupported backup KDF" }
        val iterations = root.get("iterations")?.asInt ?: -1
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Invalid backup KDF parameters" }
        val salt = Base64Codec.decode(root.get("salt").asString)
            ?: throw IllegalArgumentException("Invalid backup salt")
        val iv = Base64Codec.decode(root.get("iv").asString)
            ?: throw IllegalArgumentException("Invalid backup IV")
        val ciphertext = Base64Codec.decode(root.get("ciphertext").asString)
            ?: throw IllegalArgumentException("Invalid backup ciphertext")
        require(ciphertext.size <= MAX_CIPHERTEXT_BYTES) { "Encrypted backup is too large" }
        require(salt.size == SALT_LENGTH_BYTES && iv.size == IV_LENGTH_BYTES) {
            "Invalid encrypted backup"
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            deriveKey(password, salt, iterations),
            GCMParameterSpec(128, iv)
        )
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val passwordBytes = password.toByteArray(Charsets.UTF_8)
        val block = ByteArray(salt.size + 4)
        salt.copyInto(block)
        block[block.lastIndex] = 1
        var u = byteArrayOf()
        var derived = byteArrayOf()
        return try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
            u = mac.doFinal(block)
            derived = u.copyOf(KEY_LENGTH_BYTES)
            repeat(iterations - 1) {
                val nextU = mac.doFinal(u)
                u.fill(0)
                u = nextU
                for (index in derived.indices) {
                    derived[index] = (derived[index].toInt() xor u[index].toInt()).toByte()
                }
            }
            SecretKeySpec(derived, "AES")
        } finally {
            passwordBytes.fill(0)
            u.fill(0)
            derived.fill(0)
            block.fill(0)
        }
    }
}
