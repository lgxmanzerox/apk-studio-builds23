package com.example.data.crypto

import android.util.Base64
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Date

data class GeneratedKeystoreInfo(
    val file: File,
    val alias: String,
    val storePassword: String,
    val keyPassword: String,
    val storeType: String,
    val base64Content: String,
    val sha256Fingerprint: String
)

/**
 * Generates real PKCS12 (.p12) Android signing keystores natively on device
 * using RSA-2048 + SHA256withRSA self-signed X.509v3 certificates.
 * PKCS12 is officially supported by Gradle, apksigner, and jarsigner.
 */
object KeystoreGenerator {

    fun generatePkcs12(
        outputFile: File,
        commonName: String,
        organization: String,
        country: String,
        validityYears: Int,
        alias: String = "upload",
        storePassword: String,
        keyPassword: String = storePassword
    ): GeneratedKeystoreInfo {
        outputFile.parentFile?.mkdirs()

        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val keyPair = kpg.generateKeyPair()

        val safeCn = sanitizeDn(commonName.ifBlank { "APK Studio App" })
        val safeOrg = sanitizeDn(organization.ifBlank { "APK Studio Builder" })
        val safeCountry = country.trim().uppercase().take(2).ifBlank { "SA" }
        val subject = X500Name("CN=$safeCn, O=$safeOrg, C=$safeCountry")

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 60_000L)
        val years = validityYears.coerceIn(1, 50)
        val notAfter = Date(now + years.toLong() * 365L * 24L * 60L * 60L * 1000L)
        val serial = BigInteger(128, SecureRandom()).abs()

        val spki = SubjectPublicKeyInfo.getInstance(keyPair.public.encoded)
        val certBuilder = X509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            spki
        ).addExtension(Extension.basicConstraints, true, BasicConstraints(false))

        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val cert = JcaX509CertificateConverter().getCertificate(certBuilder.build(signer))

        val keyStore = KeyStore.getInstance("PKCS12")
        keyStore.load(null, null)
        keyStore.setKeyEntry(
            alias,
            keyPair.private,
            keyPassword.toCharArray(),
            arrayOf(cert)
        )

        val baos = ByteArrayOutputStream()
        keyStore.store(baos, storePassword.toCharArray())
        val bytes = baos.toByteArray()

        FileOutputStream(outputFile).use { it.write(bytes) }

        val md = java.security.MessageDigest.getInstance("SHA-256")
        val fingerprint = md.digest(cert.encoded).joinToString(":") { "%02X".format(it) }

        return GeneratedKeystoreInfo(
            file = outputFile,
            alias = alias,
            storePassword = storePassword,
            keyPassword = keyPassword,
            storeType = "PKCS12",
            base64Content = Base64.encodeToString(bytes, Base64.NO_WRAP),
            sha256Fingerprint = fingerprint
        )
    }

    fun generateStrongPassword(length: Int = 20): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val rng = SecureRandom()
        return buildString {
            repeat(length) { append(alphabet[rng.nextInt(alphabet.length)]) }
        }
    }

    private fun sanitizeDn(value: String): String {
        return value.replace(",", " ").replace("=", " ").replace(";", " ").trim()
    }
}
