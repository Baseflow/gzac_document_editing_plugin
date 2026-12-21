package com.baseflow.documentediting

import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/**
 * The routes GZAC calls on the app. Everything under `/api/host/` is signed ([GzacSignatureFilter]);
 * `/health` is polled unsigned.
 */
@RestController
class GzacContractController(
    private val manifest: Manifest,
    private val configurations: Configurations,
    private val frameAncestors: FrameAncestors,
) {
    @GetMapping("/health")
    fun health() = mapOf("status" to "ok")

    @GetMapping("/api/host/plugins")
    fun plugins() =
        listOf(
            mapOf(
                "pluginId" to manifest.pluginId,
                "version" to manifest.version,
                "manifest" to manifest.json,
                "contentHash" to manifest.contentHash,
            ),
        )

    /** POST is an upsert: GZAC re-pushes every configuration on every poll with a fresh service token. */
    @PostMapping("/api/host/configurations/{id}")
    fun push(
        @PathVariable id: UUID,
        @RequestBody body: ConfigurationPush,
    ): ResponseEntity<Any> {
        if (body.serviceToken.isNullOrBlank() || body.gzacBaseUrl.isNullOrBlank()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "serviceToken and gzacBaseUrl are required")
        }
        if (body.pluginId != manifest.pluginId || body.pluginVersion != manifest.version) {
            return errorResponse(HttpStatus.BAD_REQUEST, "This app serves ${manifest.pluginId}@${manifest.version}")
        }
        // The admin accepted a footprint; refuse to run under one they didn't accept.
        if (body.expectedContentHash != null && body.expectedContentHash != manifest.contentHash) {
            return errorResponse(HttpStatus.CONFLICT, "Served content differs from the accepted content")
        }
        configurations.upsert(
            Configuration(
                id = id,
                pluginId = body.pluginId,
                pluginVersion = body.pluginVersion,
                ownerId = body.ownerId,
                title = body.title,
                gzacBaseUrl = body.gzacBaseUrl,
                serviceToken = body.serviceToken,
                properties = body.properties,
                grantedCapabilities = body.grantedCapabilities.toSet(),
            ),
        )
        return ResponseEntity.ok(mapOf("configurationId" to id))
    }

    @DeleteMapping("/api/host/configurations/{id}")
    fun delete(
        @PathVariable id: UUID,
    ): ResponseEntity<Void> {
        configurations.delete(id)
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build()
    }

    /** Summaries only: every GZAC instance shares the admin token, so tokens and properties never leave. */
    @GetMapping("/api/host/configurations")
    fun list() =
        configurations.all().map {
            mapOf(
                "configurationId" to it.id,
                "pluginId" to it.pluginId,
                "pluginVersion" to it.pluginVersion,
                "ownerId" to it.ownerId,
            )
        }

    /** Which GZAC frontends may frame the case tab; re-announced on every poll. */
    @PutMapping("/api/host/gzac-instances")
    fun announce(
        @RequestBody body: GzacInstance,
    ): ResponseEntity<Any> {
        if (body.gzacBaseUrl.isNullOrBlank() || body.frontendOrigins == null) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Expected {gzacBaseUrl, frontendOrigins[]}")
        }
        val origins = frameAncestors.announce(body.gzacBaseUrl, body.frontendOrigins)
        return ResponseEntity.ok(mapOf("gzacBaseUrl" to body.gzacBaseUrl, "frontendOrigins" to origins))
    }

    data class GzacInstance(
        val gzacBaseUrl: String? = null,
        val frontendOrigins: List<String>? = null,
    )

    data class ConfigurationPush(
        val pluginId: String? = null,
        val pluginVersion: String? = null,
        val expectedContentHash: String? = null,
        val title: String? = null,
        val properties: Map<String, Any?> = emptyMap(),
        val serviceToken: String? = null,
        val gzacBaseUrl: String? = null,
        val ownerId: String? = null,
        val grantedCapabilities: List<String> = emptyList(),
    )
}
