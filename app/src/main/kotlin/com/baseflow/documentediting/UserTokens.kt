package com.baseflow.documentediting

import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.HexFormat
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** What GZAC says about a user token. */
sealed interface TokenVerdict {
    data class Valid(
        val configurationId: UUID,
    ) : TokenVerdict

    data object Invalid : TokenVerdict

    data object Unavailable : TokenVerdict
}

/**
 * Validates the GZAC user token on every `/data` call. The app cannot verify the token itself, so
 * it asks the GZAC the configuration belongs to, presenting the token as bearer. Valid verdicts are
 * cached for at most 60 seconds and never past the token's expiry; anything other than a clear
 * answer from GZAC is [TokenVerdict.Unavailable], so callers fail closed.
 */
@Component
class UserTokens(
    private val gzac: GzacClient,
    private val clock: Clock,
) {
    private data class Cached(
        val configurationId: UUID,
        val validUntil: Instant,
    )

    private val cache = ConcurrentHashMap<String, Cached>()

    fun verify(
        gzacBaseUrl: String,
        userToken: String,
    ): TokenVerdict {
        val key = cacheKey(gzacBaseUrl, userToken)
        val now = clock.instant()
        cache[key]?.let { cached ->
            if (cached.validUntil.isAfter(now)) return TokenVerdict.Valid(cached.configurationId)
            cache.remove(key)
        }

        val response =
            try {
                gzac.introspect(gzacBaseUrl, userToken)
            } catch (_: GzacUnreachableException) {
                return TokenVerdict.Unavailable
            }
        if (response.refused) return TokenVerdict.Invalid
        if (!response.ok) return TokenVerdict.Unavailable

        val configurationId =
            response.body
                ?.get("configurationId")
                ?.asText()
                ?.let { runCatching { UUID.fromString(it) }.getOrNull() }
        val expiresAt =
            response.body
                ?.get("expiresAt")
                ?.asText()
                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (configurationId == null || expiresAt == null) return TokenVerdict.Unavailable
        if (!expiresAt.isAfter(now)) return TokenVerdict.Invalid

        evictExpired(now)
        cache[key] = Cached(configurationId, minOf(expiresAt, now.plus(MAX_CACHE)))
        return TokenVerdict.Valid(configurationId)
    }

    private fun evictExpired(now: Instant) {
        if (cache.size > EVICTION_THRESHOLD) cache.values.removeIf { !it.validUntil.isAfter(now) }
    }

    /** The cache holds hashes, never tokens. */
    private fun cacheKey(
        gzacBaseUrl: String,
        userToken: String,
    ): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest("$gzacBaseUrl\n$userToken".toByteArray()))

    private companion object {
        val MAX_CACHE: Duration = Duration.ofSeconds(60)
        const val EVICTION_THRESHOLD = 10_000
    }
}
