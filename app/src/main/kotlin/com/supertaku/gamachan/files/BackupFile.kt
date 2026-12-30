package com.supertaku.gamachan.files

import androidx.annotation.StringRes
import com.supertaku.gamachan.R
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Why a backup file cannot be used, each with its own words. */
enum class BackupProblem(@StringRes val message: Int) {
    NOT_A_BACKUP(R.string.problem_not_a_backup),
    CUT_OFF(R.string.problem_cut_off),
    DAMAGED(R.string.problem_damaged),
    NEWER(R.string.problem_newer),
    WRONG_PASSWORD(R.string.problem_password),

    /** It opens, but the app cannot use what is in it. */
    UNSOUND(R.string.problem_unsound),
    TOO_LARGE(R.string.problem_too_large),
}

class BackupException(val problem: BackupProblem, cause: Throwable? = null) : Exception(problem.name, cause)

/**
 * The backup file around what is in it, locked with a password. Nothing but what Android has built in: a key
 * from the password with PBKDF2 and AES-256 in GCM mode.
 *
 * Bytes, in order:
 * - 8: "GAMACHAN"
 * - 1: version of this layout
 * - 4: rounds of PBKDF2
 * - 16: salt, random for every file
 * - 12: nonce, random for every file
 * - 4: how many bytes of locked data follow
 * - the locked data, ending in the 16-byte tag of GCM
 * - 32: SHA-256 of everything before it
 *
 * Numbers are big-endian. The first 45 bytes are given to GCM too, so changing one of them is noticed. The
 * SHA-256 is no protection, and needs no password. It only tells a damaged file from a wrong password, which
 * GCM alone cannot.
 */
object BackupFile {
    const val VERSION = 1

    /** Rounds for a new file. A file says how many it used, so this can go up later. */
    const val ROUNDS = 600_000

    /** Longer than any password, but not so many that a made-up file keeps the phone busy for hours. */
    private const val MOST_ROUNDS = 10_000_000

    private val MAGIC = "GAMACHAN".toByteArray(Charsets.US_ASCII)
    private const val SALT = 16
    private const val NONCE = 12
    private const val TAG = 16
    private const val HASH = 32
    private val HEADER = MAGIC.size + 1 + 4 + SALT + NONCE + 4

    fun seal(
        data: ByteArray,
        password: CharArray,
        rounds: Int = ROUNDS,
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        val salt = ByteArray(SALT).also(random::nextBytes)
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER)
            .put(MAGIC)
            .put(VERSION.toByte())
            .putInt(rounds)
            .put(salt)
            .put(nonce)
            .putInt(data.size + TAG)
            .array()
        val cipher = cipher(Cipher.ENCRYPT_MODE, password, salt, rounds, nonce)
        cipher.updateAAD(header)
        val body = header + cipher.doFinal(data)
        return body + sha256(body, body.size)
    }

    /** Everything that can be checked without the password. Throws [BackupException]. */
    fun inspect(file: ByteArray) {
        fun refuse(problem: BackupProblem): Nothing = throw BackupException(problem)

        val start = minOf(file.size, MAGIC.size)
        if (!file.copyOf(start).contentEquals(MAGIC.copyOf(start))) refuse(BackupProblem.NOT_A_BACKUP)
        if (file.size <= MAGIC.size) refuse(BackupProblem.CUT_OFF)
        val version = file[MAGIC.size].toInt()
        if (version > VERSION) refuse(BackupProblem.NEWER)
        if (version < VERSION) refuse(BackupProblem.DAMAGED)
        if (file.size < HEADER + TAG + HASH) refuse(BackupProblem.CUT_OFF)

        val length = ByteBuffer.wrap(file, HEADER - 4, 4).int
        if (length < TAG) refuse(BackupProblem.DAMAGED)
        val whole = HEADER + length.toLong() + HASH
        if (file.size < whole) refuse(BackupProblem.CUT_OFF)
        if (file.size > whole) refuse(BackupProblem.DAMAGED)

        val hash = file.copyOfRange(file.size - HASH, file.size)
        if (!MessageDigest.isEqual(hash, sha256(file, file.size - HASH))) refuse(BackupProblem.DAMAGED)
        if (ByteBuffer.wrap(file, MAGIC.size + 1, 4).int !in 1..MOST_ROUNDS) refuse(BackupProblem.DAMAGED)
    }

    /** What was sealed. Throws [BackupException] if the file or the password is not right. */
    fun open(file: ByteArray, password: CharArray): ByteArray {
        inspect(file)
        val header = ByteBuffer.wrap(file, 0, HEADER)
        header.position(MAGIC.size + 1)
        val rounds = header.int
        val salt = ByteArray(SALT).also { header.get(it) }
        val nonce = ByteArray(NONCE).also { header.get(it) }
        val cipher = cipher(Cipher.DECRYPT_MODE, password, salt, rounds, nonce)
        cipher.updateAAD(file, 0, HEADER)
        return try {
            cipher.doFinal(file, HEADER, file.size - HEADER - HASH)
        } catch (e: AEADBadTagException) {
            // The file is as it was written, so it is the password.
            throw BackupException(BackupProblem.WRONG_PASSWORD, e)
        }
    }

    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, rounds: Int, nonce: ByteArray): Cipher {
        val spec = PBEKeySpec(password, salt, rounds, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG * 8, nonce))
            }
        } finally {
            key.fill(0)
        }
    }

    private fun sha256(bytes: ByteArray, length: Int): ByteArray =
        MessageDigest.getInstance("SHA-256").apply { update(bytes, 0, length) }.digest()
}
