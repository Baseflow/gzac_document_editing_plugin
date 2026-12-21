package com.baseflow.documentediting

import org.springframework.stereotype.Component
import java.net.URI
import java.util.concurrent.ConcurrentHashMap

/**
 * The GZAC frontend origins allowed to frame the case tab, as each GZAC instance announces them on
 * every poll. Held in memory: a restart converges within one poll (~60 s).
 */
@Component
class FrameAncestors {
    private val byInstance = ConcurrentHashMap<String, Set<String>>()

    fun announce(
        gzacBaseUrl: String,
        frontendOrigins: List<String>,
    ): Set<String> {
        val origins = frontendOrigins.mapNotNull(::normalizeOrigin).toSet()
        byInstance[gzacBaseUrl] = origins
        return origins
    }

    fun all(): Set<String> = byInstance.values.flatten().toSet()

    fun isAllowed(origin: String): Boolean = normalizeOrigin(origin)?.let { it in all() } ?: false

    /** `scheme://host[:port]`, or null for anything that isn't a plain http(s) origin. */
    private fun normalizeOrigin(value: String): String? {
        val uri = runCatching { URI(value.trim().trimEnd('/')) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme !in setOf("http", "https") || uri.host == null || "*" in value) return null
        if (!uri.path.isNullOrEmpty() || uri.query != null || uri.fragment != null || uri.userInfo != null) return null
        val port = if (uri.port == -1) "" else ":${uri.port}"
        return "$scheme://${uri.host.lowercase()}$port"
    }
}
