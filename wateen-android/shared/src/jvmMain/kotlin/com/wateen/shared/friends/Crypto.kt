package com.wateen.shared.friends

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal actual object Crypto {
    actual fun random(size: Int) = ByteArray(size).also(SecureRandom()::nextBytes)
    actual fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)
    actual fun hmac(key: ByteArray, b: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(b)
    actual fun pbkdf2(word: String, salt: ByteArray, rounds: Int, size: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(word.toCharArray(), salt, rounds, size * 8)).encoded

    private fun aes(mode: Int, key: ByteArray, nonce: ByteArray, label: ByteArray) =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce)); updateAAD(label) }
    actual fun seal(key: ByteArray, plain: ByteArray, label: ByteArray) = random(12).let { n -> n + aes(Cipher.ENCRYPT_MODE, key, n, label).doFinal(plain) }
    actual fun open(key: ByteArray, sealed: ByteArray, label: ByteArray): ByteArray {
        require(sealed.size >= 28)
        return aes(Cipher.DECRYPT_MODE, key, sealed.copyOf(12), label).doFinal(sealed, 12, sealed.size - 12)
    }

    private val curve: ECParameterSpec by lazy { AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }.getParameterSpec(ECParameterSpec::class.java) }
    private fun BigInteger.bytes32(): ByteArray = toByteArray().let { b -> if (b.size >= 32) b.copyOfRange(b.size - 32, b.size) else ByteArray(32 - b.size) + b }

    actual fun newKey(): Pair<ByteArray, ByteArray> {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val w = (pair.public as ECPublicKey).w
        return (pair.private as ECPrivateKey).s.bytes32() to byteArrayOf(4) + w.affineX.bytes32() + w.affineY.bytes32()
    }

    actual fun agree(mine: ByteArray, theirs: ByteArray): ByteArray {
        require(theirs.size == 65 && theirs[0] == 4.toByte())
        val x = BigInteger(1, theirs.copyOfRange(1, 33)); val y = BigInteger(1, theirs.copyOfRange(33, 65))
        // Not every phone checks this itself: y² = x³ + ax + b.
        val p = (curve.curve.field as ECFieldFp).p
        require(x < p && y < p && y.pow(2).subtract(x.pow(3).add(curve.curve.a.multiply(x)).add(curve.curve.b)).mod(p).signum() == 0)
        val factory = KeyFactory.getInstance("EC")
        return KeyAgreement.getInstance("ECDH").apply {
            init(factory.generatePrivate(ECPrivateKeySpec(BigInteger(1, mine), curve)))
            doPhase(factory.generatePublic(ECPublicKeySpec(ECPoint(x, y), curve)), true)
        }.generateSecret()
    }
}
