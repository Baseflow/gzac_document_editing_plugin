package com.baseflow.documentediting

import org.springframework.core.io.ClassPathResource
import org.springframework.http.CacheControl
import org.springframework.http.MediaType
import org.springframework.http.MediaTypeFactory
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.CrossOrigin
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * What GZAC's frontend and the sandboxed iframe fetch from the app: the case-tab bundle, the
 * manifest (for the SDK's translations) and the embedder probe. Plus the signed announcement of
 * which GZAC frontends may frame the bundle.
 */
@RestController
class PublicRoutesController(
    private val manifest: Manifest,
    private val frameAncestors: FrameAncestors,
) {

    data class GzacInstance(val gzacBaseUrl: String? = null, val frontendOrigins: List<String>? = null)

    @PutMapping("/api/host/gzac-instances")
    fun announce(@RequestBody body: GzacInstance): ResponseEntity<Any> {
        if (body.gzacBaseUrl.isNullOrBlank() || body.frontendOrigins == null) {
            return ResponseEntity.badRequest().body(mapOf("error" to "Expected {gzacBaseUrl, frontendOrigins[]}"))
        }
        val origins = frameAncestors.announce(body.gzacBaseUrl, body.frontendOrigins)
        return ResponseEntity.ok(mapOf("gzacBaseUrl" to body.gzacBaseUrl, "frontendOrigins" to origins))
    }

    @CrossOrigin(origins = ["*"])
    @GetMapping("/plugins/{pluginId}/{version}/plugin-manifest")
    fun pluginManifest(@PathVariable pluginId: String, @PathVariable version: String): ResponseEntity<Any> =
        if (isThisPlugin(pluginId, version)) ResponseEntity.ok(manifest.json) else ResponseEntity.notFound().build()

    @CrossOrigin(origins = ["*"])
    @GetMapping("/plugins/{pluginId}/{version}/frame-policy")
    fun framePolicy(
        @PathVariable pluginId: String,
        @PathVariable version: String,
        @RequestParam(required = false) origin: String?,
    ): ResponseEntity<Any> =
        if (isThisPlugin(pluginId, version)) {
            ResponseEntity.ok(mapOf("allowed" to (origin?.let(frameAncestors::isAllowed) ?: false)))
        } else {
            ResponseEntity.notFound().build()
        }

    @CrossOrigin(origins = ["*"])
    @GetMapping("/plugins/{pluginId}/{version}/bundles/{file}")
    fun bundle(@PathVariable pluginId: String, @PathVariable version: String, @PathVariable file: String): ResponseEntity<Any> {
        // Bundles are a flat directory: a single safe file name, nothing that can climb out of it.
        if (!isThisPlugin(pluginId, version) || !SAFE_FILE_NAME.matches(file)) return ResponseEntity.notFound().build()
        val resource = ClassPathResource("bundles/$file")
        if (!resource.exists()) return ResponseEntity.notFound().build()

        return ResponseEntity.ok()
            .contentType(MediaTypeFactory.getMediaType(file).orElse(MediaType.APPLICATION_OCTET_STREAM))
            .cacheControl(CacheControl.noCache())
            .header("Content-Security-Policy", bundleCsp())
            .header("X-Content-Type-Options", "nosniff")
            .body(resource)
    }

    private fun isThisPlugin(pluginId: String, version: String) = pluginId == manifest.pluginId && version == manifest.version

    /** `frame-ancestors` is the authoritative embedding gate; `sandbox` matches GZAC's iframe. */
    private fun bundleCsp(): String {
        val ancestors = frameAncestors.all().sorted().joinToString(" ").ifEmpty { "'none'" }
        return (BUNDLE_CSP + "frame-ancestors $ancestors").joinToString("; ")
    }

    private companion object {
        val SAFE_FILE_NAME = Regex("^[A-Za-z0-9][A-Za-z0-9._-]*$")
        val BUNDLE_CSP = listOf(
            "default-src 'none'",
            "script-src 'self'",
            "style-src 'self' 'unsafe-inline'",
            "img-src 'self' data:",
            "font-src 'self'",
            "connect-src 'self'",
            "form-action 'self'",
            "base-uri 'none'",
            "object-src 'none'",
            "sandbox allow-scripts allow-forms",
        )
    }
}
