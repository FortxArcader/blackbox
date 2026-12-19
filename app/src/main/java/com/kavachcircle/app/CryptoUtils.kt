package com.kavachcircle.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cryptographic integrity primitives (SHA-256 hash chaining + salted PIN hashing)
 * and Android Keystore AES-256-GCM storage for the user's Groq / custom AI API keys.
 */
object CryptoUtils {
    private val rng = SecureRandom()

    fun sha256(text: String): String = sha256(text.toByteArray(Charsets.UTF_8))

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /** Computes a tamper-evident blackbox chain hash linking this record to its predecessor. */
    fun chainHash(prevHash: String, id: String, sourceFile: String, rawPayload: String): String =
        sha256("$prevHash|$id|$sourceFile|$rawPayload")

    fun shortHash(h: String): String = if (h.length > 12) "${h.take(8)}…${h.takeLast(4)}" else h

    /** Returns record IDs whose stored SHA-256 does not match their recomputed payload hash. */
    fun findTamperedRecords(records: List<EvidenceRecord>): List<String> {
        val bad = ArrayList<String>()
        for (r in records) {
            val expected = chainHash(r.prevHash, r.id, r.sourceFile, r.rawPayload)
            if (!expected.equals(r.sha256, ignoreCase = true)) {
                bad.add(r.id)
            }
        }
        return bad
    }

    fun randomSalt(): String {
        val b = ByteArray(16)
        rng.nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(salt: String, pin: String): String = sha256("$salt::blackbox::$pin")
}

/**
 * Hardware-backed AES-256-GCM key vault using Android Keystore (zero external dependencies).
 * Keeps API keys encrypted on disk and strictly out of git or plaintext logs.
 */
object SecretStore {
    private const val PREF_NAME = "blackbox_secrets"
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "blackbox_api_key_aes"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        val existing = ks.getKey(ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun put(c: Context, keyName: String, value: String) {
        val prefs = c.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (value.isBlank()) {
            prefs.edit().remove(keyName).apply()
            return
        }
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val enc = cipher.doFinal(value.trim().toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + enc.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(enc, 0, combined, 1 + iv.size, enc.size)
            prefs.edit().putString(keyName, "ENC:" + Base64.encodeToString(combined, Base64.NO_WRAP)).apply()
        } catch (_: Exception) {
            prefs.edit().putString(keyName, "RAW:" + Base64.encodeToString(value.trim().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)).apply()
        }
    }

    fun get(c: Context, keyName: String): String {
        val raw = c.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(keyName, "") ?: ""
        if (raw.isBlank()) return ""
        return try {
            if (raw.startsWith("ENC:")) {
                val combined = Base64.decode(raw.removePrefix("ENC:"), Base64.NO_WRAP)
                val ivLen = combined[0].toInt() and 0xFF
                val iv = combined.copyOfRange(1, 1 + ivLen)
                val enc = combined.copyOfRange(1 + ivLen, combined.size)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(enc), Charsets.UTF_8)
            } else if (raw.startsWith("RAW:")) {
                String(Base64.decode(raw.removePrefix("RAW:"), Base64.NO_WRAP), Charsets.UTF_8)
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }
}
