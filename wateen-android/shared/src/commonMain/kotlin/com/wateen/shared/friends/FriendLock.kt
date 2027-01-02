package com.wateen.shared.friends

import kotlin.io.encoding.Base64
import kotlinx.serialization.Serializable

// Port of FriendLock.swift, which says how Friends locks things. The tests of both hold the same examples.

/** The phone's own libraries for the standard parts. */
internal expect object Crypto {
    fun random(size: Int): ByteArray
    fun sha256(b: ByteArray): ByteArray
    fun hmac(key: ByteArray, b: ByteArray): ByteArray
    fun pbkdf2(word: String, salt: ByteArray, rounds: Int, size: Int): ByteArray
    /** AES-256-GCM: nonce, locked bytes, tag. */
    fun seal(key: ByteArray, plain: ByteArray, label: ByteArray): ByteArray
    /** Throws when it can't be opened. */
    fun open(key: ByteArray, sealed: ByteArray, label: ByteArray): ByteArray
    /** A new P-256 key: its 32 bytes, and the public point as 65. */
    fun newKey(): Pair<ByteArray, ByteArray>
    /** ECDH. Throws when [theirs] isn't a point on the curve. */
    fun agree(mine: ByteArray, theirs: ByteArray): ByteArray
}

class FriendLockException : Exception("This can't be opened")

/** The code two people pass between them: shown as "K7RM 4XPD". */
data class FriendCode(val text: String) {
    val shown get() = text.take(4) + " " + text.drop(4)
    /** What the QR code holds. */
    val scanned get() = LINK + text

    /** Slow on purpose (about a third of a second): call it off the main thread. */
    fun opened(): Pair<String, ByteArray> {
        val root = Crypto.pbkdf2(text, "wateen-friends-invite-1".encodeToByteArray(), 200_000, 32)
        return FriendLock.derive(root, "lookup", 16).toHexString() to FriendLock.derive(root, "key", 32)
    }

    companion object {
        internal const val LETTERS = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        private const val LINK = "wateen://friend/"
        fun new() = FriendCode(Crypto.random(8).map { LETTERS[it.toInt() and 31] }.joinToString(""))

        /** From what was typed, pasted or scanned. O, I and L are read as 0, 1 and 1; null if it isn't a code. */
        fun of(typed: String): FriendCode? {
            var s = typed.trim()
            if (s.startsWith(LINK, ignoreCase = true)) s = s.drop(LINK.length)
            val out = StringBuilder()
            for (c in s.uppercase()) when (c) {
                ' ', '-', '\u00A0' -> {}
                'O' -> out.append('0')
                'I', 'L' -> out.append('1')
                else -> out.append((c.digitToIntOrNull()?.let { '0' + it } ?: c).also { if (it !in LETTERS) return null })
            }
            return if (out.length == 8) FriendCode(out.toString()) else null
        }
    }
}

/** This phone's own keys. Made once, kept sealed on the phone, never sent. [secret] proves to the server who is asking; the id is its SHA-256. */
@Serializable
data class FriendIdentity(val secret: String, internal val scalar: String, val publicKey: String) {
    val id get() = Crypto.sha256(secret.encodeToByteArray()).toHexString()

    /** The secret shared with a friend. */
    private fun shared(theirs: String): ByteArray = try { Crypto.agree(Base64.decode(scalar), Base64.decode(theirs)) } catch (e: Exception) { throw FriendLockException() }
    internal fun lock(plain: ByteArray, to: String, theirs: String) = FriendLock.seal(plain, FriendLock.derive(shared(theirs), "$id|$to", 32), "box|$id|$to")
    internal fun open(box: String, from: String, theirs: String) = FriendLock.open(box, FriendLock.derive(shared(theirs), "$from|$id", 32), "box|$from|$id")

    override fun toString() = "FriendIdentity"

    companion object {
        fun new(): FriendIdentity {
            val (mine, public) = Crypto.newKey()
            return FriendIdentity(Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(Crypto.random(32)), Base64.encode(mine), Base64.encode(public))
        }
    }
}

internal object FriendLock {
    /** HKDF-SHA256. */
    fun derive(root: ByteArray, use: String, size: Int): ByteArray {
        val key = Crypto.hmac("wateen-friends-1".encodeToByteArray(), root)
        var out = ByteArray(0); var last = ByteArray(0); var n = 1
        while (out.size < size) { last = Crypto.hmac(key, last + use.encodeToByteArray() + n.toByte()); out += last; n++ }
        return out.copyOf(size)
    }
    fun seal(plain: ByteArray, key: ByteArray, label: String) = Base64.encode(Crypto.seal(key, plain, label.encodeToByteArray()))
    fun open(box: String, key: ByteArray, label: String): ByteArray = try { Crypto.open(key, Base64.decode(box), label.encodeToByteArray()) } catch (e: Exception) { throw FriendLockException() }
}
