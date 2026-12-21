package com.baseflow.documentediting

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.net.http.HttpRequest

class GzacContractTest : AppTest() {
    private val json = jacksonObjectMapper()

    @Test
    fun `health answers unsigned`() {
        val response = send(HttpRequest.newBuilder(url("/health")).GET())

        assertThat(response.statusCode()).isEqualTo(200)
    }

    @Test
    fun `discovery returns the one plugin with its manifest`() {
        val response = asGzac("GET", "/api/host/plugins")

        assertThat(response.statusCode()).isEqualTo(200)
        val plugins = json.readTree(response.body())
        assertThat(plugins).hasSize(1)
        val manifest = plugins[0]["manifest"]
        assertThat(plugins[0]["pluginId"].asText()).isEqualTo(manifest["pluginId"].asText())
        assertThat(plugins[0]["version"].asText()).isEqualTo(manifest["version"].asText())
        assertThat(manifest["frontendBundles"].map { it["type"].asText() }).containsExactly("case-tab")
        assertThat(manifest["configurationSchema"]["properties"].fieldNames().asSequence().toList())
            .containsExactlyInAnyOrder("documentenApiUrl", "clientId", "clientSecret", "collaboraUrl")
        assertThat(manifest["configurationSchema"]["properties"]["clientSecret"]["x-secret"].asBoolean()).isTrue()
        assertThat(manifest["permissions"]["endpoints"].map { it["method"].asText() + " " + it["pattern"].asText() })
            .contains("GET /api/v2/zaken-api/document/*/files")
        assertThat(manifest["permissions"]["capabilities"].map { it.asText() }).containsExactlyInAnyOrder("gzac_api", "frontend_data")
        assertThat(plugins[0]["contentHash"].asText()).startsWith("sha256:")
        for (language in listOf("nl", "en")) {
            for (property in listOf("documentenApiUrl", "clientId", "clientSecret", "collaboraUrl")) {
                assertThat(manifest["translations"][language]["config.$property.label"]?.asText())
                    .describedAs("$language label for $property")
                    .isNotBlank()
            }
        }
    }

    @Test
    fun `unsigned contract calls are rejected`() {
        val response = send(HttpRequest.newBuilder(url("/api/host/plugins")).GET())

        assertThat(response.statusCode()).isEqualTo(401)
    }

    @Test
    fun `wrongly signed contract calls are rejected`() {
        val ts = clock.instant().toString()
        val response =
            send(
                HttpRequest
                    .newBuilder(url("/api/host/plugins"))
                    .GET()
                    .header("X-Valtimo-Timestamp", ts)
                    .header(
                        "X-Valtimo-Signature",
                        GzacSigner("some-other-secret-value").sign("GET", "/api/host/plugins", ts, ByteArray(0)),
                    ),
            )

        assertThat(response.statusCode()).isEqualTo(401)
    }

    @Test
    fun `stale signatures are rejected`() {
        val path = "/api/host/plugins"
        val stale = clock.instant().minusSeconds(6 * 60).toString()
        val response =
            send(
                HttpRequest
                    .newBuilder(url(path))
                    .GET()
                    .header("X-Valtimo-Timestamp", stale)
                    .header("X-Valtimo-Signature", signer.sign("GET", path, stale, ByteArray(0))),
            )

        assertThat(response.statusCode()).isEqualTo(401)
    }
}
