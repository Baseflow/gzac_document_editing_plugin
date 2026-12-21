package com.baseflow.documentediting

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.core.io.ClassPathResource
import org.springframework.core.io.support.PathMatchingResourcePatternResolver
import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.util.HexFormat

/** The app's single plugin, as GZAC discovers it. The manifest itself lives in `manifest.json`. */
@Component
class Manifest(
    objectMapper: ObjectMapper,
) {
    private val bytes: ByteArray = ClassPathResource("manifest.json").inputStream.use { it.readAllBytes() }

    val json: JsonNode = objectMapper.readTree(bytes)
    val pluginId: String = json["pluginId"].asText()
    val version: String = json["version"].asText()

    /**
     * What GZAC pins when the admin accepts the app: the manifest and every served bundle. If it
     * changes under the same version, GZAC freezes the app until the admin accepts it again.
     */
    val contentHash: String =
        run {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(bytes)
            PathMatchingResourcePatternResolver()
                .getResources("classpath:bundles/*")
                .sortedBy { it.filename }
                .forEach { bundle ->
                    digest.update(bundle.filename!!.toByteArray())
                    bundle.inputStream.use { digest.update(it.readAllBytes()) }
                }
            "sha256:" + HexFormat.of().formatHex(digest.digest())
        }
}
