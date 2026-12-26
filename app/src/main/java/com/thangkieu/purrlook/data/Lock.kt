package com.thangkieu.purrlook.data

import com.thangkieu.purrlook.core.Backup
import kotlinx.serialization.Serializable
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** The password didn't open the backup. */
class WrongPassword : Exception()

/**
 * Locks backups with a password: PBKDF2 turns it into a key, AES-GCM locks the data with it. The password
 * itself is never kept. [salt] is random and not secret; a new one is made each time a password is set.
 */
class Lock(private val key: ByteArray, val salt: ByteArray, val rounds: Int) {
    /** Names this password's files in Drive, so files locked with an older password are told apart. */
    val tag: String = salt.take(8).joinToString("") { "%02x".format(it) }

    /** [label] is locked in too: the data opens only under the same label, so files can't be swapped around. */
    fun close(plain: ByteArray, label: String): ByteArray {
        val nonce = random(NONCE)
        // Straight into place behind the nonce, so a video isn't held in memory once more.
        val c = cipher(Cipher.ENCRYPT_MODE, nonce, label)
        val out = nonce.copyOf(NONCE + c.getOutputSize(plain.size))
        val size = c.doFinal(plain, 0, plain.size, out, NONCE)
        return if (NONCE + size == out.size) out else out.copyOf(NONCE + size)
    }

    fun open(locked: ByteArray, label: String): ByteArray {
        if (locked.size < NONCE) throw WrongPassword()
        return try {
            cipher(Cipher.DECRYPT_MODE, locked.copyOf(NONCE), label).doFinal(locked, NONCE, locked.size - NONCE)
        } catch (e: GeneralSecurityException) {
            throw WrongPassword()
        }
    }

    private fun cipher(mode: Int, nonce: ByteArray, label: String): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        updateAAD(label.encodeToByteArray())
    }

    /** For keeping on this phone, so the weekly backup doesn't ask for the password. */
    fun saved(): String = listOf(b64(key), b64(salt), rounds.toString()).joinToString(".")

    companion object {
        const val MIN_LENGTH = 8
        private const val ROUNDS = 600_000
        private const val NONCE = 12

        fun new(password: String): Lock = of(password, random(16), ROUNDS)

        /** Slow on purpose, about a second, so guessing passwords is slow too. */
        fun of(password: String, salt: ByteArray, rounds: Int): Lock {
            // A backup says how many rounds it used; a silly number would hang the phone or weaken the key.
            if (rounds !in 100_000..5_000_000 || salt.size != 16) throw BackupProblem("The backup is damaged.")
            // The same Vietnamese letter can be typed as one character or two; this makes them equal.
            val spec = PBEKeySpec(Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray(), salt, rounds, 256)
            try {
                return Lock(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, salt, rounds)
            } finally {
                spec.clearPassword()
            }
        }

        fun restore(saved: String?): Lock? = runCatching {
            val (k, s, r) = saved!!.split(".")
            Lock(unb64(k), unb64(s), r.toInt())
        }.getOrNull()

        private fun random(n: Int) = ByteArray(n).also { SecureRandom().nextBytes(it) }
        internal fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
        internal fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s)
    }
}

/**
 * The backup as it lies in Google Drive. Only which install made it, when, and how to turn the password
 * into the key can be read without the password.
 */
@Serializable
data class Sealed(
    val format: Int = FORMAT,
    val install: String,
    val madeAt: Long,
    val salt: String,
    val rounds: Int,
    val data: String,
) {
    private val label get() = "$format|$install|$madeAt"

    /** The lock [password] makes for this backup. It may still be the wrong password: [open] tells. */
    fun lockFor(password: String): Lock =
        Lock.of(password, runCatching { Lock.unb64(salt) }.getOrElse { throw BackupProblem("The backup is damaged.") }, rounds)

    fun fits(lock: Lock?) = lock != null && Lock.b64(lock.salt) == salt && lock.rounds == rounds

    fun open(lock: Lock): Backup {
        val bytes = runCatching { Lock.unb64(data) }.getOrElse { throw BackupProblem("The backup is damaged.") }
        return BackupJson.read(lock.open(bytes, label).decodeToString())
    }

    companion object {
        const val FORMAT = 1

        fun of(backup: Backup, lock: Lock): Sealed {
            val bare = Sealed(install = backup.install, madeAt = backup.madeAt, salt = Lock.b64(lock.salt), rounds = lock.rounds, data = "")
            return bare.copy(data = Lock.b64(lock.close(BackupJson.write(backup), bare.label)))
        }
    }
}
