package com.baseflow.documentediting

import com.fasterxml.jackson.databind.JsonNode
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.CrossOrigin
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/**
 * `/data`: the case tab's only way to the app, forwarded by GZAC's iframe proxy from an opaque
 * origin (hence CORS `*`). Every call carries the Case Worker's GZAC user token, which is checked
 * at GZAC before anything else happens. The iframe's context is untrusted: access to a Case is
 * decided by GZAC when the app calls it as the Case Worker.
 */
@RestController
@CrossOrigin(origins = ["*"])
class DataController(
    private val manifest: Manifest,
    private val configurations: Configurations,
    private val userTokens: UserTokens,
    private val gzac: GzacClient,
) {

    data class DataRequest(
        val configurationId: UUID? = null,
        val method: String? = null,
        val path: String? = null,
        val context: Map<String, Any?> = emptyMap(),
        val userToken: String? = null,
    )

    @PostMapping("/plugins/{pluginId}/{version}/data")
    fun data(@PathVariable pluginId: String, @PathVariable version: String, @RequestBody request: DataRequest): ResponseEntity<Any> {
        if (pluginId != manifest.pluginId || version != manifest.version) return error(HttpStatus.NOT_FOUND, "Unknown plugin")

        // One answer for unknown, foreign and ungranted configurations, so this public route doesn't reveal which exist.
        val configuration = request.configurationId?.let(configurations::find)
            ?.takeIf { it.pluginId == pluginId && it.pluginVersion == version && FRONTEND_DATA in it.grantedCapabilities }
            ?: return error(HttpStatus.FORBIDDEN, "Configuration not available")

        val userToken = request.userToken?.takeIf { it.isNotBlank() } ?: return error(HttpStatus.UNAUTHORIZED, "Missing user token")
        when (val verdict = userTokens.verify(configuration.gzacBaseUrl, userToken)) {
            TokenVerdict.Invalid -> return error(HttpStatus.UNAUTHORIZED, "Invalid or expired user token")
            TokenVerdict.Unavailable -> return error(HttpStatus.SERVICE_UNAVAILABLE, "User token validation is currently unavailable")
            is TokenVerdict.Valid ->
                if (verdict.configurationId != configuration.id) return error(HttpStatus.FORBIDDEN, "User token is not valid for this configuration")
        }

        return try {
            when (request.method?.uppercase() to request.path) {
                "GET" to "/documents" -> documents(configuration, userToken, request.context)
                else -> error(HttpStatus.NOT_FOUND, "No handler for ${request.method} ${request.path}")
            }
        } catch (_: GzacUnreachableException) {
            error(HttpStatus.SERVICE_UNAVAILABLE, "GZAC is unreachable")
        }
    }

    /** The Case's Documents, as GZAC shows them to this Case Worker. GZAC calls the Case `documentId`. */
    private fun documents(configuration: Configuration, userToken: String, context: Map<String, Any?>): ResponseEntity<Any> {
        val caseId = (context["documentId"] as? String)?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: return error(HttpStatus.BAD_REQUEST, "No Case in the tab context")

        val response = gzac.caseDocuments(configuration.gzacBaseUrl, userToken, caseId)
        return when {
            response.ok -> ResponseEntity.ok(mapOf("content" to (response.body?.get("content")?.map(::listRow) ?: emptyList())))
            response.status in setOf(401, 403, 404) -> error(HttpStatus.FORBIDDEN, "GZAC refused access to this Case")
            else -> {
                log.warn("GZAC answered {} listing the Documents of Case {}", response.status, caseId)
                error(HttpStatus.BAD_GATEWAY, "GZAC could not list the Documents")
            }
        }
    }

    private fun listRow(document: JsonNode) = mapOf(
        "fileId" to document["fileId"]?.asText(),
        "titel" to document["titel"]?.takeUnless { it.isNull }?.asText(),
    )

    private fun error(status: HttpStatus, message: String): ResponseEntity<Any> =
        ResponseEntity.status(status).body(mapOf("error" to message))

    private companion object {
        val log = LoggerFactory.getLogger(DataController::class.java)
        const val FRONTEND_DATA = "frontend_data"
    }
}
