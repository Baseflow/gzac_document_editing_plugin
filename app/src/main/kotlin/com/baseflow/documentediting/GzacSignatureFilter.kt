package com.baseflow.documentediting

import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.FilterChain
import jakarta.servlet.ReadListener
import jakarta.servlet.ServletInputStream
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Verifies GZAC's HMAC-SHA256 signature on every contract call under `/api/host/`, byte-for-byte
 * compatible with GZAC's `ExternalPluginHmacSigner`: hex HMAC keyed by the admin token over
 * `{METHOD}\n{path}\n{timestamp}\n{sha256hex(body)}`. The path excludes the query string. A ±5 minute
 * window bounds replays; side-effecting calls are additionally rejected when their signature was seen.
 */
@Component
class GzacSignatureFilter(
    properties: AppProperties,
    private val clock: Clock,
    private val objectMapper: ObjectMapper,
) : OncePerRequestFilter() {
    private val key = SecretKeySpec(properties.adminToken.toByteArray(), ALGORITHM)
    private val seenSignatures = ConcurrentHashMap<String, Instant>()

    override fun shouldNotFilter(request: HttpServletRequest) = !request.requestURI.startsWith("/api/host/")

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val body = request.inputStream.readAllBytes()
        val error = verify(request, body)
        if (error != null) {
            log.warn("Rejected GZAC call {} {}: {}", request.method, request.requestURI, error)
            response.status = HttpServletResponse.SC_UNAUTHORIZED
            response.contentType = "application/json"
            response.writer.write(objectMapper.writeValueAsString(errorBody("Unauthorized")))
            return
        }
        chain.doFilter(CachedBodyRequest(request, body), response)
    }

    private fun verify(
        request: HttpServletRequest,
        body: ByteArray,
    ): String? {
        val signature = request.getHeader(SIGNATURE_HEADER) ?: return "missing signature"
        val timestamp = request.getHeader(TIMESTAMP_HEADER) ?: return "missing timestamp"
        val signedAt =
            try {
                Instant.parse(timestamp)
            } catch (_: DateTimeParseException) {
                return "invalid timestamp"
            }
        val now = clock.instant()
        if (Duration.between(signedAt, now).abs() > MAX_DRIFT) return "timestamp outside window"

        val expected = sign(request.method, request.requestURI, timestamp, body)
        if (!MessageDigest.isEqual(expected.toByteArray(), signature.lowercase().toByteArray())) return "invalid signature"

        if (request.method.uppercase() in SIDE_EFFECTING) {
            seenSignatures.entries.removeIf { Duration.between(it.value, now) > MAX_DRIFT }
            if (seenSignatures.putIfAbsent(signature, now) != null) return "replayed signature"
        }
        return null
    }

    private fun sign(
        method: String,
        path: String,
        timestamp: String,
        body: ByteArray,
    ): String {
        val bodyHash = MessageDigest.getInstance("SHA-256").digest(body).toHex()
        val mac = Mac.getInstance(ALGORITHM).apply { init(key) }
        return mac.doFinal("${method.uppercase()}\n$path\n$timestamp\n$bodyHash".toByteArray()).toHex()
    }

    private fun ByteArray.toHex() =
        java.util.HexFormat
            .of()
            .formatHex(this)

    /** Lets the controller read the body the signature was checked against. */
    private class CachedBodyRequest(
        request: HttpServletRequest,
        private val body: ByteArray,
    ) : HttpServletRequestWrapper(request) {
        override fun getInputStream(): ServletInputStream {
            val bytes = ByteArrayInputStream(body)
            return object : ServletInputStream() {
                override fun read() = bytes.read()

                override fun read(
                    b: ByteArray,
                    off: Int,
                    len: Int,
                ) = bytes.read(b, off, len)

                override fun isFinished() = bytes.available() == 0

                override fun isReady() = true

                override fun setReadListener(listener: ReadListener) = throw UnsupportedOperationException()
            }
        }

        override fun getContentLength() = body.size

        override fun getContentLengthLong() = body.size.toLong()
    }

    companion object {
        private val log = LoggerFactory.getLogger(GzacSignatureFilter::class.java)
        private const val ALGORITHM = "HmacSHA256"
        const val SIGNATURE_HEADER = "X-Valtimo-Signature"
        const val TIMESTAMP_HEADER = "X-Valtimo-Timestamp"
        private val MAX_DRIFT: Duration = Duration.ofMinutes(5)
        private val SIDE_EFFECTING = setOf("POST", "PUT", "PATCH", "DELETE")
    }
}
