package com.baseflow.documentediting

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component

/** The app's single plugin, as GZAC discovers it. The manifest itself lives in `manifest.json`. */
@Component
class Manifest(objectMapper: ObjectMapper) {
    val json: JsonNode = ClassPathResource("manifest.json").inputStream.use(objectMapper::readTree)
    val pluginId: String = json["pluginId"].asText()
    val version: String = json["version"].asText()
}
