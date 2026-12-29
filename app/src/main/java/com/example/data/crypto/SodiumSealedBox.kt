package com.example.data.crypto

import android.util.Base64
import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.engines.Salsa20Engine
import org.bouncycastle.crypto.engines.XSalsa20Engine
import org.bouncycastle.crypto.macs.Poly1305
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.ParametersWithIV
import org.bouncycastle.math.ec.rfc7748.X25519
import java.security.SecureRandom

/**
 * Pure Kotlin implementation of libsodium's crypto_box_seal using BouncyCastle
 * primitives (X25519 + Blake2b-192 + HSalsa20 + XSalsa20-Poly1305).
 * Produces sealed boxes accepted verbatim by the GitHub Actions Secrets API
 * across all Android ABIs without JNI native libraries.
 */
object SodiumSealedBox {
    private const val PUBLIC_KEY_BYTES = 32
    private const val NONCE_BYTES = 24
    private const val MAC_BYTES = 16
    private val SIGMA = "expand 32-byte k".toByteArray(Charsets.US_ASCII)

    fun encryptForGitHubSecret(secretValue: String, publicKeyBase64: String): String {
        val recipientPublic = Base64.decode(publicKeyBase64.trim(), Base64.DEFAULT)
        require(recipientPublic.size == PUBLIC_KEY_BYTES) {
            "Invalid GitHub public key length: ${recipientPublic.size}"
        }
        val sealed = seal(secretValue.toByteArray(Charsets.UTF_8), recipientPublic)
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    fun seal(message: ByteArray, recipientPublicKey: ByteArray): ByteArray {
        val rng = SecureRandom()
        val ephemeralPrivate = ByteArray(32)
        val ephemeralPublic = ByteArray(32)
        rng.nextBytes(ephemeralPrivate)
        X25519.generatePublicKey(ephemeralPrivate, 0, ephemeralPublic, 0)

        // nonce = BLAKE2b-24(ephemeralPublic || recipientPublicKey)
        val nonce = ByteArray(NONCE_BYTES)
        val blake = Blake2bDigest(NONCE_BYTES * 8)
        blake.update(ephemeralPublic, 0, ephemeralPublic.size)
        blake.update(recipientPublicKey, 0, recipientPublicKey.size)
        blake.doFinal(nonce, 0)

        // sharedSecret = X25519(ephemeralPrivate, recipientPublicKey)
        val sharedSecret = ByteArray(32)
        X25519.scalarMult(ephemeralPrivate, 0, recipientPublicKey, 0, sharedSecret, 0)

        // subKey = HSalsa20(0^16, sharedSecret, sigma)
        val subKey = hsalsa20(ByteArray(16), sharedSecret)

        // XSalsa20 encrypt (first 32 keystream bytes form the Poly1305 one-time key)
        val cipher = XSalsa20Engine()
        cipher.init(true, ParametersWithIV(KeyParameter(subKey), nonce))

        val paddedInput = ByteArray(32 + message.size)
        System.arraycopy(message, 0, paddedInput, 32, message.size)
        val paddedOutput = ByteArray(paddedInput.size)
        cipher.processBytes(paddedInput, 0, paddedInput.size, paddedOutput, 0)

        val polyKey = paddedOutput.copyOfRange(0, 32)
        val cipherText = paddedOutput.copyOfRange(32, paddedOutput.size)

        // mac = Poly1305(cipherText, polyKey)
        val mac = ByteArray(MAC_BYTES)
        val poly = Poly1305()
        poly.init(KeyParameter(polyKey))
        poly.update(cipherText, 0, cipherText.size)
        poly.doFinal(mac, 0)

        // sealed = ephemeralPublic (32) || mac (16) || cipherText
        val out = ByteArray(PUBLIC_KEY_BYTES + MAC_BYTES + cipherText.size)
        System.arraycopy(ephemeralPublic, 0, out, 0, PUBLIC_KEY_BYTES)
        System.arraycopy(mac, 0, out, PUBLIC_KEY_BYTES, MAC_BYTES)
        System.arraycopy(cipherText, 0, out, PUBLIC_KEY_BYTES + MAC_BYTES, cipherText.size)
        return out
    }

    private fun hsalsa20(input16: ByteArray, key32: ByteArray): ByteArray {
        val state = IntArray(16)
        state[0] = leInt(SIGMA, 0)
        state[1] = leInt(key32, 0)
        state[2] = leInt(key32, 4)
        state[3] = leInt(key32, 8)
        state[4] = leInt(key32, 12)
        state[5] = leInt(SIGMA, 4)
        state[6] = leInt(input16, 0)
        state[7] = leInt(input16, 4)
        state[8] = leInt(input16, 8)
        state[9] = leInt(input16, 12)
        state[10] = leInt(SIGMA, 8)
        state[11] = leInt(key32, 16)
        state[12] = leInt(key32, 20)
        state[13] = leInt(key32, 24)
        state[14] = leInt(key32, 28)
        state[15] = leInt(SIGMA, 12)

        val x = state.copyOf()
        Salsa20Engine.salsaCore(20, state, x)
        // Undo final addition that Salsa20Engine.salsaCore performs
        for (i in 0 until 16) {
            x[i] -= state[i]
        }

        val out = ByteArray(32)
        putLeInt(x[0], out, 0)
        putLeInt(x[5], out, 4)
        putLeInt(x[10], out, 8)
        putLeInt(x[15], out, 12)
        putLeInt(x[6], out, 16)
        putLeInt(x[7], out, 20)
        putLeInt(x[8], out, 24)
        putLeInt(x[9], out, 28)
        return out
    }

    private fun leInt(b: ByteArray, offset: Int): Int {
        return (b[offset].toInt() and 0xFF) or
            ((b[offset + 1].toInt() and 0xFF) shl 8) or
            ((b[offset + 2].toInt() and 0xFF) shl 16) or
            ((b[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun putLeInt(v: Int, out: ByteArray, offset: Int) {
        out[offset] = (v and 0xFF).toByte()
        out[offset + 1] = ((v ushr 8) and 0xFF).toByte()
        out[offset + 2] = ((v ushr 16) and 0xFF).toByte()
        out[offset + 3] = ((v ushr 24) and 0xFF).toByte()
    }
}
