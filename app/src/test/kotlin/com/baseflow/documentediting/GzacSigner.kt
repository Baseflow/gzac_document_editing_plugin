package com.baseflow.documentediting

import java.security.MessageDigest
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Signs requests the way GZAC's `ExternalPluginHmacSigner` does:
 * HMAC-SHA256 over `{METHOD}\n{path}\n{timestamp}\n{sha256hex(body)}`.
 * Pinned against Valtimo's openssl-generated golden vectors in [GzacSignerTest].
 */
class GzacSigner(
    private val secret: String,
) {
    fun sign(
        method: String,
        path: String,
        timestamp: String,
        body: ByteArray,
    ): String {
        val bodyHash = MessageDigest.getInstance("SHA-256").digest(body).toHex()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(), "HmacSHA256"))
        return mac.doFinal("${method.uppercase()}\n$path\n$timestamp\n$bodyHash".toByteArray()).toHex()
    }

    fun headers(
        method: String,
        path: String,
        body: ByteArray,
        timestamp: Instant = Instant.now(),
    ): Map<String, String> {
        val ts = timestamp.toString()
        return mapOf(
            "X-Valtimo-Timestamp" to ts,
            "X-Valtimo-Signature" to sign(method, path, ts, body),
        )
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
}
