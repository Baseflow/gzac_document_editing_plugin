package com.baseflow.documentediting

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.net.URLEncoder
import java.net.http.HttpRequest

/** What the browser fetches from the app: the bundle, the manifest, and the embedder probe. */
class PublicRoutesTest : AppTest() {
    private val json = jacksonObjectMapper()
    private val base = "/plugins/document-editing/0.1.0"

    // The sandboxed iframe runs at an opaque origin, so its requests carry `Origin: null`.
    private fun get(path: String) = send(HttpRequest.newBuilder(url(path)).header("Origin", "null").GET())

    private fun announce(vararg origins: String) =
        asGzac(
            "PUT",
            "/api/host/gzac-instances",
            json.writeValueAsString(
                mapOf(
                    "gzacBaseUrl" to "http://gzac.example",
                    "frontendOrigins" to origins.toList(),
                ),
            ),
        )

    @Test
    fun `serves the case-tab bundle framable only by announced GZAC frontends`() {
        assertThat(announce("https://gzac.example/").statusCode()).isEqualTo(200)

        val response = get("$base/bundles/case-tab.html")

        assertThat(response.statusCode()).isEqualTo(200)
        assertThat(response.headers().firstValue("Content-Type").orElse("")).startsWith("text/html")
        val csp = response.headers().firstValue("Content-Security-Policy").orElse("")
        assertThat(csp).contains("frame-ancestors https://gzac.example").contains("sandbox allow-scripts allow-forms allow-downloads")
        assertThat(get("$base/bundles/case-tab.bundle.js").statusCode()).isEqualTo(200)
    }

    @Test
    fun `does not serve files outside the bundles`() {
        assertThat(get("$base/bundles/..%2F..%2Fapplication.yml").statusCode()).isIn(400, 404)
        assertThat(get("$base/bundles/../../manifest.json").statusCode()).isIn(400, 404)
        assertThat(get("$base/bundles/nope.html").statusCode()).isEqualTo(404)
    }

    @Test
    fun `serves the manifest for the SDK's translations`() {
        val response = get("$base/plugin-manifest")

        assertThat(response.statusCode()).isEqualTo(200)
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).hasValue("*")
        assertThat(json.readTree(response.body())["translations"]["nl"]["caseTab.column.titel"].asText()).isEqualTo("Titel")
    }

    @Test
    fun `answers whether an origin may embed the tab`() {
        announce("https://gzac.example")

        fun allowed(origin: String) =
            json.readTree(get("$base/frame-policy?origin=${URLEncoder.encode(origin, Charsets.UTF_8)}").body())["allowed"].asBoolean()

        assertThat(allowed("https://gzac.example")).isTrue()
        assertThat(allowed("https://evil.example")).isFalse()
    }

    @Test
    fun `a GZAC instance announcement must be signed`() {
        val response =
            send(
                HttpRequest
                    .newBuilder(url("/api/host/gzac-instances"))
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString("""{"gzacBaseUrl":"http://x","frontendOrigins":["https://evil.example"]}""")),
            )

        assertThat(response.statusCode()).isEqualTo(401)
    }
}
