package com.baseflow.documentediting

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

class ConfigurationPushTest : AppTest() {

    private val json = jacksonObjectMapper()

    private fun listed(): List<Map<String, Any?>> =
        json.readValue(asGzac("GET", "/api/host/configurations").body(), List::class.java)
            .map { @Suppress("UNCHECKED_CAST") (it as Map<String, Any?>) }

    @Test
    fun `a pushed configuration is listed as a summary without secrets`() {
        val id = UUID.randomUUID().toString()

        val response = asGzac("POST", "/api/host/configurations/$id", pushBody(ownerId = "owner-a"))

        assertThat(response.statusCode()).isEqualTo(200)
        val entry = listed().single { it["configurationId"] == id }
        assertThat(entry).isEqualTo(
            mapOf("configurationId" to id, "pluginId" to "document-editing", "pluginVersion" to "0.1.0", "ownerId" to "owner-a"),
        )
    }

    @Test
    fun `pushing the same configuration again updates it`() {
        val id = UUID.randomUUID().toString()
        asGzac("POST", "/api/host/configurations/$id", pushBody(ownerId = "owner-a"))

        val response = asGzac("POST", "/api/host/configurations/$id", pushBody(ownerId = "owner-b"))

        assertThat(response.statusCode()).isEqualTo(200)
        assertThat(listed().filter { it["configurationId"] == id }.map { it["ownerId"] }).containsExactly("owner-b")
    }

    @Test
    fun `a deleted configuration is no longer listed`() {
        val id = UUID.randomUUID().toString()
        asGzac("POST", "/api/host/configurations/$id", pushBody())

        val response = asGzac("DELETE", "/api/host/configurations/$id")

        assertThat(response.statusCode()).isEqualTo(204)
        assertThat(listed().map { it["configurationId"] }).doesNotContain(id)
    }

    @Test
    fun `a push without service token is refused`() {
        val id = UUID.randomUUID().toString()

        val response = asGzac("POST", "/api/host/configurations/$id", """{"gzacBaseUrl":"http://gzac"}""")

        assertThat(response.statusCode()).isEqualTo(400)
        assertThat(listed().map { it["configurationId"] }).doesNotContain(id)
    }
}

fun pushBody(
    gzacBaseUrl: String = "http://gzac.example",
    ownerId: String = "owner",
    serviceToken: String = "service-token",
    grantedCapabilities: List<String> = listOf("gzac_api", "http_request", "frontend_data"),
): String = jacksonObjectMapper().writeValueAsString(
    mapOf(
        "pluginId" to "document-editing",
        "pluginVersion" to "0.1.0",
        "title" to "Open Zaak",
        "properties" to mapOf(
            "documentenApiUrl" to "https://openzaak.example/documenten/api/v1",
            "clientId" to "document-editing",
            "clientSecret" to "s3cret",
            "collaboraUrl" to "https://collabora.example",
        ),
        "serviceToken" to serviceToken,
        "gzacBaseUrl" to gzacBaseUrl,
        "ownerId" to ownerId,
        "grantedCapabilities" to grantedCapabilities,
        "grantedEndpoints" to listOf(mapOf("method" to "GET", "pattern" to "/api/v2/zaken-api/document/*/files")),
    ),
)
